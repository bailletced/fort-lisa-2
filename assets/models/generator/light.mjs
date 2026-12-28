// The light of a dwelling: a pillar of cloud and fire, five blocks high, that nobody holds. Two ribbons of dark smoke
// climb around a column of flame, turning, wide at the foot and at the crown; the fire shows between them, and its
// tongues and sparks rise faster than the smoke. Every part is a bone of the root, placed by `pillar`.
import { bake } from './clips.mjs';
import { clamp, noise, track } from './math.mjs';
import { cube } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const TURN = Math.PI * 2;
const DEGREES = 360 / TURN;
/** Px. */
const HEIGHT = 80;
/** One climb of the smoke, and one turn of the ribbons. Long: the pillar must look slow. */
const LOOP = 120;

const PUFFS = 28;
const RIBBONS = 2;
const RIBBON_TURNS = 1.25;
const CORES = 5;
const TONGUES = 11;
/** Climbs per loop. */
const TONGUE_CLIMBS = 3;
const SPARKS = 7;
const SPARK_CLIMBS = 4;

/** Smoke and fire have no contact to keep: far fewer keyframes, for a file that stays small. */
const LOOSE = { rotation: 6, position: 0.45, scale: 0.06 };

const range = (count) => Array.from({ length: count }, (_, i) => i);
const fraction = (v) => ((v % 1) + 1) % 1;
/** The pivot of every part in the file, in px; the clips place it. */
const REST = [0, HEIGHT / 2, 0];

/** Around the pivot, so that a part turns and grows on itself. */
const lump = (name, material, [w, h, d], [x, y, z] = [0, 0, 0], extra = {}) => cube(name, material,
  [x - w / 2, REST[1] + y - h / 2, z - d / 2], [x + w / 2, REST[1] + y + h / 2, z + d / 2],
  { origin: [x, REST[1] + y, z], ...extra });

/** How bright each pixel of a puff is with the fire behind it: its side towards the fire, the one below, the edges. */
const FIRELIGHT = {
  north: () => 0.95,
  down: () => 0.5,
  east: (x) => 1.5 * (x - 0.62),
  west: (x) => 1.5 * (0.38 - x),
};
const firelit = ({ face, w, h, set }) => {
  const lightOf = FIRELIGHT[face];
  if (!lightOf) return;
  for (let y = 0; y < h; y += 1) {
    for (let x = 0; x < w; x += 1) {
      const glow = lightOf((x + 0.5) / w) - 0.35 * Math.hypot((x + 0.5) / w - 0.5, (y + 0.5) / h - 0.5) + 0.06 * noise(`${face}${x},${y}`);
      if (glow > 0.12) set(x, y, 'emberSmoke', glow);
    }
  }
};

/** Three clumps of small lumps, so that no two neighbours are the same. The north side is the one towards the fire. */
const PUFF_SHAPES = [
  [[[6.6, 6, 5.6], [0, 0, 0], 0], [[4.6, 4.4, 4.6], [3.4, 1.4, 0.4], 45], [[4.4, 4, 4.4], [-3.6, -0.8, 0.8], 0], [[4, 3.8, 4], [-1.2, 3.8, 0.4], 45], [[3.4, 3, 3.4], [1.8, -3.4, 0.8], 0], [[3.2, 3.2, 3.2], [0.6, 0.8, 3.6], 45]],
  [[[6, 6.6, 5.6], [0, 0, 0], 45], [[4.8, 4.4, 4.4], [-3.2, 2, 0.6], 0], [[4.4, 4.6, 4.4], [3.4, -1.2, 0.4], 0], [[3.8, 3.4, 3.8], [1.6, 3.8, 0.8], 0], [[3.4, 3.4, 3.4], [-2.4, -3, 0.6], 45], [[3.2, 3, 3.2], [-0.8, -0.6, 3.6], 0]],
  [[[7, 5.4, 5.8], [0, 0, 0], 0], [[4.6, 4.6, 4.6], [1.2, 3.2, 0.4], 0], [[4, 4, 4], [-3.8, 1.2, 0.6], 45], [[4, 3.8, 4], [3.9, 0.2, 0.8], 45], [[3.6, 3.2, 3.6], [-1.6, -3.2, 0.6], 0], [[3.4, 3.2, 3.4], [1, 0.4, 3.6], 0]],
];

