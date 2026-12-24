// Dread rider: a faceless hooded horseman in a torn shroud, on a black barded horse, with a long pale blade. Its wave
// of terror is a ring of dark spikes, buried under its feet until the clip lets it burst out to the ability's range.
import { add, track } from './math.mjs';
import { bake } from './clips.mjs';
import { shifted, wave } from './gaits.mjs';
import { blendHooves, gaitHooves, horseBones, mountRider, standing } from './horse.mjs';
import { biped, cube, dressBones, mirrored, rigOf } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const JOINTS = {
  hips: [0, 30, 0], torso: [0, 32, 0], chest: [0, 35.5, 0], head: [0, 43, 0],
  shoulder: [5.8, 41, 0], elbow: [5.8, 35.6, 0], wrist: [5.8, 30.8, 0], hip: [2.6, 30.4, 0], knee: [2.6, 23, 0], ankle: [2.6, 16.4, 0],
};
const GRIP = [5.8, 29.6, 0];
const SOLE = 14.4;
/** Radius of the ring at scale 1, and how deep it is buried at rest, in px. */
const WAVE = { radius: 10, depth: 36, segments: 16 };

const both = (cubes) => [...cubes, ...mirrored(cubes)];

function sword() {
  const [gx, gy] = GRIP;
  const blade = (name, material, half, height, z0, z1, extra) => cube(name, material, [gx - half, gy - height, z0], [gx + half, gy + height, z1], extra);
  return {
    name: 'sword', parent: 'hand_right', origin: GRIP, held: true,
    cubes: [
      blade('hilt', 'darkLeather', 0.5, 0.6, -2, 3.6),
      blade('hilt_pommel', 'paleSteel', 0.95, 0.95, 3.4, 5),
      blade('hilt_guard', 'blackIron', 0.75, 3.6, -3, -1.8),
      blade('hilt_guard_tip', 'paleSteel', 0.6, 4.3, -3.9, -2.7),
      blade('edge', 'paleSteel', 0.28, 1.35, -21, -2.8, { light: 0.15 }),
      blade('spine', 'blackIron', 0.48, 0.5, -18, -2.8),
      blade('edge_taper', 'paleSteel', 0.24, 0.9, -24, -21, { light: 0.18 }),
      blade('edge_point', 'paleSteel', 0.2, 0.4, -26, -24, { light: 0.22 }),
    ],
  };
}

/** Three panels of shroud from the shoulders to behind the rump; the last one is torn into strips. */
function cloak() {
  const strips = [[-8, -5.2, 12.5], [-5.2, -2.4, 15.4], [-2.4, 0.6, 13.2], [0.6, 3.2, 16.4], [3.2, 5.8, 12], [5.8, 8, 14.6]];
  return [
    { name: 'cloak', parent: 'chest', origin: [0, 41.6, 3], cubes: [
      cube('cloak', 'shroud', [-6, 31, 2.6], [6, 42.2, 3.8]),
      cube('cloak_yoke', 'shroud', [-6.6, 39.4, -2.6], [6.6, 42.4, 4], { light: 0.05 }),
    ] },
    { name: 'cloak_mid', parent: 'cloak', origin: [0, 31.6, 3.2], cubes: [cube('cloak_mid', 'shroud', [-7, 21.6, 2.5], [7, 32, 3.7], { light: 0.03 })] },
    { name: 'cloak_low', parent: 'cloak_mid', origin: [0, 22.2, 3.1], cubes: [
      ...strips.map(([x0, x1, y], i) => cube(`cloak_strip_${i}`, 'shroud', [x0, y - 3, 2.4], [x1, 22.6, 3.5], { light: 0.04 * (i % 2) })),
    ] },
  ];
}

/** A ring of spikes, one in two taller. It has no parent, so that it stays level and buried when the body falls or flies. */
function waveRing(name, tall) {
  const { radius, depth, segments } = WAVE;
  const cubes = [];
  for (let i = 0; i < segments; i += 1) {
    const turn = { origin: [0, -depth, 0], rotation: [0, (360 / segments) * i, 0] };
    const spike = i % 2 === 0 ? tall : tall * 0.62;
    const shard = (name, x, width, height, extra) => cubes.push(cube(name, 'dread', [x, -depth, -radius - 0.1], [x + width, -depth + height, -radius + 0.1], { ...turn, ...extra }));
    cubes.push(cube('wave_base', 'dread', [-2.05, -depth, -radius - 0.18], [2.05, -depth + 0.14, -radius + 0.2], turn));
    shard('wave_spike', -0.5, 0.55, spike);
    shard('wave_shoulder', -0.75, 1.05, spike * 0.55);
    shard('wave_barb', 1, 0.4, spike * 0.7, { light: 0.1 });
    shard('wave_stub', -1.7, 0.5, spike * 0.4, { light: 0.05 });
  }
  return { name, origin: [0, -depth, 0], buried: true, cubes };
}

