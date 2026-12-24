// Troll: hunched, 38 px wide (radius 1.2) and 2.8 blocks tall, arms down to its knees; fur mantle, neutral loincloth
// (tintable) and an iron-bound club.
import { add, scale, track } from './math.mjs';
import { bake } from './clips.mjs';
import { flee, hit, idle, walk } from './gaits.mjs';
import { drawing, rivets } from './painter.mjs';
import { bentLeg, biped, both, cube, dressBones, inRootSpace, legAngles, rigOf } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const JOINTS = {
  hips: [0, 16, 0], torso: [0, 18, 0], chest: [0, 26, 0], head: [0, 35, -6],
  shoulder: [14, 34.5, 0], elbow: [14, 24, 0], wrist: [14, 14, 0], hip: [6, 16, 0], knee: [6, 9, 0], ankle: [6, 3, 0],
};
const GRIP = [14, 11, 0];

const EYES = [
  '..........',
  '..........',
  '..........',
  'dddd..dddd',
  'dyyd..dyyd',
  'dykd..dkyd',
  'dyyd..dyyd',
  '.dd....dd.',
];
const EYES_LEGEND = { d: ['trollSkin', 0.12], y: ['brass', 0.85], k: ['dark', 0.1] };

const loinclothHem = ({ face, w, h, set }) => {
  if (face !== 'north' && face !== 'south') return;
  for (let x = 0; x < w; x += 1) if (x % 4 !== 1) set(x, h - 1, 'cloth', 0.15);
};


function jaw() {
  return {
    name: 'jaw', parent: 'head', origin: [0, 35.6, -7],
    cubes: [
      cube('jaw', 'trollSkin', [-5.4, 32, -16.4], [5.4, 35.2, -5.5], { light: -0.04 }),
      cube('gums', 'mouth', [-4.6, 35, -15.6], [4.6, 35.5, -7]),
      ...both([
        cube('tusk', 'bone', [3.9, 34.2, -17], [5.7, 36.6, -15.4]),
        cube('tusk_tip', 'bone', [4.3, 36.4, -16.8], [5.5, 38.1, -15.8], { light: 0.12 }),
        cube('tooth', 'bone', [0.6, 35, -16.2], [1.9, 36.1, -15.4]),
      ]),
    ],
  };
}

function belly() {
  return {
    name: 'belly', parent: 'torso', origin: [0, 24, -5],
    cubes: [
      cube('belly', 'trollBelly', [-8.6, 17.4, -10.6], [8.6, 28, -5.5]),
      cube('belly_bulge', 'trollBelly', [-6.4, 18.6, -12], [6.4, 26, -10.2], { light: 0.05 }),
      cube('navel', 'trollBelly', [-0.8, 20.6, -12.3], [0.8, 22, -11.8], { light: -0.4 }),
    ],
  };
}

function club() {
  const [gx, gy] = GRIP;
  const round = (name, material, half, z0, z1, extra) => cube(name, material, [gx - half, gy - half, z0], [gx + half, gy + half, z1], extra);
  const spikes = [[0, 1], [0, -1], [1, 0], [-1, 0]].flatMap(([sx, sy]) => [-14.5, -20].map((z) => cube('spike', 'steel',
    [gx + sx * 5 - 0.9, gy + sy * 5 - 0.9, z - 0.9], [gx + sx * 5 + 0.9, gy + sy * 5 + 0.9, z + 0.9], { light: 0.1 })));
  return {
    name: 'club', parent: 'hand_right', origin: GRIP, held: true,
    cubes: [
      round('club_handle', 'wood', 1.4, -9, 8.5),
      round('club_pommel', 'darkSteel', 1.9, 8, 10),
      round('club_wrap', 'leather', 1.65, -3.5, 6.5),
      round('club_neck', 'wood', 2.5, -12.5, -8),
      round('club_head', 'wood', 4, -23.5, -12),
      round('club_end', 'wood', 3.2, -25.5, -23.3),
      round('club_band', 'darkSteel', 4.35, -13.4, -11.8, { decal: rivets }),
      round('club_band', 'darkSteel', 4.35, -18, -16.4, { decal: rivets }),
      round('club_band', 'darkSteel', 4.35, -23, -21.4, { decal: rivets }),
      ...spikes,
    ],
  };
}

