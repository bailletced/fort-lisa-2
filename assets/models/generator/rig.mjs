// Rig of a biped and its poses. A pose is written with readable intentions (hips and spine angles, where the
// hands and feet are, where the weapon points); the solver turns it into one local rotation and offset per bone.
import { add, aim, clamp, cross, dot, fromAxes, fromEuler, IDENTITY, length, multiply, normalize, rotate, scale, sub, toEuler, transpose } from './math.mjs';

const SIDES = { right: 1, left: -1 };
/** How far, in px, a hand or a foot may stay from its target before the build reports it. */
const REACH_TOLERANCE = 0.6;

/** `from` and `to` in Blockbench units; `name` also selects the picture, so mirrored cubes share theirs. */
export const cube = (name, material, from, to, extra = {}) => ({ name, material, from, to, ...extra });

/** The same cubes on the left side (x mirrored): authored once, on the right. */
export const mirrored = (cubes) => cubes.map((c) => ({
  ...c,
  from: [-c.to[0], c.from[1], c.from[2]],
  to: [-c.from[0], c.to[1], c.to[2]],
  ...(c.origin && { origin: [-c.origin[0], c.origin[1], c.origin[2]] }),
  ...(c.rotation && { rotation: [c.rotation[0], -c.rotation[1], -c.rotation[2]] }),
}));

/** The cubes of the right side and their mirror. */
export const both = (cubes) => [...cubes, ...mirrored(cubes)];

/**
 * Bones shared by every biped, without cubes, from its joints: hips, torso, chest, head, then shoulder, elbow, wrist,
 * hip, knee, ankle of the right side.
 */
export function biped(joints) {
  const left = ([x, y, z]) => [-x, y, z];
  const bones = [
    { name: 'root', origin: [0, 0, 0] },
    { name: 'hips', parent: 'root', origin: joints.hips },
    { name: 'torso', parent: 'hips', origin: joints.torso },
    { name: 'chest', parent: 'torso', origin: joints.chest },
    { name: 'head', parent: 'chest', origin: joints.head },
  ];
  for (const side of Object.keys(SIDES)) {
    const at = (p) => (side === 'right' ? p : left(p));
    bones.push(
      { name: `upper_arm_${side}`, parent: 'chest', origin: at(joints.shoulder) },
      { name: `forearm_${side}`, parent: `upper_arm_${side}`, origin: at(joints.elbow) },
      { name: `hand_${side}`, parent: `forearm_${side}`, origin: at(joints.wrist) },
      { name: `thigh_${side}`, parent: 'hips', origin: at(joints.hip) },
      { name: `shin_${side}`, parent: `thigh_${side}`, origin: at(joints.knee) },
      { name: `foot_${side}`, parent: `shin_${side}`, origin: at(joints.ankle) },
    );
  }
  return bones;
}

/**
 * Bends a limb of two bones so that its tip, `lower` below the hinge, is at `target`. `pole` is the direction the hinge
 * (elbow or knee) points to; `hingeSign` is +1 for an elbow, which folds forward, and -1 for a knee.
 */
function twoBoneIk({ start, upper, lower, target, pole, hingeSign, parentRotation }) {
  const toTarget = sub(target, start);
  const wanted = length(toTarget);
  const distance = clamp(wanted, Math.abs(upper - lower) + 0.01, upper + lower - 0.001);
  const u = normalize(toTarget);
  const side = normalize(sub(pole, scale(u, dot(pole, u))));
  const cosStart = clamp((upper ** 2 + distance ** 2 - lower ** 2) / (2 * upper * distance), -1, 1);
  const upperDirection = add(scale(u, cosStart), scale(side, Math.sqrt(1 - cosStart ** 2)));
  const hinge = add(start, scale(upperDirection, upper));
  const tip = add(start, scale(u, distance));
  const bend = Math.acos(clamp(dot(upperDirection, normalize(sub(tip, hinge))), -1, 1)) * (180 / Math.PI);
  // Local -Y runs along the upper bone; local Z is on the side of the hinge (elbow) or opposite (knee).
  const y = scale(upperDirection, -1);
  const z = scale(normalize(sub(side, scale(y, dot(side, y)))), hingeSign);
  const world = fromAxes(cross(y, z), y, z);
  return { upperLocal: multiply(transpose(parentRotation), world), bend: hingeSign * bend, miss: Math.max(0, wanted - (upper + lower)) };
}

