#!/usr/bin/env node
// Regenerates the J1 unit models (stream H) in the real Blockbench, through scripts/bbview.mjs (ADR 0021, host only):
//
//   node assets/models/build-models.mjs [footman|archer|pikeman|troll …]     (default: all four)
//
// Every model is described here as data — bones (pivot, parent, cubes) and clips (keyframes per bone) — then built
// with Blockbench's own API and saved by Blockbench, so the .bbmodel is exactly what Blockbench (and WSEE) read.
// UUIDs are replaced by stable ones derived from the model name, so regenerating an unchanged model is a no-op diff.
//
// Conventions (Blockbench units: 16 px = 1 block, Y up, feet at y = 0):
// - the model faces north (-Z); its right side is +X;
// - rotation x > 0 swings a hanging limb forward and tilts an upright bone backward (x < 0 leans forward);
//   y > 0 turns to the model's left; z > 0 rolls towards the model's left (raises the right arm sideways);
// - width follows the unit radius (data/units/*.yaml): 2 × radius × 16 px across the shoulders;
// - an attack clip lasts (windupTicks + recoverTicks) / 20 s, since RECOVER keeps playing it (engine.md §5.6),
//   and strikes (or releases) at exactly windupTicks / 20 s: damage lands there (CLAUDE.md rule 6);
// - death lasts deathTicks / 20 s and holds its last pose; hit is a 0.3 s flinch played on Damaged.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const BBVIEW = join(HERE, '..', '..', 'scripts', 'bbview.mjs');

// One 16×16 texture of 4×4 px flat colour cells; each cube samples the centre of one cell on all its faces.
const PALETTE = [
  '#e0ac7e', // 0 skin
  '#a7b0ba', // 1 steel
  '#5f666e', // 2 dark steel
  '#7a4f2a', // 3 leather
  '#4a2f18', // 4 dark leather
  '#a0743c', // 5 wood
  '#c8b28a', // 6 cloth
  '#4f7a3a', // 7 green
  '#33502a', // 8 dark green
  '#7d9a5e', // 9 troll skin
  '#55703f', // 10 troll dark skin
  '#c49a2c', // 11 mustard
  '#1e1e1e', // 12 black
  '#e8e2d0', // 13 bone
  '#8c8f93', // 14 stone grey
  '#d4b040', // 15 gold
];
const C = {
  skin: 0, steel: 1, darkSteel: 2, leather: 3, darkLeather: 4, wood: 5, cloth: 6, green: 7, darkGreen: 8,
  trollSkin: 9, trollDark: 10, mustard: 11, black: 12, bone: 13, stone: 14, gold: 15,
};

const cube = (name, from, to, color, extra = {}) => ({ name, from, to, color, ...extra });
const key = (time, x = 0, y = 0, z = 0) => [time, x, y, z];

/**
 * The bones every biped shares: root (pivot at the feet, falls on death) → body (pivot at the hips) → head, arms;
 * root → legs. Returns the bones and the useful points (hand positions) for the unit-specific parts.
 */