function rig() {
  const cubesOf = {
    hips: [
      cube('robe_seat', 'shroud', [-4, 29, -2.6], [4, 32.6, 3]),
      cube('robe_apron', 'shroud', [-3.2, 25.6, -4.6], [3.2, 31.4, -3.4]),
    ],
    torso: [
      cube('robe_waist', 'shroud', [-3.6, 31.6, -2.4], [3.6, 36, 2.4]),
      cube('rider_belt', 'darkLeather', [-3.9, 31.6, -2.7], [3.9, 33, 2.7]),
      cube('rider_buckle', 'paleSteel', [-0.9, 31.4, -3.1], [0.9, 33.2, -2.6]),
    ],
    chest: [
      cube('robe_chest', 'shroud', [-4.4, 35.4, -2.7], [4.4, 42.2, 2.7]),
      cube('breastplate', 'blackIron', [-3.7, 36, -3.4], [3.7, 41.2, -2.5]),
      cube('breastplate_ridge', 'blackIron', [-0.5, 35.4, -3.9], [0.5, 41, -3.2], { light: 0.15 }),
      cube('collar', 'shroud', [-3, 41.6, -2.8], [3, 43.6, 3]),
    ],
    head: [
      cube('void', 'dark', [-2.5, 43, -2.3], [2.5, 49.4, 2.2]),
      ...both([
        cube('gaze', 'glint', [0.7, 46.2, -2.55], [1.7, 46.9, -2.2]),
        cube('hood_side', 'shroud', [2.3, 42.6, -3.8], [3.4, 50, 2.6]),
        cube('hood_lappet', 'shroud', [1.6, 42.2, -3.5], [2.8, 44.6, -2.2], { light: 0.06 }),
      ]),
      cube('hood_back', 'shroud', [-3.2, 42.4, 2], [3.2, 49.8, 3.8]),
      cube('hood_top', 'shroud', [-3.2, 49.2, -4.2], [3.2, 50.8, 3.2], { light: 0.05 }),
      cube('hood_peak', 'shroud', [-1.6, 49.6, -5], [1.6, 51.4, 1]),
      cube('hood_fall', 'shroud', [-2, 47, 3.4], [2, 50.4, 5.4]),
      cube('mask', 'blackIron', [-1.5, 43, -2.9], [1.5, 45.4, -2.2]),
      cube('mask_ridge', 'paleSteel', [-0.3, 43.2, -3.2], [0.3, 48.6, -2.5], { light: -0.1 }),
    ],
    upper_arm: [
      cube('robe_sleeve', 'shroud', [4.2, 34.6, -1.8], [7.6, 42, 1.8]),
      cube('spaulder', 'blackIron', [4, 39.8, -2.6], [8.6, 42.8, 2.6]),
      cube('spaulder_lame', 'blackIron', [4.6, 37.8, -2.3], [8.3, 40, 2.3], { light: -0.06 }),
      cube('spaulder_spike', 'paleSteel', [6.6, 42.6, -0.6], [7.8, 45.6, 0.6]),
    ],
    forearm: [
      cube('robe_cuff', 'shroud', [4, 31.6, -2], [7.8, 36, 2.4]),
      cube('rider_vambrace', 'blackIron', [4.4, 30.4, -1.6], [7.2, 33.4, 1.6]),
    ],
    hand: [
      cube('rider_palm', 'blackIron', [4.7, 28.4, -1.4], [7, 30.9, 1.4]),
      cube('rider_thumb', 'blackIron', [4.2, 28.9, -1.8], [5.1, 30.5, -0.6]),
      cube('rider_claws', 'paleSteel', [4.9, 27.8, -1.7], [6.8, 28.8, 0.2], { light: -0.15 }),
    ],
    thigh: [cube('robe_thigh', 'shroud', [0.7, 22.4, -2.2], [4.5, 31, 2.2])],
    shin: [
      cube('rider_shin', 'darkLeather', [1.1, 16, -1.7], [4.1, 23.4, 1.7]),
      cube('rider_greave', 'blackIron', [0.9, 16.8, -2.2], [4.3, 24, -0.6]),
      cube('robe_hem', 'shroud', [0.6, 19.6, -1], [4.6, 24, 2.5]),
    ],
    foot: [
      cube('sabaton', 'blackIron', [1.1, SOLE, -3], [4.1, SOLE + 2.4, 1.8]),
      cube('sabaton_tip', 'blackIron', [1.6, SOLE, -5], [3.6, SOLE + 1.4, -2.8], { light: 0.08 }),
      cube('stirrup', 'paleSteel', [0.8, SOLE - 0.5, -1.6], [4.4, SOLE + 0.1, 0.4]),
    ],
  };
  const [root, hips, ...body] = biped(JOINTS);
  const rider = [{ ...hips, parent: 'barrel' }, ...body];
  dressBones(rider, (name) => cubesOf[name] ?? []);
  const bones = [{ ...root, cubes: [] }, ...horseBones(), ...rider, sword(), ...cloak(), waveRing('wave_front', 1.15), waveRing('wave_back', 0.8)];
  return { ...rigOf(bones, { grip: GRIP, ball: -2.6 }), sole: SOLE, mount: 'barrel', prepare: mountRider };
}