/** A pose being solved: the bones placed so far, in local terms (what a clip stores) and in model space. */
class PoseSolver {
  constructor(rig, pose, previous) {
    Object.assign(this, { rig, pose, previous, locals: {}, worlds: {}, misses: [] });
  }

  place(name, rotation, offset = [0, 0, 0], boneScale = 1) {
    const { origin, parent: parentName } = this.rig.byName[name];
    const parent = this.worlds[parentName] ?? { rotation: IDENTITY, position: [0, 0, 0], origin: [0, 0, 0] };
    this.worlds[name] = {
      origin,
      rotation: multiply(parent.rotation, rotation),
      position: add(parent.position, rotate(parent.rotation, add(sub(origin, parent.origin), offset))),
    };
    this.locals[name] = { rotation: toEuler(rotation, this.previous[name]?.rotation), position: offset, scale: boneScale };
  }

  /** Places a bone with the angles and offset the pose gives it, or at rest. */
  placeFree(name) {
    const { rot = [0, 0, 0], pos = [0, 0, 0], scale: boneScale = 1 } = this.pose[name] ?? {};
    this.place(name, fromEuler(rot), pos, boneScale);
  }

  /** Turns a bone to an orientation given in model space. */
  placeOriented(name, orientation, offset, boneScale) {
    const parent = this.worlds[this.rig.byName[name].parent];
    this.place(name, multiply(transpose(parent.rotation), orientation), offset, boneScale);
  }

  /** Where a point of the rest model, attached to a bone, is now. */
  pointOf(name, restPoint) {
    const { position, rotation, origin } = this.worlds[name];
    return add(position, rotate(rotation, sub(restPoint, origin)));
  }

  /** The inverse of `pointOf`: the point of the rest model which, attached to a bone, is now at `point`. */
  restPointOf(name, point) {
    const { position, rotation, origin } = this.worlds[name];
    return add(origin, rotate(transpose(rotation), sub(point, position)));
  }

  /** Bends `upper` and `lower` so that `tip`, a point of the rest model attached to `lower`, gets to `target`. */
  placeLimb([upper, lower], { tip, target, pole, hingeSign }) {
    const { byName } = this.rig;
    this.place(upper, IDENTITY);
    const { upperLocal, bend, miss } = twoBoneIk({
      start: this.worlds[upper].position,
      upper: length(sub(byName[upper].origin, byName[lower].origin)),
      lower: length(sub(byName[lower].origin, tip)),
      target,
      pole,
      hingeSign,
      parentRotation: this.worlds[byName[upper].parent].rotation,
    });
    this.place(upper, upperLocal);
    this.place(lower, fromEuler([bend, 0, 0]));
    if (miss > REACH_TOLERANCE) this.misses.push(`${lower} ${miss.toFixed(1)} px short`);
  }

