// The hunter of the light: gaunt, upright and stooped where the hound is low, a band of cold blue light for eyes, all
// around its hood, and a long pale veil that hangs behind it and flies when it runs. Its claws shine like its eyes.
import { bake } from './clips.mjs';
import { hit, idle, walk } from './gaits.mjs';
import { add, scale, track } from './math.mjs';
import { bentLeg, biped, both, cube, dressBones, inRootSpace, legAngles, rigOf } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const TURN = Math.PI * 2;
const JOINTS = {
  hips: [0, 20, 0], torso: [0, 22, 0], chest: [0, 28, 0], head: [0, 36.5, -1],
  shoulder: [6, 35, 0], elbow: [6.6, 25, 0], wrist: [6.8, 14.5, 0], hip: [2.6, 20, 0], knee: [2.6, 11, 0], ankle: [2.6, 2.5, 0],
};
const GRIP = [6.8, 12, 0];

/** The hem of the veil, in rags: `[x, width, length]`. */
const RAGS = [[-5.4, 2.2, 8], [-3, 2, 11], [-0.8, 2.2, 7], [1.6, 1.8, 12], [3.6, 2, 9]];

/** `glow_`: these bones shine by themselves (WseeModelPack). */
function claws(side) {
  const sign = side === 'right' ? 1 : -1;
  return {
    name: `glow_claws_${side}`, parent: `hand_${side}`, origin: [sign * 6.8, 11, 0],
    cubes: [-1.7, 0, 1.7].map((x) => cube('claw', 'frost', [sign * 6.8 + x - 0.45, 5.4, -1.9], [sign * 6.8 + x + 0.45, 10.6, -0.9], { origin: [sign * 6.8, 10.4, -1.4], rotation: [16, 0, 0] })),
  };
}

function rig() {
  const cubesOf = {
    hips: [
      cube('pelvis', 'gloom', [-3.8, 18, -2], [3.8, 22.4, 2.2]),
      cube('rag_front', 'veil', [-2.6, 9, -2.8], [2.6, 21, -2.1], { light: -0.3 }),
    ],
    torso: [
      cube('waist', 'gloom', [-2.7, 21.6, -1.6], [2.7, 28.6, 1.8], { light: -0.1 }),
      cube('spine', 'bone', [-0.7, 21, 1.6], [0.7, 29, 2.6], { light: -0.3 }),
    ],
    chest: [
      cube('ribs', 'gloom', [-4.6, 27.6, -2.8], [4.6, 36, 2.8]),
      ...[29, 31.2, 33.4].flatMap((y) => both([cube('rib', 'bone', [1, y, -3.2], [4.3, y + 0.8, -2.6], { light: -0.32 })])),
      cube('mantle', 'veil', [-7.6, 33.6, -3.2], [7.6, 36.6, 3.8], { light: -0.06 }),
      ...both([cube('mantle_side', 'veil', [6.4, 27.4, -2.6], [8.2, 35, 3], { light: -0.16, origin: [7, 35, 0], rotation: [0, 0, 8] })]),
    ],
    head: [
      cube('hood', 'veil', [-3.9, 36.6, -4.6], [3.9, 45.4, 4.4]),
      cube('hood_point', 'veil', [-2.7, 43, 1.4], [2.7, 47.4, 6.8], { light: -0.06, origin: [0, 44, 3], rotation: [-24, 0, 0] }),
      cube('face', 'dark', [-3.1, 36.2, -5.1], [3.1, 43.6, -4.3]),
      cube('brow', 'veil', [-4.3, 43, -5.8], [4.3, 45.2, -3.6], { light: 0.05 }),
      cube('chin', 'bone', [-1.6, 35.2, -5.4], [1.6, 37.2, -4.2], { light: -0.25 }),
    ],
    upper_arm: [cube('upper_arm', 'gloom', [5, 24.4, -1.5], [7.8, 35.6, 1.5])],
    forearm: [
      cube('forearm', 'gloom', [5.5, 14, -1.3], [7.9, 25.4, 1.3], { light: -0.06 }),
      cube('sleeve', 'veil', [5, 19, -1.9], [8.5, 25.2, 2.1], { light: -0.12 }),
      cube('sleeve_rag', 'veil', [5.6, 13.4, 1.3], [7.9, 20, 2], { light: -0.22 }),
    ],
    hand: [cube('palm', 'gloom', [4.9, 10, -1.5], [8.7, 14.6, 1.3], { light: 0.05 })],
    thigh: [cube('thigh', 'gloom', [1.2, 10.4, -1.7], [4.1, 20.6, 1.9])],
    shin: [cube('shin', 'gloom', [1.5, 2, -1.3], [3.8, 11.4, 1.5], { light: -0.08 })],
    foot: [cube('foot', 'gloom', [1.2, 0, -5], [4.2, 2.6, 1.8], { light: 0.04 }), cube('toes', 'bone', [1.4, 0, -6.2], [4, 1, -4.8], { light: -0.2 })],
  };
  const bones = biped(JOINTS);
  dressBones(bones, (name) => cubesOf[name] ?? []);
  bones.push(
    { name: 'glow_band', parent: 'head', origin: [0, 40.4, 0], cubes: [
      cube('band', 'frost', [-4.35, 39.4, -5.6], [4.35, 41.5, 1.6]),
    ] },
    claws('right'), claws('left'),
    { name: 'veil_top', parent: 'chest', origin: [0, 36, 3.6], cubes: [
      cube('veil_top', 'veil', [-5.6, 25.4, 3.4], [5.6, 36.6, 4.4], { light: -0.04 }),
    ] },
    { name: 'veil_middle', parent: 'veil_top', origin: [0, 25.8, 3.9], cubes: [
      cube('veil_middle', 'veil', [-6.2, 15, 3.5], [6.2, 26, 4.3], { light: 0.04 }),
    ] },
    { name: 'veil_hem', parent: 'veil_middle', origin: [0, 15.4, 3.9], cubes: RAGS.map(([x, width, long], i) => cube(
      `veil_rag_${i}`, 'veil', [x, 15.6 - long, 3.6], [x + width, 15.6, 4.2], { light: 0.1 },
    )) },
  );
  return rigOf(bones, { grip: GRIP, ball: -5.6 });
}