/** The blade in a vertical plane beside the horse: 0° forward, 90° up, 180° backward; `out` leans it off the horse. */
function blade(angle, out = 0.12) {
  const a = (angle * Math.PI) / 180;
  return { sword: { space: 'barrel', dir: [out, Math.sin(a), -Math.cos(a)], up: [0, Math.cos(a), Math.sin(a)] } };
}

const REINS = [-2.6, 34.4, -8.2];
const SWORD_HAND = { at: [8.4, 34, -6], pole: [1, -0.5, 0.8] };
const hands = (right = SWORD_HAND.at, left = REINS) => ({
  right: { space: 'chest', at: right, pole: SWORD_HAND.pole },
  left: { space: 'chest', at: left, pole: [-1, -0.6, 0.6] },
});
const seat = (forward = 0) => Object.fromEntries([['right', 1], ['left', -1]].map(([side, x]) => [
  side, { space: 'barrel', at: [x * 8.2, 16.4, -2 - forward] },
]));

const STANCE = {
  barrel: {}, croup: {}, neck: { rot: [-34, 0, 0] }, horse_head: { rot: [-8, 0, 0] }, mane: {},
  tail: { rot: [-16, 0, 0] }, tail_tip: { rot: [8, 0, 0] },
  hips: {}, torso: { rot: [-2, 0, 0] }, chest: { rot: [-3, 0, 0] }, head: { rot: [-4, 0, 0] },
  cloak: { rot: [-10, 0, 0] }, cloak_mid: { rot: [-60, 0, 0] }, cloak_low: { rot: [44, 0, 0] },
  hooves: standing(), feet: seat(), hands: hands(), held: blade(62),
};
/** The stance with rotations and offsets added to some bones, and other fields replaced. */
const posed = (changes, fields = {}) => ({ ...shifted(STANCE, changes), ...fields });

export function dreadRider() {
  const { windupTicks, attackTicks, deathTicks, speed } = unitNumbers('dread_rider', 'dread_blade');
  const charge = unitNumbers('dread_rider', 'ride_down');
  const terror = unitNumbers('dread_rider', 'terror_wave');
  const r = rig();
  return {
    bones: r.bones, texture: { size: 256, density: 2 },
    animations: [
      idle(r),
      trot(r, 'walk', speed, {}),
      gallop(r, 'gallop', charge.chargeSpeed, { ticks: 9, held: blade(-4, 0.05), right: [8.2, 38.6, -10] }),
      flee(r, speed),
      hit(r),
      death(r, deathTicks),
      blow(r, windupTicks, attackTicks),
      rear(r, charge.windupTicks),
      halt(r, charge.attackTicks - charge.windupTicks),
      terrorWave(r, terror),
    ],
  };
}

/** Breathes, tosses its head, sweeps its tail and paws the ground once; the rider slowly looks around. */
function idle(r) {
  const ticks = 80;
  const period = seconds(ticks);
  const toss = track([[0, 0], [2.3, 0], [2.6, 1, 'out'], [2.8, 0.2], [3, 0.7], [3.4, 0], [period, 0]]);
  const paw = track([[0, [0, 0, 0]], [0.9, [0, 0, 0]], [1.15, [0, 5, -4]], [1.35, [0, 0.2, -4.5], 'in'], [1.6, [0, 0, 2.5]], [1.85, [0, 3, 0]], [2, [0, 0, 0]], [period, [0, 0, 0]]]);
  return bake(r, {
    name: 'idle', ticks, loop: 'loop',
    pose: (t) => {
      const lungs = 0.5 - 0.5 * Math.cos((2 * t / period) * 2 * Math.PI);
      const sway = wave(t, period);
      return posed({
        barrel: { pos: [0, 0.35 * lungs, 0] },
        neck: { rot: [2 * lungs + 12 * toss(t), 3 * sway, 0] },
        horse_head: { rot: [-2 * lungs - 16 * toss(t), 4 * sway, 0] },
        horse_jaw: { rot: [-9 * toss(t), 0, 0] },
        mane: { rot: [0, 0, 4 * toss(t) + 1.5 * sway] },
        tail: { rot: [0, 0, 12 * wave(t, period / 2)] }, tail_tip: { rot: [0, 0, 16 * wave(t - 0.25, period / 2)] },
        chest: { rot: [1.5 * lungs, 0, 0] }, head: { rot: [0, 16 * sway, 0] },
        cloak_mid: { rot: [3 * lungs, 0, 1.5 * sway] }, cloak_low: { rot: [5 * wave(t, period / 2), 0, 2 * sway] },
      }, { hooves: standing({ fore_right: paw(t) }) });
    },
  });
}

