// The body shared by the three human units, 31 px (1.9 block) tall, and the way they fall.
import { add, scale, track } from './math.mjs';
import { bake } from './clips.mjs';
import { bentLeg, biped, cube, dressBones, inRootSpace, legAngles, rigOf, solve } from './rig.mjs';
import { drawing } from './painter.mjs';
import { seconds } from './units.mjs';

const JOINTS = {
  hips: [0, 13, 0], torso: [0, 15, 0], chest: [0, 18.5, 0], head: [0, 25, 0.2],
  shoulder: [5.3, 23.4, 0], elbow: [5.3, 18.4, 0], wrist: [5.3, 13.9, 0], hip: [2, 13, 0], knee: [2, 6.7, 0], ankle: [2, 1.9, 0],
};
/** Middle of the right fist; the weapons are built around it. */
export const GRIP = [5.3, 12.8, 0];

const FACE = [
  'hhhhhhhhhh',
  'hh......hh',
  'h........h',
  '..........',
  '.hhh..hhh.',
  '.wbs..sbw.',
  '..s.ll.s..',
  '....ll....',
  '..hhllhh..',
  '.hhhhhhhh.',
  '.hhmmmmhh.',
  '..hhhhhh..',
];
const FACE_LEGEND = { h: ['hair', 0.45], w: ['cloth', 0.85], b: ['dark', 0.2], s: ['skin', 0.3], l: ['skin', 0.85], m: ['mouth', 0.75] };

/**
 * @param dress bone name without its side → extra cubes; those of arms and legs are written for the right side and mirrored
 * @param materials of the bare body: torso, sleeve, cuff, glove, breeches, shin, boot
 * @param slim px taken off the width and depth of the body and limbs
 * @param weapons bones held by a hand, or worn
 */
export function human({ materials: m, dress, weapons, slim = 0 }) {
  const bones = biped(JOINTS);
  const s = slim / 2;
  const limb = {
    upper_arm: [cube('sleeve', m.sleeve, [3.95 + s, 18.1, -1.45 + s], [6.75 - s, 24.2, 1.45 - s])],
    forearm: [cube('cuff', m.cuff, [4.1 + s, 13.8, -1.25 + s], [6.5 - s, 18.6, 1.25 - s])],
    hand: [
      cube('palm', m.glove, [4.25, 11.8, -1.25], [6.35, 14, 1.25]),
      cube('thumb', m.glove, [3.75, 12.2, -1.6], [4.6, 13.7, -0.5]),
    ],
    thigh: [cube('thigh', m.breeches, [0.2 + s, 6.2, -1.85 + s], [3.75 - s, 13.4, 1.85 - s])],
    shin: [
      cube('shin', m.shin, [0.5 + s, 1.2, -1.55 + s], [3.5 - s, 7, 1.55 - s])],
    foot: [
      cube('boot', m.boot, [0.35 + s, 0, -1.9], [3.65 - s, 2.2, 1.9]),
      cube('toe', m.boot, [0.55 + s, 0, -3.5], [3.45 - s, 1.3, -1.7], { light: 0.05 }),
    ],
  };
  const body = {
    hips: [cube('pelvis', m.breeches, [-3.6 + s, 12, -2.1 + s], [3.6 - s, 15.3, 2.1 - s])],
    torso: [cube('belly', m.torso, [-3.3 + s, 14.8, -1.95 + s], [3.3 - s, 18.8, 1.95 - s])],
    chest: [
      cube('ribs', m.torso, [-4 + s, 18.3, -2.3 + s], [4 - s, 24.4, 2.3 - s]),
      cube('neck', 'skin', [-1.4, 24, -1.3], [1.4, 25.8, 1.5], { light: -0.12 }),
    ],
    head: [
      cube('skull', 'skin', [-2.5, 25.1, -2.7], [2.5, 31, 2.7], { decal: (p) => p.face === 'north' && drawing(FACE, FACE_LEGEND)(p) }),
      cube('nose', 'skin', [-0.5, 26.7, -3.3], [0.5, 28.2, -2.6], { light: 0.1 }),
      cube('hair', 'hair', [-2.7, 27.4, -0.2], [2.7, 31.2, 2.95]),
    ],
  };
  dressBones(bones, (name) => [...(body[name] ?? limb[name] ?? []), ...(dress[name] ?? [])]);
  return rigOf([...bones, ...weapons], { grip: GRIP, ball: -2.6 });
}