function biped(p) {
  const hip = p.legH;
  const shoulder = hip + p.torsoH;
  const legX = p.gap / 2 + p.legW / 2;
  const armX = p.torsoW / 2 + p.armW / 2;
  const handY = shoulder - p.armH;
  const half = (v) => v / 2;
  const leg = (side) => ({
    name: `leg_${side > 0 ? 'right' : 'left'}`,
    parent: 'root',
    origin: [side * legX, hip, 0],
    cubes: [
      cube('leg', [side * legX - half(p.legW), 0, -half(p.legD)], [side * legX + half(p.legW), hip, half(p.legD)], p.legColor),
      ...(p.bootColor === undefined ? [] : [
        cube('boot', [side * legX - half(p.legW) - 0.2, 0, -half(p.legD) - 0.7], [side * legX + half(p.legW) + 0.2, 2, half(p.legD) + 0.2], p.bootColor),
      ]),
    ],
  });
  const arm = (side) => ({
    name: `arm_${side > 0 ? 'right' : 'left'}`,
    parent: 'body',
    origin: [side * armX, shoulder - half(p.armW), 0],
    cubes: [
      cube('arm', [side * armX - half(p.armW), handY, -half(p.armD)], [side * armX + half(p.armW), shoulder, half(p.armD)], p.armColor),
      cube('hand', [side * armX - half(p.armW) + 0.1, handY - 0.1, -half(p.armD) + 0.1], [side * armX + half(p.armW) - 0.1, handY + 2, half(p.armD) - 0.1], p.handColor ?? C.skin),
      ...(p.armExtra?.(side, armX) ?? []),
    ],
  });
  const headTop = shoulder + p.headH;
  const headZ = p.headZ ?? 0;
  const eyeY = shoulder + p.headH * 0.55;
  const front = headZ - half(p.headD);
  const bones = [
    { name: 'root', origin: [0, 0, 0], cubes: [] },
    {
      name: 'body',
      parent: 'root',
      origin: [0, hip, 0],
      cubes: [
        cube('torso', [-half(p.torsoW), hip, -half(p.torsoD)], [half(p.torsoW), shoulder, half(p.torsoD)], p.torsoColor),
        ...(p.bodyExtra ?? []),
      ],
    },
    {
      name: 'head',
      parent: 'body',
      origin: [0, shoulder, headZ],
      cubes: [
        cube('head', [-half(p.headW), shoulder, front], [half(p.headW), headTop, headZ + half(p.headD)], p.headColor ?? C.skin),
        cube('eye_right', [p.headW * 0.12, eyeY, front - 0.1], [p.headW * 0.12 + p.eye, eyeY + p.eye, front], C.black),
        cube('eye_left', [-p.headW * 0.12 - p.eye, eyeY, front - 0.1], [-p.headW * 0.12, eyeY + p.eye, front], C.black),
        ...(p.headExtra ?? []),
      ],
    },
    arm(1),
    arm(-1),
    leg(1),
    leg(-1),
  ];
  return { bones, hand: { y: handY + 1, rightX: armX, leftX: -armX }, shoulder, hip, headTop };
}

/** Walk cycle of a biped: legs swing ±legSwing, arms swing opposite around their carry pose, the body bobs. */
function walk(length, { legSwing, armSwing, armRight = [0, 0, 0], armLeft = [0, 0, 0], bob, lean = 0, sway = 0 }) {
  const t = (f) => Math.round(length * f * 100) / 100;
  const swing = (base, amp, sign) => [
    key(0, base[0] + sign * amp, base[1], base[2]),
    key(t(0.25), base[0], base[1], base[2]),
    key(t(0.5), base[0] - sign * amp, base[1], base[2]),
    key(t(0.75), base[0], base[1], base[2]),
    key(length, base[0] + sign * amp, base[1], base[2]),
  ];
  return {
    name: 'walk',
    length,
    loop: 'loop',
    interpolation: 'catmullrom',
    bones: {
      leg_right: { rotation: swing([0, 0, 0], legSwing, 1) },
      leg_left: { rotation: swing([0, 0, 0], legSwing, -1) },
      arm_right: { rotation: swing(armRight, armSwing, -1) },
      arm_left: { rotation: swing(armLeft, armSwing, 1) },
      body: {
        rotation: [key(0, lean, 0, sway), key(t(0.25), lean), key(t(0.5), lean, 0, -sway), key(t(0.75), lean), key(length, lean, 0, sway)],
        position: [key(0), key(t(0.25), 0, bob), key(t(0.5)), key(t(0.75), 0, bob), key(length)],
      },
    },
  };
}

/** Slow breathing loop around a carry pose. */
function idle(length, { armRight = [0, 0, 0], armLeft = [0, 0, 0], breath, extra = {} }) {
  const mid = length / 2;
  const breathe = (base, d) => [key(0, ...base), key(mid, base[0] + d, base[1], base[2]), key(length, ...base)];
  return {
    name: 'idle',
    length,
    loop: 'loop',
    interpolation: 'catmullrom',
    bones: {
      body: { position: [key(0), key(mid, 0, breath), key(length)] },
      head: { rotation: [key(0), key(mid, 3, 4), key(length)] },
      arm_right: { rotation: breathe(armRight, -3) },
      arm_left: { rotation: breathe(armLeft, -3) },
      ...extra,
    },
  };
}