function rig() {
  const cubesOf = {
    hips: [
      cube('pelvis', 'trollSkin', [-9, 13, -6], [9, 20, 6.5]),
      cube('belt', 'leather', [-9.8, 17, -7], [9.8, 19.6, 7.2]),
      cube('belt_buckle', 'bone', [-2.2, 16.4, -8], [2.2, 20.2, -6.6]),
      cube('loincloth', 'cloth', [-4.8, 6.5, -7.6], [4.8, 17.4, -6.6], { decal: loinclothHem }),
      cube('loincloth', 'cloth', [-5.2, 6.5, 6.6], [5.2, 17.4, 7.6], { decal: loinclothHem }),
      ...both([cube('fur_skirt', 'fur', [4.4, 10.5, -7.1], [10.2, 17.4, 7.2])]),
    ],
    torso: [cube('waist', 'trollSkin', [-10, 17.5, -6.5], [10, 27.5, 7.5])],
    chest: [
      cube('ribs', 'trollSkin', [-12, 25.5, -7], [12, 36.5, 7.5]),
      ...both([cube('pectoral', 'trollSkin', [0.4, 27.8, -8.4], [10.4, 33.6, -6.4], { light: 0.06 })]),
      cube('hump', 'trollSkin', [-9, 33, -1], [9, 40.5, 9.5], { light: -0.06 }),
      cube('mantle', 'fur', [-13, 34, -5.5], [13, 38, 9]),
      cube('mantle_back', 'fur', [-11, 26, 7.2], [11, 36, 9.6]),
      cube('neck', 'trollSkin', [-4.8, 31.5, -8], [4.8, 39, 0], { light: -0.1 }),
      cube('strap', 'leather', [-1.3, 23.4, -8.8], [1.3, 38.6, -7.6], { origin: [0, 31, -8], rotation: [0, 0, 42] }),
      ...[-3.2, 0, 3.2].map((x) => cube('trophy', 'bone', [x - 0.7, 24.6 + Math.abs(x) * 0.3, -9.4], [x + 0.7, 27 + Math.abs(x) * 0.3, -8.5])),
    ],
    head: [
      cube('skull', 'trollSkin', [-5, 35, -15], [5, 43, -4], { decal: (p) => p.face === 'north' && drawing(EYES, EYES_LEGEND)(p) }),
      cube('scalp', 'trollSkin', [-3.8, 42.6, -13], [3.8, 44, -4.6], { light: -0.05 }),
      cube('brow', 'trollSkin', [-5.6, 40.2, -16.2], [5.6, 42, -14], { light: -0.05 }),
      cube('nose', 'trollSkin', [-1.6, 35.8, -17.6], [1.6, 39.6, -14.6], { light: 0.1 }),
      cube('nose_tip', 'trollSkin', [-2.2, 35.4, -18.2], [2.2, 37.2, -15.6], { light: 0.05 }),
      cube('crest', 'fur', [-1.4, 42.8, -11], [1.4, 46, -2.6]),
      ...both([
        cube('ear', 'trollSkin', [4.8, 37.6, -10.4], [9, 41, -9], { origin: [5, 39, -9.5], rotation: [0, 0, 18] }),
        cube('ear_ring', 'brass', [8, 37.2, -10.2], [8.9, 38.8, -9.3]),
      ]),
    ],
    upper_arm: [
      cube('upper_arm', 'trollSkin', [10.4, 23, -4], [18, 36, 4.2]),
      cube('shoulder', 'trollSkin', [10, 31, -4.8], [18.8, 37.4, 5], { light: 0.04 }),
    ],
    forearm: [
      cube('forearm', 'trollSkin', [10.2, 13.8, -4.2], [18, 25, 4]),
      cube('wrist_wrap', 'leather', [9.8, 14.4, -4.6], [18.4, 18.4, 4.4]),
      cube('wrist_stud', 'brass', [13.2, 15.4, -5.1], [15, 17.2, -4.5]),
    ],
    hand: [
      cube('palm', 'trollSkin', [10.6, 8, -3.6], [17.6, 14.4, 3.6], { light: -0.06 }),
      cube('thumb', 'trollSkin', [9.6, 9.6, -5], [12, 13, -2], { light: -0.04 }),
      cube('knuckles', 'trollSkin', [11, 7.4, -4.1], [17.2, 9.8, 1.4], { light: -0.12 }),
    ],
    thigh: [cube('thigh', 'trollSkin', [2, 7.5, -4.6], [10.2, 17, 4.8])],
    shin: [
      cube('shin', 'trollSkin', [2.2, 2.4, -3.8], [9.8, 9.6, 4]),
      cube('knee_wrap', 'leather', [1.9, 5.8, -4.6], [10.1, 8.6, 4.5]),
    ],
    foot: [
      cube('foot', 'trollSkin', [1.6, 0, -6.4], [10.4, 3.2, 4.6], { light: -0.06 }),
      ...[2, 4.9, 7.8].map((x) => cube('toe', 'bone', [x, 0, -7.6], [x + 2.1, 1.6, -6.2])),
    ],
  };
  const bones = biped(JOINTS);
  dressBones(bones, (name) => cubesOf[name] ?? []);
  bones.find((bone) => bone.name === 'upper_arm_left').cubes.push(
    cube('pauldron', 'darkSteel', [-19.8, 32.4, -5.6], [-10.6, 38.6, 5.8], { decal: rivets }),
    ...[-3.4, 2].map((z) => cube('pauldron_spike', 'steel', [-17, 38.4, z], [-15, 41.4, z + 2], { light: 0.1 })),
  );
  return rigOf([...bones, jaw(), belly(), club()], { grip: GRIP, ball: -7.2 });
}