/** Diagonal pairs, the body rising twice a cycle; the rider rises with it. */
function trot(r, name, speed, { ticks = 9, extra = () => ({}), fields = () => ({}) }) {
  const period = seconds(ticks);
  const phases = { fore_right: 0, hind_left: 0, fore_left: 0.5, hind_right: 0.5 };
  return bake(r, {
    name, ticks, loop: 'loop',
    pose: (t) => {
      const p = t / period;
      const bounce = Math.sin(4 * Math.PI * (p - 0.18));
      const side = Math.sin(2 * Math.PI * p);
      return {
        ...posed({
          barrel: { pos: [0, -1.1 + 0.9 * bounce, 0], rot: [1.2 * side, 0, 1.6 * side] },
          neck: { rot: [-3 - 3 * bounce, 0, -1.5 * side] }, horse_head: { rot: [4 + 3 * bounce, 0, 0] },
          mane: { rot: [0, 0, 4 * bounce] },
          tail: { rot: [-22 + 5 * bounce, 0, 6 * side] }, tail_tip: { rot: [-10 - 8 * bounce, 0, 6 * side] },
          hips: { pos: [0, 0.6 + 0.6 * bounce, 0] }, torso: { rot: [-4, 0, -1.6 * side] }, chest: { rot: [-4 - 1.5 * bounce, 0, 0] }, head: { rot: [6 + bounce, 0, 0] },
          cloak: { rot: [-12, 0, 0] }, cloak_mid: { rot: [-4 + 7 * bounce, 0, 2 * side] }, cloak_low: { rot: [-26 - 11 * bounce, 0, 3 * side] },
          ...extra(p),
        }),
        hooves: gaitHooves(p, { period, speed, contact: 0.3, lift: 6, phases }),
        ...fields(p),
      };
    },
  });
}

/** Hind hooves then fore ones, a gathered flight, the back arching and stretching; the blade levelled at the enemy. */
function gallop(r, name, speed, { ticks, held, right }) {
  const period = seconds(ticks);
  const phases = { hind_left: 0, hind_right: 0.12, fore_left: 0.42, fore_right: 0.54 };
  return bake(r, {
    name, ticks, loop: 'loop',
    pose: (t) => {
      const p = t / period;
      const rock = Math.sin(2 * Math.PI * (p + 0.03));
      const stretch = Math.cos(2 * Math.PI * (p - 0.28));
      return posed({
        barrel: { pos: [0, -2.6 + 1.5 * Math.cos(2 * Math.PI * (p - 0.86)), 0], rot: [6.5 * rock, 0, 0] },
        croup: { rot: [-7 * stretch + 2, 0, 0] },
        neck: { rot: [-18 - 7 * rock + 3 * stretch, 0, 0] }, horse_head: { rot: [20 + 3 * rock, 0, 0] }, horse_jaw: { rot: [-9, 0, 0] },
        mane: { rot: [-9 + 6 * rock, 0, 5 * stretch] },
        tail: { rot: [-52 + 9 * rock, 0, 3 * stretch] }, tail_tip: { rot: [-18 - 14 * rock, 0, 0] },
        hips: { pos: [0, 1.2 + 0.7 * stretch, -0.6], rot: [-7 * rock, 0, 0] },
        torso: { rot: [-14, 0, 0] }, chest: { rot: [-16 + 3 * rock, -10, 0] }, head: { rot: [26, 10, 0] },
        cloak: { rot: [-34 + 5 * rock, 0, 0] }, cloak_mid: { rot: [40 - 12 * rock, 0, 0] }, cloak_low: { rot: [-54 + 20 * stretch, 0, 4 * stretch] },
      }, {
        hooves: gaitHooves(p, { period, speed, contact: 0.17, lift: 8.5, phases, gather: 1.5 }),
        feet: seat(1), hands: hands(right, [-2.6, 35.4, -9.6]), held,
      });
    },
  });
}

/** Panic of the mount: head thrown up, eyes back, while the rider ducks behind his arm. */
const flee = (r, speed) => trot(r, 'flee', speed, {
  ticks: 8,
  extra: (p) => {
    const shake = Math.sin(6 * Math.PI * p);
    return {
      neck: { rot: [24, 7 * shake, 0] }, horse_head: { rot: [6, 16 * Math.sin(2 * Math.PI * p), 5 * shake] }, horse_jaw: { rot: [-22, 0, 0] },
      chest: { rot: [-24, 0, 3 * shake] }, head: { rot: [6, 50 * Math.sin(2 * Math.PI * p), 0] },
    };
  },
  fields: () => ({ hands: hands([4.2, 47.4, -5.5], [-3.6, 47.6, -6]), held: blade(120, 0.7) }),
});