/** Flinch on Damaged: knocked back a little, then back to rest. */
function hit({ armRight = [0, 0, 0], armLeft = [0, 0, 0], recoil = 1 }) {
  return {
    name: 'hit',
    length: 0.3,
    loop: 'once',
    bones: {
      root: { position: [key(0), key(0.08, 0, 0, 1.5 * recoil), key(0.3)] },
      body: { rotation: [key(0), key(0.08, 14), key(0.3)] },
      head: { rotation: [key(0), key(0.08, 18, -8), key(0.3)] },
      arm_right: { rotation: [key(0, ...armRight), key(0.08, armRight[0] - 20, armRight[1], armRight[2] + 18), key(0.3, ...armRight)] },
      arm_left: { rotation: [key(0, ...armLeft), key(0.08, armLeft[0] - 20, armLeft[1], armLeft[2] - 18), key(0.3, ...armLeft)] },
    },
  };
}

/**
 * Falls on its back (or face down when `forward`), arms flung, and lies still until the unit is removed; `lift`
 * raises the lying body onto the ground. `weapon` (a bone of the right hand) turns to lie flat along the arm instead
 * of pointing at the sky.
 */
function death(length, { forward = false, lift, armRight = [0, 0, 0], armLeft = [0, 0, 0], weapon }) {
  const s = forward ? -1 : 1;
  const ground = Math.round(length * 0.45 * 100) / 100;
  return {
    name: 'death',
    length,
    loop: 'hold',
    bones: {
      root: {
        rotation: [key(0), key(0.15, s * 12), key(ground, s * 90), key(ground + 0.1, s * 82), key(ground + 0.2, s * 90), key(length, s * 90)],
        position: [key(0), key(0.15, 0, 0, s * 1), key(ground, 0, lift, s * 2), key(length, 0, lift, s * 2)],
      },
      // Chin up whichever way it falls: on its back the head rolls back, face down it keeps the face off the ground.
      head: { rotation: [key(0), key(ground, forward ? 35 : 25, forward ? 40 : 0, 10), key(length, forward ? 35 : 25, forward ? 40 : 0, 10)] },
      arm_right: { rotation: [key(0, ...armRight), key(0.15, armRight[0] - 30, 0, 20), key(ground, -s * 10, 0, 70), key(length, -s * 10, 0, 70)] },
      arm_left: { rotation: [key(0, ...armLeft), key(0.15, armLeft[0] - 30, 0, -20), key(ground, -s * 10, 0, -60), key(length, -s * 10, 0, -60)] },
      leg_right: { rotation: [key(0), key(ground, 10, 0, 8), key(length, 10, 0, 8)] },
      leg_left: { rotation: [key(0), key(ground, -6, 0, -8), key(length, -6, 0, -8)] },
      ...(weapon && { [weapon.bone]: { rotation: [key(0), key(ground, weapon.flat), key(length, weapon.flat)] } }),
    },
  };
}