  placeLeg(side) {
    const [thigh, shin, foot] = [`thigh_${side}`, `shin_${side}`, `foot_${side}`];
    const goal = this.pose.feet[side];
    if (goal.thigh) {
      this.place(thigh, fromEuler(goal.thigh));
      this.place(shin, fromEuler([goal.shin, 0, 0]));
      this.place(foot, fromEuler(goal.ankle));
      return;
    }
    const { at, heel = 0, space = 'root' } = goal;
    const ankle = this.rig.byName[foot].origin;
    // The heel lifts around the ball of the foot, which stays where the sole is.
    const ball = [0, 0, this.rig.ball];
    const raised = add(ball, rotate(fromEuler([-heel, 0, 0]), sub([0, ankle[1] - (this.rig.sole ?? 0), ankle[2]], ball)));
    const { rotation } = this.worlds[space];
    this.placeLimb([thigh, shin], {
      tip: ankle,
      target: this.pointOf(space, add(at, raised)),
      pole: rotate(this.worlds.hips.rotation, [SIDES[side] * 0.15, 0, -1]),
      hingeSign: -1,
    });
    this.placeOriented(foot, multiply(rotation, fromEuler([-heel, 0, 0])));
  }

  placeArm(side) {
    const { at, space = 'root', onto, along, pole } = this.pose.hands[side];
    const target = onto
      ? this.pointOf(onto, add(this.rig.byName[onto].origin, [0, 0, -along]))
      : this.pointOf(space, at);
    this.placeLimb([`upper_arm_${side}`, `forearm_${side}`], {
      tip: this.rig.grip[side], target, pole: rotate(this.worlds[this.rig.mount ?? 'root'].rotation, pole), hingeSign: 1,
    });
    this.placeFree(`hand_${side}`);
    for (const bone of this.rig.bones) if (bone.held && bone.parent === `hand_${side}`) this.placeHeld(bone);
  }

  placeHeld({ name, parent, origin }) {
    const { dir, up, space = 'root', at, scale: boneScale } = this.pose.held[name];
    const frame = space === 'model' ? IDENTITY : this.worlds[space].rotation;
    const inHand = this.pointOf(parent, origin);
    const wanted = at?.space ? this.pointOf(at.space, at.point) : at?.point;
    const offset = at && scale(rotate(transpose(this.worlds[parent].rotation), sub(wanted, inHand)), at.weight);
    this.placeOriented(name, multiply(frame, aim(dir, up)), offset, boneScale);
  }
}

/**
 * Solves a pose. Root space means the model's own axes, carried along when the root turns or moves. The fields are:
 * - `root`, `hips`, `torso`, `chest`, `head` and any bone not listed below: `{ rot, pos, scale }` relative to the parent;
 * - `feet.right|left`: `{ at, heel, space }`, the sole under the ankle in root space (or in that of a mount), flat unless the heel is up by `heel`
 *   degrees; or the angles `{ thigh, shin, ankle }`, where only the shin is a single angle;
 * - `hands.right|left`: `{ at, space, pole }`, the grip in root space, or attached to the chest with `space: 'chest'`;
 *   or `{ onto, along, pole }`, a point of the weapon the other hand holds; `pole` is where the elbow points;
 * - `held.<weapon>`: `{ dir, up, space, at, scale }`: where its -Z and +Y point, relative to the bone `space` (default
 *   `root`) or to the `model`; `at: { point, space, weight }` pulls it out of the hand towards a point of the model
 *   space, or attached to the bone `space`;
 *   scale 0 hides it.
 * A pose without `feet` and `hands` is that of a rig without a biped's limbs: every bone is turned directly.
 * A rig that is not a plain biped brings `prepare(solver)`, which places what the biped stands or sits on.
 */
export function solve(rig, pose, previous = {}) {
  const solver = new PoseSolver(rig, pose, previous);
  rig.prepare?.(solver);
  if (pose.feet) placeBiped(solver, pose);
  for (const { name } of rig.bones) if (!solver.locals[name]) solver.placeFree(name);
  return solver;
}

function placeBiped(solver, pose) {
  for (const name of ['root', 'hips', 'torso', 'chest', 'head']) if (!solver.locals[name]) solver.placeFree(name);
  for (const side of Object.keys(SIDES)) solver.placeLeg(side);
  // A hand put on a weapon waits for the hand that holds this weapon.
  for (const side of Object.keys(SIDES).sort((a, b) => Boolean(pose.hands[a].onto) - Boolean(pose.hands[b].onto))) solver.placeArm(side);
}