/** Flinch: the horse tosses its head, the rider rocks back. */
function hit(r) {
  const shock = [0, 0.8, 1, 0.65, 0.35, 0.12, 0];
  return bake(r, {
    name: 'hit', ticks: shock.length - 1,
    pose: (t) => {
      const s = shock[Math.round(t * 20)];
      return posed({
        barrel: { pos: [0, -0.6 * s, 0.9 * s], rot: [2.5 * s, 0, 0] }, neck: { rot: [13 * s, 5 * s, 0] }, horse_head: { rot: [-6 * s, 0, 5 * s] }, horse_jaw: { rot: [-14 * s, 0, 0] },
        torso: { rot: [6 * s, 0, 0] }, chest: { rot: [9 * s, 8 * s, 0] }, head: { rot: [10 * s, -8 * s, 0] }, cloak_low: { rot: [-12 * s, 0, 0] },
      });
    },
  });
}

/**
 * The great blow, a full wheel of the blade on the right of the horse: gathered up and behind the shoulder, thrown down
 * in front with the horse plunging under it, then carried round along the flank back to the guard.
 */
function blow(r, windupTicks, ticks) {
  const [impact, end] = [seconds(windupTicks), seconds(ticks)];
  const [cocked, held] = [impact - 0.27, impact - 0.15];
  const angle = track([[0, 62], [cocked, 172], [held, 184, 'out'], [impact, -14, 'in'], [impact + 0.1, -72, 'out'], [impact + 0.3, -196], [end, -298, 'out']]);
  const out = track([[0, 0.12], [cocked, 0.32], [impact, 0.02], [impact + 0.1, 0.12], [impact + 0.3, 0.45], [end, 0.12]]);
  const right = track([
    [0, SWORD_HAND.at], [cocked, [9.6, 46.6, 2.4]], [held, [9.4, 47.6, 3]], [impact - 0.05, [7.4, 45, -7.5], 'in'], [impact, [6.2, 37.6, -10.6], 'linear'],
    [impact + 0.1, [7.4, 32.4, -7.4], 'out'], [impact + 0.3, [11.2, 34.6, 1.6]], [end, SWORD_HAND.at],
  ]);
  const left = track([[0, REINS], [cocked, [-3.4, 36, -9]], [impact, [-6, 34.6, -5]], [impact + 0.3, [-4.4, 34, -6.6]], [end, REINS]]);
  // [lean, turn, roll towards the blow] of the rider's body.
  const body = track([[0, [0, 0, 0]], [cocked, [13, -34, 3]], [held, [15, -38, 4]], [impact, [-31, 24, -9], 'in'], [impact + 0.1, [-35, 28, -10], 'out'], [impact + 0.3, [-14, -6, -5]], [end, [0, 0, 0]]]);
  const rise = track([[0, [0, 0, 0]], [cocked, [0, 2.4, 0.6]], [impact, [0.8, 0.8, -1.6], 'in'], [end, [0, 0, 0]]]);
  const horse = track([[0, 0], [held, 1], [impact, -1, 'in'], [impact + 0.12, -1.1], [end, 0]]);
  const neck = track([[0, 0], [held, 1], [impact, -0.6, 'in'], [end, 0]]);
  const step = track([[0, [0, 0, 0]], [cocked * 0.5, [0, 0, 0]], [held, [0, 6.5, -1.5]], [impact, [0, 0, -5], 'in'], [impact + 0.2, [0, 0, -5]], [end - 0.12, [0, 1.6, -1]], [end, [0, 0, 0]]]);
  const cape = track([[0, 0], [held, 0.6], [impact, -1, 'in'], [impact + 0.18, -1.5, 'out'], [end - 0.1, 0.3], [end, 0]]);
  return bake(r, {
    name: 'blow', ticks, keep: [windupTicks],
    pose: (t) => {
      const [lean, turn, roll] = body(t);
      return posed({
        barrel: { pos: [0, -0.6 - 0.9 * Math.abs(horse(t)) + 0.6, -1.4 * Math.max(0, -horse(t))], rot: [6 * horse(t), 0, 0.25 * roll] },
        neck: { rot: [12 * neck(t), 9 * Math.abs(neck(t)), 0] }, horse_head: { rot: [-12 * neck(t), 5 * neck(t), 0] }, horse_jaw: { rot: [-12 * Math.abs(neck(t)), 0, 0] },
        mane: { rot: [0, 0, 6 * neck(t)] }, tail: { rot: [-12 * Math.abs(horse(t)), 0, 8 * horse(t)] },
        hips: { pos: rise(t), rot: [0, turn * 0.15, 0] }, torso: { rot: [lean * 0.4, turn * 0.35, roll * 0.5] }, chest: { rot: [lean * 0.6, turn * 0.5, roll * 0.5] },
        head: { rot: [-lean * 0.55, -turn * 0.8, -roll * 0.6] },
        cloak: { rot: [Math.min(0, cape(t) * 14), 0, 0] }, cloak_mid: { rot: [-9 * cape(t), 0, turn * 0.1] }, cloak_low: { rot: [22 * cape(t), 0, turn * 0.2] },
      }, { hooves: standing({ fore_right: step(t) }), hands: hands(right(t), left(t)), held: blade(angle(t), out(t)) });
    },
  });
}