// ---------------------------------------------------------------------------------------------------------------
// footman — radius 0.4 (13 px across), 28 px tall; sword (right), kite shield (left). slash: windup 8, recover 6.
function footman() {
  const SWORD_ARM = [15, 0, 0];
  const SHIELD_ARM = [25, 0, -8];
  const b = biped({
    legH: 11, legW: 3, legD: 3, gap: 0.5, legColor: C.darkLeather, bootColor: C.leather,
    torsoW: 7, torsoH: 10, torsoD: 4, torsoColor: C.steel,
    armW: 3, armH: 10, armD: 3, armColor: C.darkSteel,
    headW: 6, headH: 6, headD: 6, eye: 1,
    bodyExtra: [
      cube('belt', [-3.7, 11, -2.3], [3.7, 12.5, 2.3], C.leather),
      cube('tabard', [-2.5, 12.5, -2.4], [2.5, 20.5, -2], C.cloth),
    ],
    headExtra: [
      cube('helmet', [-3.5, 25, -3.5], [3.5, 28, 3.5], C.steel),
      cube('helmet_back', [-3.5, 22, 0.5], [3.5, 25, 3.5], C.steel),
      cube('nasal', [-0.5, 22.5, -3.7], [0.5, 25, -3.2], C.steel),
    ],
  });
  const { rightX, leftX, y } = b.hand;
  b.bones.push(
    {
      name: 'sword', parent: 'arm_right', origin: [rightX, y, 0],
      cubes: [
        cube('grip', [rightX - 0.5, y - 0.5, -1.5], [rightX + 0.5, y + 0.5, 2], C.leather),
        cube('pommel', [rightX - 0.7, y - 0.7, 2], [rightX + 0.7, y + 0.7, 2.8], C.gold),
        cube('guard', [rightX - 2, y - 0.6, -2.6], [rightX + 2, y + 0.6, -1.6], C.gold),
        cube('blade', [rightX - 0.3, y - 0.8, -11.5], [rightX + 0.3, y + 0.8, -2.6], C.steel),
      ],
    },
    {
      name: 'shield', parent: 'arm_left', origin: [leftX, y, 0],
      cubes: [
        cube('board', [leftX - 3, y - 2, -3], [leftX + 2.5, y + 7, -2], C.wood),
        cube('point', [leftX - 2, y - 4, -3], [leftX + 1.5, y - 2, -2], C.wood),
        cube('boss', [leftX - 1.2, y + 1.5, -3.5], [leftX + 0.7, y + 3.5, -3], C.steel),
        cube('rim', [leftX - 3.2, y + 6.5, -3.2], [leftX + 2.7, y + 7.3, -1.8], C.steel),
      ],
    },
  );
  const slash = {
    name: 'slash',
    length: 0.7, // (8 + 6) / 20
    loop: 'once',
    bones: {
      // Wind up overhead (blade behind the head), strike forward at 0.4 s = windupTicks / 20, follow through.
      arm_right: { rotation: [key(0, ...SWORD_ARM), key(0.3, 165, 0, 25), key(0.4, 75, 0, -15), key(0.5, 40, 0, -20), key(0.7, ...SWORD_ARM)] },
      sword: { rotation: [key(0), key(0.3, 15), key(0.4, -75), key(0.5, -55), key(0.7)] },
      body: { rotation: [key(0), key(0.3, 6, -25), key(0.4, -10, 20), key(0.5, -8, 22), key(0.7)] },
      arm_left: { rotation: [key(0, ...SHIELD_ARM), key(0.3, 35, 0, -8), key(0.4, 20, 0, -12), key(0.7, ...SHIELD_ARM)] },
      leg_left: { rotation: [key(0), key(0.4, 20), key(0.5, 20), key(0.7)] },
      leg_right: { rotation: [key(0), key(0.4, -12), key(0.5, -12), key(0.7)] },
    },
  };
  return {
    name: 'footman',
    bones: b.bones,
    animations: [
      idle(2, { armRight: SWORD_ARM, armLeft: SHIELD_ARM, breath: 0.3 }),
      walk(0.8, { legSwing: 30, armSwing: 15, armRight: SWORD_ARM, armLeft: SHIELD_ARM, bob: 0.6, lean: -4 }),
      hit({ armRight: SWORD_ARM, armLeft: SHIELD_ARM }),
      death(1.5, { lift: 2, armRight: SWORD_ARM, armLeft: SHIELD_ARM, weapon: { bone: 'sword', flat: -90 } }),
      slash,
    ],
  };
}

