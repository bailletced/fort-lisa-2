// Skeleton of a biped and its poses. A pose is written with readable intentions (hips and spine angles, where the
// hands and feet are, where the weapon points); the solver turns it into one local rotation and offset per bone.
import { add, aim, clamp, cross, dot, fromAxes, fromEuler, IDENTITY, length, multiply, normalize, rotate, scale, sub, toEuler, transpose } from './math.mjs';

export const SIDES = { right: 1, left: -1 };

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

/**
 * Bones shared by every biped, from its joints: hips, torso, chest, head (points), shoulder, elbow, wrist, grip, hip,
 * knee (points of the right side). The grip is the middle of the fist, where a weapon is held.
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
    );
  }
  return bones.map((bone) => ({ cubes: [], ...bone }));
}

/** Rotates the hinge pair (shoulder and elbow, or hip and knee) so that its tip, `reach` below the hinge, is at `target`. */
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

/**
 * Solves a pose. `pose` fields, all optional:
 * - `root`, `hips`, `torso`, `chest`, `head`, and any other bone: `{ rot, pos, scale }`, relative to its parent;
 * - `feet.right|left`: `[x, y, z]` of the sole under the ankle, in model space (leg solved; `heel: true` keeps the
 *   whole tilted boot above the ground), or `{ thigh, shin }` angles;
 * - `hands.right|left`: `{ at, space, pole }`, the grip in model space (`space: 'chest'` follows the chest from its
 *   rest place), or `{ onto: weapon, along }`, a point of a weapon held by the other hand, or `{ arm, elbow }` angles;
 * - `held.<weapon>`: `{ dir, up, space, at }`: where its -Z and +Y point, relative to the bone `space` (default `root`)
 *   or to the `model`; `at: { point, weight }` pulls it out of the hand towards a point of the model space.
 */
export function solve(rig, pose, previous = {}) {
  const locals = {};
  const worlds = {};
  const byName = rig.byName;
  const place = (name, rotation, offset = [0, 0, 0], boneScale = 1) => {
    const bone = byName[name];
    const parent = bone.parent ? worlds[bone.parent] : { rotation: IDENTITY, position: [0, 0, 0], origin: [0, 0, 0] };
    const euler = toEuler(rotation, previous[name]?.rotation);
    worlds[name] = {
      origin: bone.origin,
      rotation: multiply(parent.rotation, rotation),
      position: add(parent.position, rotate(parent.rotation, add(sub(bone.origin, parent.origin), offset))),
    };
    locals[name] = { rotation: euler, position: offset, scale: boneScale };
  };
  const free = (name) => {
    const { rot = [0, 0, 0], pos = [0, 0, 0], scale: boneScale = 1 } = pose[name] ?? {};
    place(name, fromEuler(rot), pos, boneScale);
  };
  const pointOf = (name, restPoint) => add(worlds[name].position, rotate(worlds[name].rotation, sub(restPoint, byName[name].origin)));
  const misses = [];

  for (const name of ['root', 'hips', 'torso', 'chest', 'head']) free(name);
  const rootSpace = (p) => pointOf('root', p);

  for (const side of Object.keys(SIDES)) {
    const foot = pose.feet?.[side];
    const [thigh, shin] = [`thigh_${side}`, `shin_${side}`];
    if (foot && !Array.isArray(foot) && !foot.at) {
      place(thigh, fromEuler(foot.thigh));
      place(shin, fromEuler([foot.shin, 0, 0]));
      continue;
    }
    const { at, planted } = Array.isArray(foot) ? { at: foot, planted: true } : foot ?? { at: rig.foot[side], planted: true };
    let lift = 0;
    // A planted boot tilts with the shin: raise the ankle until its lowest corner touches the ground.
    for (let pass = 0; pass < (planted ? 4 : 1); pass += 1) {
      place(thigh, IDENTITY);
      const leg = twoBoneIk({
        start: worlds[thigh].position,
        upper: length(sub(byName[thigh].origin, byName[shin].origin)),
        lower: byName[shin].origin[1],
        target: rootSpace([at[0], at[1] + lift, at[2]]),
        pole: rotate(worlds.hips.rotation, [SIDES[side] * 0.15, 0, -1]),
        hingeSign: -1,
        parentRotation: worlds.hips.rotation,
      });
      place(thigh, leg.upperLocal);
      place(shin, fromEuler([leg.bend, 0, 0]));
      if (planted) {
        lift += at[1] - lowestPoint([byName[shin]], { worlds }).y;
      }
    }
  }

  const arm = (side, target, pole = [SIDES[side] * 0.5, -0.6, 1]) => {
    const [upperArm, forearm, hand] = [`upper_arm_${side}`, `forearm_${side}`, `hand_${side}`];
    place(upperArm, IDENTITY);
    const solved = twoBoneIk({
      start: worlds[upperArm].position,
      upper: length(sub(byName[upperArm].origin, byName[forearm].origin)),
      lower: length(sub(byName[forearm].origin, rig.grip[side])),
      target,
      pole: rotate(worlds.root.rotation, pole),
      hingeSign: 1,
      parentRotation: worlds.chest.rotation,
    });
    place(upperArm, solved.upperLocal);
    place(forearm, fromEuler([solved.bend, 0, 0]));
    place(hand, fromEuler(pose[hand]?.rot ?? [0, 0, 0]));
    if (solved.miss > 0.6) misses.push(`${side} hand ${solved.miss.toFixed(1)} short`);
  };
  const hold = (side) => {
    for (const bone of rig.bones.filter((b) => b.parent === `hand_${side}` && b.held)) {
      const { dir, up = [0, 1, 0], space = 'root', at, scale: boneScale = 1 } = pose.held?.[bone.name] ?? { dir: [0, 0, -1] };
      const hand = worlds[bone.parent];
      const frame = space === 'model' ? IDENTITY : worlds[space].rotation;
      const local = multiply(transpose(hand.rotation), multiply(frame, aim(dir, up)));
      let offset = [0, 0, 0];
      if (at) {
        const inHand = pointOf(bone.parent, bone.origin);
        offset = scale(rotate(transpose(hand.rotation), sub(at.point, inHand)), at.weight ?? 1);
      }
      place(bone.name, local, offset, boneScale);
      for (const child of rig.bones.filter((b) => b.parent === bone.name)) free(child.name);
    }
  };
  const hands = Object.entries(pose.hands).sort(([, a], [, b]) => (a.onto ? 1 : 0) - (b.onto ? 1 : 0));
  for (const [side, hand] of hands) {
    if (hand.arm) {
      place(`upper_arm_${side}`, fromEuler(hand.arm));
      place(`forearm_${side}`, fromEuler([hand.elbow ?? 0, 0, 0]));
      place(`hand_${side}`, fromEuler(pose[`hand_${side}`]?.rot ?? [0, 0, 0]));
    } else if (hand.onto) {
      const weapon = byName[hand.onto];
      arm(side, pointOf(weapon.name, add(weapon.origin, [0, 0, -hand.along])), hand.pole);
    } else {
      arm(side, hand.space === 'chest' ? pointOf('chest', hand.at) : rootSpace(hand.at), hand.pole);
    }
    hold(side);
  }
  for (const bone of rig.bones) if (!locals[bone.name]) free(bone.name);
  return { locals, worlds, misses };
}