/** Windup of the charge: gathers, rears up with the blade to the sky, then comes down leaping into the gallop. */
function rear(r, ticks) {
  const end = seconds(ticks);
  const [gathered, up, top] = [0.14, 0.44, 0.6];
  const pitch = track([[0, 0], [gathered, -5], [up, 40, 'out'], [top, 43], [end, 4, 'in']]);
  const pos = track([[0, [0, 0, 0]], [gathered, [0, -2.4, 0.6]], [up, [0, -2.6, 2]], [top, [0, -2.4, 2]], [end, [0, -1, 0], 'in']]);
  const air = track([[0, 0], [gathered, 0], [up - 0.08, 1], [top, 1], [end, 0, 'in']]);
  const angle = track([[0, 62], [up, 96], [top, 100], [end, -4, 'in']]);
  const right = track([[0, SWORD_HAND.at], [gathered, [8.6, 34, -4]], [up, [8.6, 50, -2.4]], [top, [8.6, 50.6, -2]], [end, [8.2, 38.6, -10], 'in']]);
  const neck = track([[0, 0], [gathered, -12], [up, 20], [top, 14], [end, -16, 'in']]);
  return bake(r, {
    name: 'rear', ticks,
    pose: (t) => {
      const [p, a] = [pitch(t), air(t)];
      const kick = a * wave(t - gathered, 0.34);
      // The fore hooves leave the ground for a place under the breast, where they beat the air.
      const folded = {
        ...standing({ hind_right: [0, 0, -2.5 * a], hind_left: [0, 0, 1.5 * a] }),
        fore_right: { at: [4, 6 + 3 * kick, -17 - 2.5 * kick], tilt: 60, space: 'barrel' },
        fore_left: { at: [-4, 8 - 3 * kick, -16 + 2.5 * kick], tilt: 60, space: 'barrel' },
      };
      const hooves = foreInAir(r, standing(), folded, a, posed({ barrel: { rot: [p, 0, 0], pos: pos(t) } }));
      return posed({
        barrel: { pos: pos(t), rot: [p, 0, 0] }, croup: { rot: [-p * 0.22, 0, 0] },
        neck: { rot: [neck(t), 0, 0] }, horse_head: { rot: [-neck(t) * 0.7, 0, 0] }, horse_jaw: { rot: [-24 * a, 0, 0] }, mane: { rot: [0, 0, 5 * kick] },
        tail: { rot: [-46 * a, 0, 8 * kick] }, tail_tip: { rot: [-20 * a, 0, 0] },
        hips: { rot: [-p * 0.45, 0, 0], pos: [0, 1.6 * a, -0.8 * a] }, torso: { rot: [-p * 0.18, 0, 0] }, chest: { rot: [-p * 0.12, -10 * (t / end), 0] }, head: { rot: [p * 0.1, 0, 0] },
        cloak: { rot: [-20 * a, 0, 0] }, cloak_mid: { rot: [36 * a, 0, 0] }, cloak_low: { rot: [-30 * a, 0, 0] },
      }, { hooves, hands: hands(right(t), [-2.6, 35 + 2 * a, -8.6]), held: blade(angle(t), 0.1) });
    },
  });
}

/** The fore hooves `weight` of the way from the ground to a place given in the space of the barrel. */
function foreInAir(r, ground, folded, weight, body) {
  const { origin } = r.byName.barrel;
  const { rot = [0, 0, 0], pos = [0, 0, 0] } = body.barrel;
  const pitch = (rot[0] * Math.PI) / 180;
  const inRoot = ([x, y, z]) => {
    const [dy, dz] = [y - origin[1], z - origin[2]];
    return [x + pos[0], origin[1] + pos[1] + dy * Math.cos(pitch) - dz * Math.sin(pitch), origin[2] + pos[2] + dy * Math.sin(pitch) + dz * Math.cos(pitch)];
  };
  const raised = Object.fromEntries(Object.entries(folded).map(([key, hoof]) => [
    key, hoof.space ? { at: inRoot(hoof.at), tilt: hoof.tilt - rot[0] } : hoof,
  ]));
  return blendHooves(ground, raised, weight);
}