// ---------------------------------------------------------------------------------------------------------------
// archer — radius 0.35 (11 px across), lighter build, hood; bow (left), quiver on the back. shoot: windup 12, recover 8.
function archer() {
  const BOW_ARM = [10, 0, 0];
  const b = biped({
    legH: 11, legW: 2.5, legD: 2.5, gap: 0.5, legColor: C.leather, bootColor: C.darkLeather,
    torsoW: 6, torsoH: 10, torsoD: 3.5, torsoColor: C.green,
    armW: 2.5, armH: 10, armD: 2.5, armColor: C.darkGreen,
    headW: 5.5, headH: 5.5, headD: 5.5, eye: 0.8,
    bodyExtra: [
      cube('belt', [-3.2, 11, -2.05], [3.2, 12, 2.05], C.darkLeather),
      cube('quiver', [-0.5, 14, 1.75], [1.5, 23, 3.25], C.leather, { origin: [0.5, 18, 2.5], rotation: [0, 0, -25] }),
      cube('fletching', [-0.3, 23, 2], [1.3, 25, 3], C.bone, { origin: [0.5, 18, 2.5], rotation: [0, 0, -25] }),
    ],
    headExtra: [
      cube('hood', [-3.1, 23.5, -2.6], [3.1, 27, 3.1], C.darkGreen),
      cube('hood_back', [-3.1, 21, 0], [3.1, 23.5, 3.1], C.darkGreen),
      cube('hood_tip', [-1.5, 25, 3.1], [1.5, 26.5, 4.5], C.darkGreen),
    ],
  });
  const { leftX, y } = b.hand;
  // Carried horizontally along Z: raising the arm forward by 90° stands it up, string towards the archer.
  const x0 = leftX - 1.9;
  const x1 = leftX - 1.1;
  b.bones.push({
    name: 'bow', parent: 'arm_left', origin: [leftX, y, 0],
    cubes: [
      cube('grip', [x0, y - 0.7, -1], [x1, y + 0.3, 1], C.darkLeather),
      cube('limb_front', [x0, y - 0.7, -5.5], [x1, y + 0.1, -1], C.wood),
      cube('tip_front', [x0, y - 0.4, -7.5], [x1, y + 1.4, -5.5], C.wood),
      cube('limb_back', [x0, y - 0.7, 1], [x1, y + 0.1, 5.5], C.wood),
      cube('tip_back', [x0, y - 0.4, 5.5], [x1, y + 1.4, 7.5], C.wood),
      cube('string', [x0 + 0.3, y + 1.2, -7.2], [x1 - 0.3, y + 1.4, 7.2], C.bone),
    ],
  });
  const shoot = {
    name: 'shoot',
    length: 1.0, // (12 + 8) / 20
    loop: 'once',
    bones: {
      // Raise the bow, draw to the cheek, release at 0.6 s = windupTicks / 20, lower the bow.
      arm_left: { rotation: [key(0, ...BOW_ARM), key(0.25, 90, -8), key(0.75, 90, -8), key(1.0, ...BOW_ARM)] },
      arm_right: {
        rotation: [key(0), key(0.25, 90, 25), key(0.55, 95, 40, 10), key(0.6, 95, 40, 10), key(0.65, 110, -10, 35), key(1.0)],
        position: [key(0), key(0.25), key(0.55, 0, 0, 2.5), key(0.6, 0, 0, 2.5), key(0.65, 0, 0, 3.5), key(1.0)],
      },
      body: { rotation: [key(0), key(0.25, 0, -12), key(0.6, 0, -15), key(0.65, 4, -15), key(1.0)] },
      head: { rotation: [key(0), key(0.25, 0, 10), key(0.75, 0, 12), key(1.0)] },
    },
  };
  return {
    name: 'archer',
    bones: b.bones,
    animations: [
      idle(2, { armLeft: BOW_ARM, breath: 0.25 }),
      walk(0.7, { legSwing: 32, armSwing: 22, armLeft: BOW_ARM, bob: 0.6, lean: -3 }),
      hit({ armLeft: BOW_ARM }),
      death(1.5, { lift: 1.75, armLeft: BOW_ARM }),
      shoot,
    ],
  };
}