export function troll() {
  const { windupTicks, attackTicks, deathTicks, speed } = unitNumbers('troll');
  const r = rig();
  const stance = {
    hips: { pos: [0, -1, 0], rot: [0, -5, 0] },
    torso: { rot: [-5, 0, 0] },
    chest: { rot: [-7, -4, 0] },
    head: { rot: [9, 8, 0] },
    feet: { right: { at: [7.4, 0, 2] }, left: { at: [-7.2, 0, -2] } },
    hands: {
      right: { space: 'chest', at: [18, 14.5, -8], pole: [1, -0.2, 0.8] },
      left: { space: 'chest', at: [-17.5, 13.5, -5], pole: [-1, -0.2, 0.8] },
    },
    held: { club: { space: 'chest', dir: [0.05, 0.16, -1], up: [0, 1, 0] } },
  };
  const walkStance = { ...stance, held: { club: { ...stance.held.club, dir: [-0.1, 0.5, -0.9] } } };
  const gait = {
    ticks: 20, speed, contact: 0.42, lift: 4, crouch: 2.7, bob: 0.7, lean: -12, twist: 8, sway: 4, armSwing: [0, 1, 2.8], footX: 6.4,
    extra: (p) => ({ belly: { pos: [0, 0.7 * Math.sin(4 * Math.PI * p), 0] } }),
  };
  return {
    bones: r.bones, texture: { size: 128, density: 1 },
    animations: [
      idle(r, stance, {
        ticks: 60, breath: 2,
        extra: (lungs) => ({ belly: { pos: [0, 0.2 * lungs, -0.9 * lungs] }, jaw: { rot: [-5 * lungs, 0, 0] } }),
      }),
      walk(r, walkStance, gait),
      flee(r, stance, {
        gait,
        hands: {
          right: { space: 'chest', at: [13, 48, -8], pole: [1, 0, 0.2] },
          left: { space: 'chest', at: [-9, 48, -10], pole: [-1, 0, 0.2] },
        },
        held: { club: { space: 'chest', dir: [0.5, 0.5, 0.7], up: [0, 0.8, -0.6] } },
      }),
      hit(r, stance, { recoil: 0.8, extra: (s) => ({ jaw: { rot: [-18 * s, 0, 0] }, belly: { pos: [0, 0.4 * s, 0.8 * s] } }) }),
      death(r, stance, deathTicks),
      smash(r, stance, windupTicks, attackTicks),
    ],
  };
}

/** Raises the club behind the head, then brings it down on the ground in front, bending the whole back. */
function smash(r, stance, windupTicks, attackTicks) {
  const [impact, end] = [seconds(windupTicks), seconds(attackTicks)];
  const ready = inRootSpace(r, stance);
  const from = ready.held.club;
  const [cocked, over] = [impact - 0.25, impact - 0.1];
  const right = track([[0, ready.hands.right.at], [cocked, [15, 46, 5]], [over, [13, 44, -12], 'in'], [impact, [8, 14, -25], 'linear'], [impact + 0.15, [8, 13.4, -25]], [end, ready.hands.right.at]]);
  const dir = track([[0, from.dir], [cocked * 0.5, [0.3, 0.5, -0.8]], [cocked, [0.1, 0.35, 0.9]], [over, [0, 0.95, -0.3], 'in'], [impact, [0, -0.3, -0.95], 'linear'], [impact + 0.15, [0, -0.3, -0.95]], [end, from.dir]]);
  const up = track([[0, from.up], [cocked * 0.5, [0, 0.8, 0.5]], [cocked, [0, 1, -0.3]], [over, [0, 0.3, 0.95], 'in'], [impact, [0, 0.95, -0.3], 'linear'], [end, from.up]]);
  // The left arm balances the blow: stretched out in front, then thrown back.
  const left = track([[0, ready.hands.left.at], [cocked, [-20, 25, -15]], [impact, [-25, 18, 0], 'in'], [impact + 0.15, [-25, 18, 1]], [end, ready.hands.left.at]]);
  // How much of the stance's twist is left: the blow is struck square.
  const twisted = track([[0, 1], [cocked * 0.7, 0], [impact + 0.15, 0], [end - 0.1, 1], [end, 1]]);
  const back = track([[0, 0], [cocked, 20], [over, 8, 'in'], [impact, -44, 'linear'], [impact + 0.15, -46], [end, 0]]);
  const hips = track([[0, stance.hips.pos], [cocked, [0, -0.6, 1.8]], [impact, [0, -3, -2], 'in'], [impact + 0.15, [0, -3.2, -2]], [end, stance.hips.pos]]);
  const mouth = track([[0, 0], [cocked, -26], [impact, -32], [impact + 0.15, -14], [end, 0]]);
  return bake(r, {
    name: 'smash', ticks: attackTicks, keep: [windupTicks],
    pose: (t) => {
      const twist = twisted(t);
      return {
        hips: { pos: hips(t), rot: [back(t) * 0.15, stance.hips.rot[1] * twist, 0] },
        torso: { rot: [stance.torso.rot[0] + back(t) * 0.4, 0, 0] },
        chest: { rot: [stance.chest.rot[0] + back(t) * 0.45, stance.chest.rot[1] * twist, 0] },
        head: { rot: [stance.head.rot[0] - back(t) * 0.6, stance.head.rot[1] * twist, 0] },
        jaw: { rot: [mouth(t), 0, 0] },
        belly: { pos: [0, back(t) * 0.02, back(t) * 0.03] },
        feet: stance.feet,
        hands: { right: { at: right(t), pole: [1, -0.1, 0.6] }, left: { at: left(t), pole: [-1, -0.1, 0.6] } },
        held: { club: { dir: dir(t), up: up(t) } },
      };
    },
  });
}