/** The veil thrown back by `flight` degrees, with a wave of `amplitude` degrees that runs down it. */
function veil(phase, flight, amplitude) {
  const wave = (lag) => amplitude * Math.sin(phase * TURN - lag);
  return {
    veil_top: { rot: [-flight + wave(0), 0, 0.5 * wave(1)] },
    veil_middle: { rot: [-flight * 0.3 + 1.4 * wave(1.2), 0, 0.6 * wave(2)] },
    veil_hem: { rot: [flight * 0.12 + 1.9 * wave(2.4), 0, 0.8 * wave(3)] },
  };
}

const STANCE = {
  hips: { pos: [0, -2, 0.6], rot: [-3, 0, 0] },
  torso: { rot: [-9, 0, 0] },
  chest: { rot: [-15, 0, 0] },
  head: { rot: [17, 0, 0] },
  feet: { right: { at: [3.2, 0, 2.4] }, left: { at: [-3.2, 0, -2.4] } },
  hands: {
    right: { space: 'chest', at: [9.4, 15.5, -7], pole: [1, -0.1, 0.9] },
    left: { space: 'chest', at: [-9, 17, -9], pole: [-1, -0.1, 0.9] },
  },
  held: {},
  ...veil(0, 4, 0),
};

/** It rears, claws wide, then throws itself on its prey and closes both hands on it, on the very tick of the damage. */
function bite(r, windupTicks, attackTicks) {
  const [impact, end] = [seconds(windupTicks), seconds(attackTicks)];
  const { hands } = inRootSpace(r, STANCE);
  const [reared, over] = [impact * 0.62, impact * 0.8];
  const hand = (side, sign) => track([
    [0, hands[side].at], [reared, [sign * 17, 42, -3], 'out'], [over, [sign * 14, 42, -12], 'in'],
    [impact, [sign * 2.6, 21, -21], 'linear'], [impact + 0.1, [sign * 2.2, 18, -21]], [end, hands[side].at],
  ]);
  const [right, left] = [hand('right', 1), hand('left', -1)];
  const back = track([[0, 0], [reared, 17, 'out'], [impact, -26, 'in'], [impact + 0.1, -28], [end, 0]]);
  const hips = track([[0, STANCE.hips.pos], [reared, [0, -0.4, 2.6], 'out'], [impact, [0, -4.8, -3], 'in'], [impact + 0.1, [0, -5, -3]], [end, STANCE.hips.pos]]);
  const flight = track([[0, 4], [reared, 0], [impact, 58, 'in'], [impact + 0.15, 34], [end, 4]]);
  return bake(r, {
    name: 'bite', ticks: attackTicks, keep: [windupTicks],
    pose: (t) => ({
      ...STANCE, ...veil(0, flight(t), 0),
      hips: { pos: hips(t), rot: [STANCE.hips.rot[0] + 0.2 * back(t), 0, 0] },
      torso: { rot: [STANCE.torso.rot[0] + 0.4 * back(t), 0, 0] },
      chest: { rot: [STANCE.chest.rot[0] + 0.4 * back(t), 0, 0] },
      head: { rot: [STANCE.head.rot[0] - 0.55 * back(t), 0, 0] },
      feet: { right: { at: [3.4, 0, 4], heel: Math.max(0, -0.6 * back(t)) }, left: { at: [-3.4, 0, -3.4] } },
      hands: { right: { at: right(t), pole: [1, 0.2, 0.6] }, left: { at: left(t), pole: [-1, 0.2, 0.6] } },
    }),
  });
}