// ---------------------------------------------------------------------------------------------------------------
// pikeman — radius 0.4 (13 px across), kettle hat, gambeson; pike (2.5 blocks) levelled forward. thrust: windup 8.
function pikeman() {
  const PIKE_ARM = [35, 0, 0];
  const GUIDE_ARM = [55, -25, 0];
  const b = biped({
    legH: 11, legW: 3, legD: 3, gap: 0.5, legColor: C.darkLeather, bootColor: C.leather,
    torsoW: 7, torsoH: 10, torsoD: 4.5, torsoColor: C.mustard,
    armW: 3, armH: 10, armD: 3, armColor: C.cloth,
    headW: 6, headH: 6, headD: 6, eye: 1,
    bodyExtra: [
      cube('belt', [-3.7, 11, -2.5], [3.7, 12.5, 2.5], C.leather),
      cube('breastplate', [-3, 14, -2.6], [3, 20.5, -2.2], C.steel),
    ],
    headExtra: [
      cube('hat', [-3.3, 25.5, -3.3], [3.3, 28.5, 3.3], C.steel),
      cube('brim', [-4.8, 25, -4.8], [4.8, 25.8, 4.8], C.steel),
    ],
  });
  const { rightX, y } = b.hand;
  const px = rightX - 1.3; // inside the fist, towards the body axis
  b.bones.push({
    name: 'pike', parent: 'arm_right', origin: [rightX, y, 0],
    cubes: [
      cube('shaft', [px - 0.5, y - 0.5, -26], [px + 0.5, y + 0.5, 12], C.wood),
      cube('head', [px - 0.4, y - 1, -31], [px + 0.4, y + 1, -26], C.steel),
      cube('collar', [px - 0.7, y - 0.7, -26.5], [px + 0.7, y + 0.7, -25], C.darkSteel),
    ],
  });
  const thrust = {
    name: 'thrust',
    length: 0.7, // (8 + 6) / 20
    loop: 'once',
    bones: {
      // Draw back, lunge and drive the pike level at 0.4 s = windupTicks / 20, hold, recover.
      arm_right: {
        rotation: [key(0, ...PIKE_ARM), key(0.25, 25), key(0.4, 80), key(0.5, 80), key(0.7, ...PIKE_ARM)],
        position: [key(0), key(0.25, 0, 0, 3), key(0.4, 0, 0, -3), key(0.5, 0, 0, -3), key(0.7)],
      },
      pike: { rotation: [key(0), key(0.25, -15), key(0.4, -68), key(0.5, -68), key(0.7)] },
      arm_left: { rotation: [key(0, ...GUIDE_ARM), key(0.25, 45, -25), key(0.4, 80, -30), key(0.5, 80, -30), key(0.7, ...GUIDE_ARM)] },
      body: { rotation: [key(0), key(0.25, 6), key(0.4, -15), key(0.5, -15), key(0.7)] },
      root: { position: [key(0), key(0.25, 0, 0, 0.5), key(0.4, 0, 0, -2), key(0.5, 0, 0, -2), key(0.7)] },
      leg_left: { rotation: [key(0), key(0.4, 28), key(0.5, 28), key(0.7)] },
      leg_right: { rotation: [key(0), key(0.4, -18), key(0.5, -18), key(0.7)] },
    },
  };
  return {
    name: 'pikeman',
    bones: b.bones,
    animations: [
      idle(2, { armRight: PIKE_ARM, armLeft: GUIDE_ARM, breath: 0.3 }),
      walk(0.8, { legSwing: 28, armSwing: 6, armRight: PIKE_ARM, armLeft: GUIDE_ARM, bob: 0.6, lean: -3 }),
      hit({ armRight: PIKE_ARM, armLeft: GUIDE_ARM }),
      death(1.5, { lift: 2.25, armRight: PIKE_ARM, armLeft: GUIDE_ARM, weapon: { bone: 'pike', flat: -90 } }),
      thrust,
    ],
  };
}