/**
 * Completes the bones into a rig the solver can use. `grip` is the middle of the right fist, where a weapon is held;
 * `ball` is the Z of the ball of the foot. A bone marked `buried` rests under the ground on purpose. A rig may also get
 * `sole`, the height of the soles at rest (0 on foot), and `mount`, the bone the unit sits on, whose turn the elbows
 * follow instead of the root's.
 */
export function rigOf(bones, { grip, ball }) {
  return {
    bones,
    byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])),
    grip: { right: grip, left: [-grip[0], grip[1], grip[2]] },
    ball,
  };
}

/** Gives each bone its cubes: `cubesOf(name without side)` is written for the right side and mirrored for the left. */
export function dressBones(bones, cubesOf) {
  for (const bone of bones) {
    const cubes = cubesOf(bone.name.replace(/_(right|left)$/, ''));
    bone.cubes = bone.name.endsWith('_left') ? mirrored(cubes) : cubes;
  }
}

/** The leg angles of a pose, per side, as `[...thigh, shin, ...ankle]`: where a fall starts from. */
export function legAngles(rig, pose) {
  const { locals } = solve(rig, pose);
  return Object.fromEntries(Object.keys(SIDES).map((side) => [
    side, [...locals[`thigh_${side}`].rotation, locals[`shin_${side}`].rotation[0], ...locals[`foot_${side}`].rotation],
  ]));
}

/** The `feet` entry of a pose for the angles `legAngles` gives. */
export const bentLeg = ([x, y, z, shin, ...ankle]) => ({ thigh: [x, y, z], shin, ankle });

/** Solves a falling body: raised or lowered so that it always is `lift` px above the ground, whatever is in its hands. */
export function solveGrounded(rig, pose, previous, lift = 0) {
  const body = rig.bones.filter((bone) => !bone.held && !bone.buried && !rig.byName[bone.parent]?.held);
  const { y } = lowestPoint(body, solve(rig, pose, previous));
  const { pos = [0, 0, 0] } = pose.root ?? {};
  return solve(rig, { ...pose, root: { ...pose.root, pos: [pos[0], pos[1] - y + lift, pos[2]] } }, previous);
}

/**
 * The hands and weapons of a pose in root space, so that an attack can leave from it and come back to it. The root of
 * the pose must be at rest.
 */
export function inRootSpace(rig, pose) {
  const { worlds } = solve(rig, pose);
  const hands = {};
  for (const [side, hand] of Object.entries(pose.hands)) {
    const bone = worlds[`hand_${side}`];
    if (!hand.onto) hands[side] = { at: add(bone.position, rotate(bone.rotation, sub(rig.grip[side], bone.origin))) };
  }
  const held = {};
  for (const name of Object.keys(pose.held)) {
    const m = worlds[name].rotation;
    held[name] = { dir: [-m[2], -m[5], -m[8]], up: [m[1], m[4], m[7]] };
  }
  return { hands, held };
}

/** The lowest corner of some bones of a solved pose: to lay a body down, or to notice a weapon in the ground. */
export function lowestPoint(bones, { worlds, locals }) {
  let lowest = { y: Infinity };
  for (const bone of bones) {
    if (locals[bone.name].scale === 0) continue;
    const { position, rotation } = worlds[bone.name];
    for (const { name, from, to, origin = [0, 0, 0], rotation: turned = [0, 0, 0] } of bone.cubes) {
      const own = fromEuler(turned);
      for (let corner = 0; corner < 8; corner += 1) {
        const p = [0, 1, 2].map((axis) => (corner & (1 << axis) ? to : from)[axis]);
        const y = add(position, rotate(rotation, sub(add(origin, rotate(own, sub(p, origin))), bone.origin)))[1];
        if (y < lowest.y) lowest = { y, cube: name };
      }
    }
  }
  return lowest;
}