/** End of the charge: sits on its haunches, fore legs braced, the shroud flying past, then steps back into the stance. */
function halt(r, ticks) {
  const end = seconds(ticks);
  const brake = track([[0, 0.35], [0.12, 1, 'out'], [0.3, 0.85], [end, 0]]);
  const angle = track([[0, -4], [0.3, 30], [end, 62]]);
  const right = track([[0, [8.2, 38.6, -10]], [0.2, [9.4, 38, -7]], [end, SWORD_HAND.at]]);
  const cape = track([[0, -1], [0.16, 1.2, 'in'], [0.4, 0.5], [end, 0]]);
  return bake(r, {
    name: 'halt', ticks,
    pose: (t) => {
      const b = brake(t);
      const shake = b * wave(t, 0.16);
      return posed({
        barrel: { pos: [0, -4.4 * b, 2.5 * b], rot: [13 * b, 0, 1.2 * shake] }, croup: { rot: [-15 * b, 0, 0] },
        neck: { rot: [16 * b, 0, 2 * shake] }, horse_head: { rot: [-26 * b, 0, 0] }, horse_jaw: { rot: [-18 * b, 0, 0] }, mane: { rot: [0, 0, 7 * shake] },
        tail: { rot: [-20 * b, 0, 0] }, hips: { pos: [0, 0, -0.5 * b], rot: [-5 * b, 0, 0] }, torso: { rot: [10 * b, 0, 0] }, chest: { rot: [6 * b, 0, 0] }, head: { rot: [-12 * b, 0, 0] },
        cloak: { rot: [Math.min(6, -10 + 14 * cape(t)), 0, 0] }, cloak_mid: { rot: [12 * cape(t), 0, 0] }, cloak_low: { rot: [16 * cape(t), 0, 0] },
      }, {
        hooves: standing({ fore_right: [0, 0, -5.5 * b], fore_left: [0, 0, -3.5 * b], hind_right: [0, 0, -7.5 * b], hind_left: [0, 0, -5.5 * b] }),
        feet: seat(3 * b), hands: hands(right(t), add(REINS, [0, 2 * b, 3 * b])), held: blade(angle(t)),
      });
    },
  });
}

/**
 * The rider rises in the stirrups and raises blade and claw while the horse lifts its fore hand; at the impact the
 * hooves stamp, the blade falls, and two rings of spikes run over the ground to the edge of the wave.
 */
function terrorWave(r, { windupTicks, attackTicks: ticks, range, radius }) {
  const [impact, end] = [seconds(windupTicks), seconds(ticks)];
  const [lifted, top] = [impact * 0.55, impact - 0.14];
  const lift = track([[0, 0], [0.2, -0.15], [lifted, 0.9], [top, 1], [impact, 0, 'in'], [end, 0]]);
  const stamp = track([[0, 0], [top, 0], [impact, 1, 'in'], [impact + 0.35, 0.8], [end, 0]]);
  const swell = track([[0, 0], [lifted, 1], [top, 1.1], [impact, -1, 'in'], [impact + 0.3, -0.7], [end, 0]]);
  const angle = track([[0, 62], [lifted, 88], [top, 94], [impact, 8, 'in'], [impact + 0.3, 8], [end, 62]]);
  const right = track([[0, SWORD_HAND.at], [lifted, [9.6, 50, -2]], [top, [9.6, 51, -1.4]], [impact, [8.4, 36.6, -10], 'in'], [impact + 0.3, [8.4, 36.6, -10]], [end, SWORD_HAND.at]]);
  const left = track([[0, REINS], [lifted, [-10.4, 47.6, -3]], [top, [-10.8, 48.6, -2.6]], [impact, [-9.6, 40, -10], 'in'], [impact + 0.3, [-9.6, 40, -10]], [end, REINS]]);
  const full = ((range + radius) * 16) / WAVE.radius;
  const sunk = WAVE.depth - 24;
  const ring = (delay) => {
    const start = impact + delay;
    const stop = Math.min(end, start + 0.6);
    const size = track([[0, 1], [start - 0.05, 1], [start, 1.6, 'linear'], [stop, full, 'out'], ...(stop < end ? [[end, full]] : [])]);
    // Out of the ground at the impact, then back into it as the wave dies at the edge of its range.
    const height = track([[0, 0], [start - 0.05, 0], [start, WAVE.depth, 'linear'], [stop - 0.2, WAVE.depth], [stop, sunk, 'in'], ...(stop < end ? [[end, sunk]] : [])]);
    return (t) => ({ scale: size(t), pos: [0, height(t), 0] });
  };
  const [front, back] = [ring(0), ring(0.15)];
  return bake(r, {
    name: 'terror', ticks, keep: [windupTicks],
    pose: (t) => {
      const [l, s, w] = [lift(t), stamp(t), swell(t)];
      const tremble = (l + s) * wave(t, 0.15);
      const pitch = 17 * l - 5 * s;
      const pos = [0, -0.8 * l - 2 * s, 0.8 * l - s];
      const folded = {
        ...standing(),
        fore_right: { at: [4, 6.5, -14.5], tilt: 50, space: 'barrel' }, fore_left: { at: [-4, 4.5, -13], tilt: 45, space: 'barrel' },
      };
      return {
        ...posed({
          barrel: { pos, rot: [pitch, 0, 0] }, croup: { rot: [-pitch * 0.3, 0, 0] },
          neck: { rot: [16 * l - 12 * s, 2 * tremble, 0] }, horse_head: { rot: [-8 * l + 26 * s, 0, 3 * tremble] }, horse_jaw: { rot: [-20 * Math.max(0, l) - 32 * s, 0, 0] },
          mane: { rot: [0, 0, 6 * tremble] }, tail: { rot: [-20 * Math.abs(w), 0, 5 * tremble] }, tail_tip: { rot: [-22 * Math.abs(w), 0, 0] },
          hips: { pos: [0, 3.4 * Math.max(0, l), 0], rot: [-pitch * 0.7, 0, 0] }, torso: { rot: [6 * l - 12 * s, 0, 0] }, chest: { rot: [9 * l - 15 * s, 0, 0] }, head: { rot: [8 * l + 16 * s, 0, 2 * tremble] },
          cloak: { rot: [-24 * Math.abs(w), 0, 0] }, cloak_mid: { rot: [34 * Math.abs(w) - 4 * tremble, 0, 0] }, cloak_low: { rot: [-46 * Math.abs(w) + 9 * tremble, 0, 0] },
        }, {
          hooves: foreInAir(r, standing(), folded, Math.max(0, l), { barrel: { rot: [pitch, 0, 0], pos } }),
          hands: hands(right(t), left(t)), held: blade(angle(t), 0.12),
        }),
        wave_front: front(t), wave_back: back(t),
      };
    },
  });
}