// ---------------------------------------------------------------------------------------------------------------
// troll — radius 1.2 (38 px across), hunched, long arms, ~2.6 blocks tall; club (right). smash: windup 14, recover 10.
function troll() {
  const CLUB_ARM = [10, 0, 0];
  const FREE_ARM = [10, 0, 0];
  const b = biped({
    legH: 14, legW: 9, legD: 9, gap: 3, legColor: C.trollDark,
    torsoW: 24, torsoH: 20, torsoD: 14, torsoColor: C.trollSkin,
    armW: 7, armH: 20, armD: 8, armColor: C.trollSkin, handColor: C.trollDark,
    headW: 10, headH: 9, headD: 10, headZ: -6, eye: 1.5, headColor: C.trollSkin,
    armExtra: (side, armX) => [cube('fist', [side * armX - 4, 12, -4.5], [side * armX + 4, 18, 4.5], C.trollDark)],
    bodyExtra: [
      cube('belly', [-10, 16, -9], [10, 28, -7], C.trollSkin),
      cube('loincloth', [-12.3, 12, -7.3], [12.3, 18, 7.3], C.leather),
      cube('hump', [-9, 30, -2], [9, 38, 8], C.trollDark),
    ],
    headExtra: [
      cube('brow', [-5.2, 40.6, -11.8], [5.2, 41.8, -10.6], C.trollDark),
      cube('jaw', [-4.5, 33.5, -12], [4.5, 35.5, -10.8], C.trollDark),
      cube('tusk_right', [2.5, 35.5, -12], [3.5, 38, -11], C.bone),
      cube('tusk_left', [-3.5, 35.5, -12], [-2.5, 38, -11], C.bone),
      cube('nose', [-1, 36.5, -12.5], [1, 39, -11], C.trollDark),
    ],
  });
  const { rightX, y } = b.hand;
  // Hangs down-forward from the fist (bone tilted 45°): swinging the arm overhead then forward brings it down.
  b.bones.push({
    name: 'club', parent: 'arm_right', origin: [rightX, y + 1, 0], rotation: [45, 0, 0],
    cubes: [
      cube('handle', [rightX - 1.25, y - 9, -1.25], [rightX + 1.25, y + 3, 1.25], C.wood),
      cube('head', [rightX - 3, y - 18, -3], [rightX + 3, y - 8, 3], C.wood),
      cube('stone', [rightX - 3.5, y - 16, -3.5], [rightX + 3.5, y - 12, 3.5], C.stone),
    ],
  });
  const smash = {
    name: 'smash',
    length: 1.2, // (14 + 10) / 20
    loop: 'once',
    bones: {
      // Both arms high over the head, slam down at 0.7 s = windupTicks / 20, stay bent over, straighten up.
      arm_right: { rotation: [key(0, ...CLUB_ARM), key(0.45, 170, 0, 12), key(0.6, 130, 0, 6), key(0.7, 45, 0, -6), key(0.85, 35, 0, -6), key(1.2, ...CLUB_ARM)] },
      arm_left: { rotation: [key(0, ...FREE_ARM), key(0.45, 160, 0, -12), key(0.6, 120, 0, -6), key(0.7, 45, 0, 6), key(0.85, 35, 0, 6), key(1.2, ...FREE_ARM)] },
      body: { rotation: [key(0), key(0.45, 15), key(0.6, 8), key(0.7, -28), key(0.85, -30), key(1.2)] },
      head: { rotation: [key(0), key(0.45, -10), key(0.7, 15), key(0.85, 15), key(1.2)] },
      root: { position: [key(0), key(0.45, 0, 1), key(0.7, 0, -1.5, -1), key(0.85, 0, -1.5, -1), key(1.2)] },
    },
  };
  return {
    name: 'troll',
    bones: b.bones,
    animations: [
      idle(3, { armRight: CLUB_ARM, armLeft: FREE_ARM, breath: 0.8 }),
      walk(1.2, { legSwing: 20, armSwing: 15, armRight: CLUB_ARM, armLeft: FREE_ARM, bob: 1.2, lean: -8, sway: 5 }),
      hit({ armRight: CLUB_ARM, armLeft: FREE_ARM, recoil: 0.5 }),
      // deathTicks 40; the club (tilted 45° at rest) ends along the arm.
      death(2.0, { forward: true, lift: 9, armRight: CLUB_ARM, armLeft: FREE_ARM, weapon: { bone: 'club', flat: -45 } }),
      smash,
    ],
  };
}