function skeleton() {
  const part = (name, cubes) => ({ name, parent: 'root', origin: REST, cubes });
  return [
    { name: 'root', origin: [0, 0, 0], cubes: [] },
    // `glow_`: these bones shine by themselves (WseeModelPack).
    ...range(CORES).map((i) => part(`glow_core_${i}`, [
      lump('core', 'flame', [6.2, 20, 6.2], [0, 0, 0], { light: 0.1 }),
      lump('core_turned', 'flame', [6.2, 17, 6.2], [0, 0, 0], { rotation: [0, 45, 0] }),
    ])),
    part('glow_crest', [
      lump('crest', 'fire', [5, 7, 5], [0, -3, 0], { light: 0.24, rotation: [0, 45, 0] }),
      lump('crest_middle', 'fire', [3.4, 7, 3.4], [0.5, 2.5, 0], { light: 0.1 }),
      lump('crest_tip', 'fire', [1.8, 6, 1.8], [-0.2, 8, 0], { rotation: [0, 45, 0] }),
    ]),
    ...range(TONGUES).map((i) => part(`glow_tongue_${i}`, [
      lump('tongue', 'fire', [3.2, 5, 3], [0, -5, 0], { light: 0.2 }),
      lump('tongue_middle', 'fire', [2.7, 5, 2.3], [0.6, -1, 0], { light: 0.1 }),
      lump('tongue_neck', 'fire', [1.8, 5, 1.6], [0.1, 3, 0]),
      lump('tongue_tip', 'fire', [0.9, 4.4, 0.9], [-0.5, 7, 0], { light: -0.14 }),
    ])),
    ...range(SPARKS).map((i) => part(`glow_spark_${i}`, [lump('spark', 'flame', [1.3, 1.9, 1.3])])),
    ...range(PUFFS).map((i) => part(`puff_${i}`, PUFF_SHAPES[i % PUFF_SHAPES.length].map(([size, at, yaw], k) => lump(
      `puff_${i % PUFF_SHAPES.length}_${k}`, 'smoke', size, at, { rotation: [0, yaw, 0], light: 0.05 * Math.sign(at[1]), decal: firelit },
    )))),
  ];
}

/** How far from the middle the smoke turns, at `h` of the height: wide at the foot, narrow, then wide at the crown. */
const smokeRadius = (h) => 6 + 5 * (1 - h) ** 5 + 5 * h ** 5;

const still = { width: 1, height: 1, smoke: 1, fire: 1, burst: 0, lean: 0 };

/** Where a part is on the pillar at `h` of its height, `angle` and `radius` away from the middle. */
const placed = ({ height, lean }, angle, radius, h) => ({
  pos: [Math.sin(angle) * radius, h * HEIGHT * height + 1.5 - REST[1], Math.cos(angle) * radius - lean * h ** 1.4],
});
const tilt = ({ lean }, h) => -Math.atan((lean * 1.4 * h ** 0.4) / HEIGHT) * DEGREES;
/** The pose of `count` parts, by name. */
const posed = (name, count, pose) => Object.fromEntries(range(count).map((i) => [`${name}_${i}`, pose(i)]));

const cores = (shape) => posed('glow_core', CORES, (i) => {
  const h = (i + 0.5) / CORES;
  const sway = (cycles, shift) => Math.sin((shape.turns * cycles - h * 1.6 + shift) * TURN);
  const { pos } = placed(shape, 0, 0, h * 0.92);
  return {
    pos: [pos[0] + 0.9 * sway(9, 0), pos[1], pos[2] + 0.9 * sway(7, 0.3)],
    rot: [tilt(shape, h), shape.turns * 360 * (i % 2 ? 1 : -1) + i * 20, 0],
    scale: shape.fire * (0.9 + 0.16 * (1 - h) + 0.13 * sway(11, 0.5)),
  };
});

const crest = (shape) => {
  const flap = Math.sin(shape.turns * 10 * TURN);
  return { ...placed(shape, 0, 0, 0.95), rot: [tilt(shape, 1), -shape.turns * 360, 7 * flap], scale: shape.fire * (1.05 + 0.18 * flap) };
};

const tongues = (shape) => posed('glow_tongue', TONGUES, (i) => {
  const h = fraction(i / TONGUES + shape.turns * TONGUE_CLIMBS);
  // Between the ribbons, where they are seen.
  const angle = ((i % 2) / 2 + 0.25 + h * RIBBON_TURNS + shape.turns + 0.06 * noise(`tongue${i}`)) * TURN;
  return {
    ...placed(shape, angle, (3.4 + 2.2 * h) * Math.min(1.2, shape.width) + shape.burst, h * 0.97),
    rot: [tilt(shape, h), angle * DEGREES, 16 * Math.sin((h * 3 + i / 3) * TURN)],
    scale: Math.max(0.02, (0.35 + 0.65 * shape.fire) * (1.35 - 0.45 * h) * envelope(h, 0.14, 0.3)),
  };
});