/** Staggers back, drops on its knees, then slams face down and lies still. */
function death(r, stance, ticks) {
  const end = seconds(ticks);
  const [knees, ground, settle] = [0.6, 1.1, 1.3];
  const tilt = track([[0, 0], [0.2, 6], [knees, -8], [ground, -92, 'in'], [ground + 0.1, -86, 'out'], [settle, -90, 'in'], [end, -90]]);
  // What is left of the stance: it fades while the knees give way.
  const stood = track([[0, 1], [knees, 0], [end, 0]]);
  const standing = legAngles(r, stance);
  const leg = (side, roll, spread) => track([[0, standing[side]], [knees, [22 + spread, 0, roll, -98, -30, 0, 0]], [ground, [6 + spread, 0, roll, -16, -18, 0, 0]], [end, [6 + spread, 0, roll, -16, -18, 0, 0]]]);
  const [rightLeg, leftLeg] = [leg('right', 5, 0), leg('left', -5, -6)];
  const spine = track([[0, 0], [0.2, 12], [knees, -14], [ground, 0], [end, 0]]);
  const neck = track([[0, [0, 0, 0]], [0.2, [26, 0, 0]], [knees, [-14, 0, 0]], [ground, [30, 28, 0]], [end, [30, 28, 0]]]);
  const mouth = track([[0, 0], [0.2, -30], [knees, -10], [ground, -4], [end, -4]]);
  const arm = (from, x, y) => track([[0, from], [0.2, [from[0] * 1.1, 22, -8]], [knees, [x * 16, 14, -8]], [ground, [x * 26, y, -6]], [end, [x * 26, y, -6]]]);
  const right = arm(stance.hands.right.at, 1, 44);
  const left = arm(stance.hands.left.at, -1, 24);
  const { held } = inRootSpace(r, stance);
  const clubDir = track([[0, held.club.dir], [knees, [0.4, -0.12, -0.9]], [ground, [0.75, 0, -0.65]], [end, [0.75, 0, -0.65]]]);
  const drop = track([[0, 0], [knees, 0], [ground, 1, 'in'], [end, 1]]);
  return bake(r, {
    name: 'death', ticks, loop: 'hold', falling: true,
    pose: (t) => ({
      root: { rot: [tilt(t), 0, 0] },
      hips: { pos: scale(stance.hips.pos, stood(t)), rot: scale(stance.hips.rot, stood(t)) },
      torso: { rot: add([spine(t) * 0.5, 0, 0], scale(stance.torso.rot, stood(t))) },
      chest: { rot: add([spine(t) * 0.5, 0, 0], scale(stance.chest.rot, stood(t))) },
      head: { rot: add(neck(t), scale(stance.head.rot, stood(t))) },
      jaw: { rot: [mouth(t), 0, 0] },
      feet: { right: bentLeg(rightLeg(t)), left: bentLeg(leftLeg(t)) },
      hands: { right: { space: 'chest', at: right(t), pole: [1, 0, 1] }, left: { space: 'chest', at: left(t), pole: [-1, 0, 1] } },
      held: { club: { space: 'model', dir: clubDir(t), up: [0, 1, 0], at: { point: [27, 5, -34], weight: drop(t) } } },
    }),
  });
}