// ---------------------------------------------------------------------------------------------------------------
/** Runs inside Blockbench (serialised with toString): builds the project from the spec. */
async function buildInBlockbench(spec, palette) {
  for (const project of ModelProject.all.slice()) await project.close(true);
  newProject(Formats.free);
  Project.name = spec.name;
  Project.box_uv = false;
  Project.texture_width = 16;
  Project.texture_height = 16;
  const canvas = document.createElement('canvas');
  canvas.width = 16;
  canvas.height = 16;
  const g = canvas.getContext('2d');
  palette.forEach((hex, i) => {
    g.fillStyle = hex;
    g.fillRect((i % 4) * 4, Math.floor(i / 4) * 4, 4, 4);
  });
  const texture = new Texture({ name: `${spec.name}.png` }).fromDataURL(canvas.toDataURL()).add(false);
  const groups = {};
  for (const bone of spec.bones) {
    const group = new Group({ name: bone.name, origin: bone.origin, rotation: bone.rotation ?? [0, 0, 0] });
    if (bone.parent) group.addTo(groups[bone.parent]);
    group.init();
    groups[bone.name] = group;
    for (const c of bone.cubes) {
      const u = (c.color % 4) * 4 + 1;
      const v = Math.floor(c.color / 4) * 4 + 1;
      const faces = {};
      for (const side of ['north', 'south', 'east', 'west', 'up', 'down']) faces[side] = { uv: [u, v, u + 2, v + 2], texture: texture.uuid };
      // `color` is only the outliner marker; fixed per bone, otherwise Blockbench picks one at random.
      const marker = spec.bones.indexOf(bone) % 8;
      new Cube({ name: c.name, from: c.from, to: c.to, origin: c.origin ?? bone.origin, rotation: c.rotation ?? [0, 0, 0], color: marker, faces })
        .addTo(group)
        .init();
    }
  }
  for (const clip of spec.animations) {
    const animation = new Animation({ name: clip.name, length: clip.length, loop: clip.loop, snapping: 20 }).add(false);
    for (const [boneName, channels] of Object.entries(clip.bones)) {
      const animator = animation.getBoneAnimator(groups[boneName]);
      for (const [channel, keys] of Object.entries(channels)) {
        for (const [time, x, y, z] of keys) {
          animator.addKeyframe({ channel, time, interpolation: clip.interpolation ?? 'linear', data_points: [{ x, y, z }] });
        }
      }
    }
  }
  Canvas.updateAll();
  return { bones: Group.all.length, cubes: Cube.all.length, clips: Animation.all.map((a) => `${a.name}:${a.length}`) };
}

/** Replaces Blockbench's random UUIDs, in order of first appearance, by ones derived from the model name. */
function stableUuids(json, name) {
  const map = new Map();
  return json.replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g, (uuid) => {
    if (!map.has(uuid)) {
      const h = createHash('sha256').update(`${name}#${map.size}`).digest('hex');
      map.set(uuid, `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20, 32)}`);
    }
    return map.get(uuid);
  });
}

const MODELS = { footman, archer, pikeman, troll };
const wanted = process.argv.slice(2);
for (const name of wanted.length > 0 ? wanted : Object.keys(MODELS)) {
  const make = MODELS[name];
  if (!make) throw new Error(`unknown model ${name}; known: ${Object.keys(MODELS)}`);
  const spec = make();
  const code = `(${buildInBlockbench.toString()})(${JSON.stringify(spec)}, ${JSON.stringify(PALETTE)})`;
  const summary = execFileSync('node', [BBVIEW, 'eval', code], { encoding: 'utf8' });
  const out = join(HERE, `${name}.bbmodel`);
  execFileSync('node', [BBVIEW, 'save', out]);
  const model = JSON.parse(stableUuids(readFileSync(out, 'utf8'), name));
  writeFileSync(out, `${JSON.stringify(model, null, '\t')}\n`);
  console.log(`${name}: ${summary.replace(/\s+/g, ' ').trim()}`);
}