/** The fore legs give way, the horse rolls onto its right side and the rider goes down with it, his blade thrown clear. */
function death(r, ticks) {
  const end = seconds(ticks);
  const [knees, ground, settle] = [0.55, 1.15, 1.4];
  const roll = track([[0, 0], [knees, -6], [ground, -88, 'in'], [ground + 0.12, -82, 'out'], [settle, -87, 'in'], [end, -87]]);
  const drop = track([[0, 0], [0.15, -0.1], [knees, 1, 'in'], [end, 1]]);
  const down = track([[0, 0], [knees * 0.6, 0], [ground, 1, 'in'], [end, 1]]);
  const twitch = track([[0, 0], [ground, 0], [settle, 1], [settle + 0.25, 0], [end, 0]]);
  const right = track([[0, SWORD_HAND.at], [knees, [9, 40, -9]], [ground, [6.4, 47, -10]], [end, [6.4, 47, -10]]]);
  const left = track([[0, REINS], [0.2, [-7, 42, -6]], [ground, [-6, 33, -9]], [end, [-6, 33, -9]]]);
  const folded = {
    fore_right: { at: [4, 1, -3], tilt: 70 }, fore_left: { at: [-4, 1.5, -5], tilt: 70 }, hind_right: { at: [4.2, 0, 8] }, hind_left: { at: [-4.2, 0, 13] },
  };
  const lying = {
    fore_right: { at: [3, 6, -19], tilt: 30 }, fore_left: { at: [-2, 9, -13], tilt: 60 }, hind_right: { at: [3, 4, 18], tilt: 20 }, hind_left: { at: [-2, 6, 12], tilt: 40 },
  };
  const swordDir = track([[0, [0.12, 0.88, -0.47]], [knees, [0.6, 0.5, -0.6]], [ground, [0.5, 0, -0.87]], [end, [0.5, 0, -0.87]]]);
  const swordUp = track([[0, [0, 0.47, 0.88]], [knees, [0.4, 0.7, 0.4]], [ground, [0.87, 0, 0.5]], [end, [0.87, 0, 0.5]]]);
  const loose = track([[0, 0], [knees, 0], [ground, 1, 'in'], [end, 1]]);
  return bake(r, {
    name: 'death', ticks, loop: 'hold', falling: true,
    pose: (t) => {
      const [d, g] = [drop(t), down(t)];
      return {
        ...posed({
          root: { rot: [0, 0, roll(t)], pos: [-14 * g, 0, 0] },
          barrel: { pos: [0, -8 * d * (1 - g), 0], rot: [-14 * d * (1 - g), 0, 0] },
          neck: { rot: [-20 * d + 6 * g + 8 * twitch(t), 0, -10 * g] }, horse_head: { rot: [10 * d, 0, 0] }, horse_jaw: { rot: [-16 * d, 0, 0] },
          tail: { rot: [-20 * g, 0, 10 * g] },
          hips: { pos: [0, 0.6 * g, -1 * g] }, torso: { rot: [-16 * d, 0, 0] }, chest: { rot: [-22 * d + 10 * g, 14 * g, -6 * g] }, head: { rot: [-22 * d, 20 * g, 0] },
          cloak: { rot: [-8 * g, 0, 0] }, cloak_mid: { rot: [30 * g, 0, 0] }, cloak_low: { rot: [-30 * g, 0, 0] },
        }),
        hooves: blendHooves(blendHooves(standing(), folded, d), lying, g),
        hands: hands(right(t), left(t)),
        held: { sword: { space: 'model', dir: swordDir(t), up: swordUp(t), at: { point: [40, 1, -8], weight: loose(t) } } },
      };
    },
  });
}