const sparks = (shape) => posed('glow_spark', SPARKS, (i) => {
  const h = fraction(i / SPARKS + shape.turns * SPARK_CLIMBS);
  const angle = (i * 0.38 + h * 0.9 + shape.turns * 2) * TURN;
  return {
    ...placed(shape, angle, 9 + 4 * noise(`spark${i}`) + 4 * h + shape.burst * 1.6, h * 1.08),
    rot: [0, h * 720, 0],
    scale: Math.max(0.02, shape.fire * envelope(h, 0.1, 0.4)),
  };
});

const puffs = (shape) => posed('puff', PUFFS, (i) => {
  const h = fraction((i + 0.3 * noise(`rise${i}`)) / PUFFS + shape.turns);
  const angle = ((i % RIBBONS) / RIBBONS + h * RIBBON_TURNS + shape.turns + 0.03 * noise(`turn${i}`)) * TURN;
  return {
    ...placed(shape, angle, smokeRadius(h) * shape.width * (1 + 0.12 * noise(`wide${i}`)), h),
    // It rolls outwards as it climbs, its lit side still towards the fire.
    rot: [14 * Math.sin((h * 2 + i * 0.17) * TURN), angle * DEGREES, 24 * Math.sin((h * 1.5 + i * 0.29) * TURN)],
    scale: Math.max(0.02, shape.smoke * (0.76 + 0.46 * (1 - h) ** 4 + 0.5 * h ** 4 + 0.12 * noise(`size${i}`)) * envelope(h, 0.05, 0.08)),
  };
});

/**
 * The whole pillar, `turns` of the loop after its start, where every part is back at its place at each whole turn: a
 * part that climbs starts again at the foot once too small to be seen. The rest shapes it: `width` and `height` are
 * factors of the smoke, `smoke` and `fire` those of the size of the parts, `burst` how far in px the tongues are
 * thrown out, `lean` how far ahead in px the crown is.
 */
function pillar(turns, change = {}) {
  const shape = { turns, ...still, ...change };
  return { ...cores(shape), glow_crest: crest(shape), ...tongues(shape), ...sparks(shape), ...puffs(shape) };
}

/** 0 at both ends of the climb, 1 from `grown` to `1 - fading`. */
const envelope = (h, grown, fading) => clamp(Math.min(h / grown, (1 - h) / fading), 0, 1);

/** It draws in and flares on the second tick, then opens again. */
const struck = [0, 0.8, 1, 0.75, 0.45, 0.18, 0];

/** The fire sinks first, then the smoke falls on it, spreads on the ground and goes. */
function collapsing(length) {
  const at = (share) => length * share;
  const height = track([[0, 1], [at(0.12), 1.06], [at(0.62), 0.06, 'in'], [length, 0.03]]);
  const width = track([[0, 1], [at(0.15), 0.75], [at(0.55), 1.1], [length, 2.3, 'out']]);
  const smoke = track([[0, 1], [at(0.6), 1.05], [at(0.75), 0.9], [length, 0.02, 'in']]);
  const fire = track([[0, 1], [at(0.12), 1.35], [at(0.62), 0.45, 'in'], [at(0.8), 0.02], [length, 0.02]]);
  return (t) => ({ height: height(t), width: width(t), smoke: smoke(t), fire: fire(t) });
}

export function light() {
  const { attackTicks, deathTicks, windupTicks } = unitNumbers('light');
  const bones = skeleton();
  const rig = { bones, byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])) };
  const turnsAt = (t) => t / seconds(LOOP);
  // `flying`: no contact with the ground to check, as the smoke at its foot dips into it.
  const clip = (name, ticks, options) => bake(rig, { name, ticks, flying: true, tolerance: LOOSE, ...options });
  const death = collapsing(seconds(deathTicks));
  return {
    bones, texture: { size: 256, density: 2 },
    animations: [
      clip('burn', LOOP, { loop: 'loop', pose: (t) => pillar(turnsAt(t)) }),
      clip('drift', LOOP, { loop: 'loop', pose: (t) => pillar(turnsAt(t), { lean: 17 }) }),
      clip('flicker', attackTicks, {
        keep: [windupTicks],
        pose: (t) => pillar(turnsAt(t), { fire: 1 + 0.25 * Math.sin((t / seconds(attackTicks)) * Math.PI) }),
      }),
      clip('hit', struck.length - 1, {
        pose: (t) => {
          const s = struck[Math.round(t * 20)];
          return pillar(turnsAt(t), { width: 1 - 0.3 * s, height: 1 - 0.18 * s, smoke: 1 - 0.38 * s, fire: 1 + 0.6 * s, burst: 5 * s });
        },
      }),
      clip('death', deathTicks, { loop: 'hold', pose: (t) => pillar(turnsAt(t), death(t)) }),
    ],
  };
}