/**
 * Knees give way, then the body falls on its back (or face down), and lies still until the unit is removed.
 * `drop` gives, per weapon, where it ends on the ground: `{ point, dir, up }` in model space.
 */
export function humanDeath(rig, stance, { ticks, forward = false, drop }) {
  const end = seconds(ticks);
  const s = forward ? -1 : 1;
  const [buckle, ground, settle] = [0.3, 0.75, 0.9];
  const tilt = track([[0, 0], [0.1, 5 * s], [buckle, 9 * s], [ground, 92 * s, 'in'], [ground + 0.08, 87 * s, 'out'], [settle, 90 * s, 'in'], [end, 90 * s]]);
  // What is left of the stance: it fades while the knees give way.
  const stood = track([[0, 1], [buckle, 0], [end, 0]]);
  const standing = legAngles(rig, stance);
  const leg = (side, roll, thigh, shin) => track([[0, standing[side]], [buckle, [38, 0, roll, -72, 25, 0, 0]], [ground, [thigh, 0, roll, shin, -18, 0, 0]], [end, [thigh, 0, roll, shin, -18, 0, 0]]]);
  // Lying on its back a bent knee points up; face down, a bent shin does.
  const [right, left] = forward ? [leg('right', 8, 4, -28), leg('left', -7, -3, -6)] : [leg('right', 8, 28, -52), leg('left', -7, 3, -5)];
  const spine = track([[0, 0], [0.1, 14], [buckle, forward ? -18 : 10], [ground, forward ? 6 : 0], [end, forward ? 6 : 0]]);
  const turn = track([[0, 0], [buckle, 4], [ground, 12], [end, 12]]);
  const neck = track([[0, [0, 0, 0]], [0.1, [18, -10, 0]], [ground, forward ? [22, 48, 0] : [2, -38, 6]], [end, forward ? [22, 48, 0] : [2, -38, 6]]]);
  const solved = solve(rig, stance);
  const hands = {};
  for (const [side, x] of [['right', 1], ['left', -1]]) {
    const from = solved.restPointOf('chest', solved.pointOf(`hand_${side}`, rig.grip[side]));
    const flung = side === 'right' ? [13.2, 25.5, forward ? -0.8 : 0.8] : [-12, 17.5, forward ? -0.8 : 0.8];
    hands[side] = track([[0, from], [0.1, [from[0] + x, from[1] + 2, from[2]]], [buckle, [x * 8, 19, -5]], [ground, flung], [end, flung]]);
  }
  // The elbows end up pointing at the feet, along the ground, rather than under the body, which would lie on them.
  const elbows = track([[0, [1, -0.6, 1]], [buckle, [1, -0.6, 0.6]], [ground, [0.3, -1, 0]], [end, [0.3, -1, 0]]]);
  const { held } = inRootSpace(rig, stance);
  const weapons = Object.entries(drop).map(([name, place]) => [name, {
    dir: track([[0, held[name].dir], [buckle, held[name].dir], [ground, place.dir], [end, place.dir]]),
    up: track([[0, held[name].up], [buckle, held[name].up], [ground, place.up], [end, place.up]]),
    weight: track([[0, 0], [buckle, 0], [ground, 1, 'in'], [end, 1]]),
    point: place.point,
  }]);
  return bake(rig, {
    name: 'death', ticks, loop: 'hold', falling: true,
    pose: (t) => ({
      root: { rot: [tilt(t), 0, 0] },
      hips: { pos: scale(stance.hips.pos, stood(t)), rot: scale(stance.hips.rot, stood(t)) },
      torso: { rot: [spine(t) * 0.5, 0, 0] },
      chest: { rot: add([spine(t) * 0.5, turn(t), 0], scale(stance.chest.rot, stood(t))) },
      head: { rot: add(neck(t), scale(stance.head.rot, stood(t))) },
      feet: { right: bentLeg(right(t)), left: bentLeg(left(t)) },
      hands: {
        right: { space: 'chest', at: hands.right(t), pole: elbows(t) },
        left: { space: 'chest', at: hands.left(t), pole: [-elbows(t)[0], elbows(t)[1], elbows(t)[2]] },
      },
      held: Object.fromEntries(weapons.map(([name, w]) => [name, {
        space: 'model', dir: w.dir(t), up: w.up(t), at: { point: w.point, weight: w.weight(t) },
      }])),
    }),
  });
}