/** Its knees give way, it folds on them, then lies on its face under its veil. */
function death(r, ticks) {
  const end = seconds(ticks);
  const [knees, ground] = [end * 0.36, end * 0.7];
  const stood = track([[0, 1], [knees, 0], [end, 0]]);
  const tilt = track([[0, 0], [end * 0.12, 7, 'out'], [knees, -6], [ground, -84, 'in'], [end, -86]]);
  const standing = legAngles(r, STANCE);
  const leg = (side, roll) => track([[0, standing[side]], [knees, [24, 0, roll, -102, -30, 0, 0]], [ground, [8, 0, roll, -14, -30, 0, 0]], [end, [6, 0, roll, -10, -34, 0, 0]]]);
  const [rightLeg, leftLeg] = [leg('right', 7), leg('left', -5)];
  const arm = (side, sign, reach) => track([[0, STANCE.hands[side].at], [knees, [sign * 13, 16, -6]], [ground, [sign * 13, reach, -4]], [end, [sign * 13, reach, -4]]]);
  const [right, left] = [arm('right', 1, 50), arm('left', -1, 20)];
  const neck = track([[0, [0, 0, 0]], [end * 0.12, [24, 0, 0], 'out'], [knees, [-16, 0, 0]], [ground, [22, 26, 0]], [end, [18, 30, 0]]]);
  // It floats a moment after the body, then comes down on it.
  const flight = track([[0, 4], [knees, 14], [ground, 46], [end, -2, 'inOut']]);
  return bake(r, {
    name: 'death', ticks, loop: 'hold', falling: true,
    pose: (t) => ({
      ...veil(0, flight(t), 0),
      root: { rot: [tilt(t), 0, 0] },
      hips: { pos: scale(STANCE.hips.pos, stood(t)), rot: scale(STANCE.hips.rot, stood(t)) },
      torso: { rot: scale(STANCE.torso.rot, stood(t)) },
      chest: { rot: scale(STANCE.chest.rot, stood(t)) },
      head: { rot: add(neck(t), scale(STANCE.head.rot, stood(t))) },
      feet: { right: bentLeg(rightLeg(t)), left: bentLeg(leftLeg(t)) },
      hands: { right: { space: 'chest', at: right(t), pole: [1, 0, 1] }, left: { space: 'chest', at: left(t), pole: [-1, 0, 1] } },
      held: {},
    }),
  });
}

export function quencher() {
  const { windupTicks, attackTicks, deathTicks, speed } = unitNumbers('quencher');
  const r = rig();
  const running = {
    ...STANCE,
    hands: {
      right: { space: 'chest', at: [8.5, 25, -16], pole: [1, -0.2, 0.7] },
      left: { space: 'chest', at: [-8.5, 25, -16], pole: [-1, -0.2, 0.7] },
    },
  };
  return {
    bones: r.bones, texture: { size: 128, density: 2 },
    animations: [
      idle(r, STANCE, { ticks: 60, breath: 1.4, extra: (lungs) => veil(lungs * 0.5, 0, 3) }),
      walk(r, running, {
        name: 'run', ticks: 12, speed, contact: 0.32, lift: 6, crouch: 1.6, bob: 1.1, lean: -20, twist: 9, sway: 3, armSwing: [0, 1.5, 3.4], footX: 2.8,
        extra: (p) => veil(p, 52, 9),
      }),
      bite(r, windupTicks, attackTicks),
      hit(r, STANCE, { recoil: 1.1, extra: (s) => veil(0, -22 * s, 0) }),
      death(r, deathTicks),
    ],
  };
}