/** Completes the bones into a rig the solver can use. */
export function rigOf(bones, { grip, foot }) {
  const left = ([x, y, z]) => [-x, y, z];
  return {
    bones,
    byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])),
    grip: { right: grip, left: left(grip) },
    foot: { right: foot, left: left(foot) },
  };
}

/** Solves a falling body: raised or lowered so that it always just touches the ground, whatever is in its hands. */
export function solveGrounded(rig, pose, previous) {
  const body = rig.bones.filter((bone) => !bone.held && !rig.byName[bone.parent]?.held);
  const { y } = lowestPoint(body, solve(rig, pose, previous));
  const { pos = [0, 0, 0] } = pose.root ?? {};
  return solve(rig, { ...pose, root: { ...pose.root, pos: [pos[0], pos[1] - y, pos[2]] } }, previous);
}

/** The same pose with its hands and weapons in root space, so that an attack can leave from it and come back to it. */
export function inRootSpace(rig, pose) {
  const { worlds } = solve(rig, pose);
  const toRoot = transpose(worlds.root.rotation);
  const hands = {};
  for (const [side, hand] of Object.entries(pose.hands)) {
    const bone = worlds[`hand_${side}`];
    hands[side] = hand.onto ? hand : { ...hand, space: 'root', at: add(bone.position, rotate(bone.rotation, sub(rig.grip[side], bone.origin))) };
  }
  const held = {};
  for (const name of Object.keys(pose.held)) {
    const m = multiply(toRoot, worlds[name].rotation);
    held[name] = { ...pose.held[name], space: 'root', dir: [-m[2], -m[5], -m[8]], up: [m[1], m[4], m[7]] };
  }
  return { ...pose, hands, held };
}

/** The lowest corner of some bones of a solved pose: to plant a boot, to lay a body down, to notice a weapon in the ground. */
export function lowestPoint(bones, { worlds, locals = {} }) {
  let lowest = { y: Infinity };
  for (const bone of bones) {
    if (locals[bone.name]?.scale === 0) continue;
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
