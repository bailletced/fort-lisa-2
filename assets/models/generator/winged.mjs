// The two flying units: a harpy, upright, which strikes with its talons, and a crow. Neither has the arms nor the legs
// of a biped: their bones are turned directly. A flying unit is drawn at its altitude; its clips move it around there.
import { track } from './math.mjs';
import { bake } from './clips.mjs';
import { wave } from './gaits.mjs';
import { cube, mirrored } from './rig.mjs';
import { drawing } from './painter.mjs';
import { seconds, unitNumbers } from './units.mjs';

const SIDES = [['right', 1], ['left', -1]];

/**
 * Bones of a flyer; those of `right` are written once and mirrored. `lean` is how far its body leans to fly level,
 * `wingPitch` the turn that then keeps its wings flat.
 */
function flyer({ middle, right, lean }) {
  const bones = [{ name: 'root', origin: [0, 0, 0], cubes: [] }, ...middle];
  for (const { name, parent, origin, cubes } of right) {
    const sided = right.some((bone) => bone.name === parent);
    for (const [side, sign] of SIDES) {
      bones.push({
        name: `${name}_${side}`, parent: sided ? `${parent}_${side}` : parent,
        origin: [sign * origin[0], origin[1], origin[2]], cubes: sign > 0 ? cubes : mirrored(cubes),
      });
    }
  }
  return { bones, byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])), lean };
}

/** Wings raised by `up` degrees, their tips by `tip` more, swept back by `sweep` and turned flat by `pitch`. */
const wings = ({ up, tip, sweep = 0, pitch = 0 }) => Object.fromEntries(SIDES.flatMap(([side, s]) => [
  [`wing_${side}`, { rot: [pitch, -s * sweep, s * up] }],
  [`wing_tip_${side}`, { rot: [0, -s * sweep * 0.8, s * tip] }],
]));

const legs = (thigh, claw) => Object.fromEntries(SIDES.flatMap(([side]) => [
  [`leg_${side}`, { rot: [thigh, 0, 0] }], [`talon_${side}`, { rot: [claw, 0, 0] }],
]));

/** Beats its wings: the body rises while they go down, and their tips follow late. */
function beat(rig, { name, ticks, lean, up = 8, reach, look = () => [0, 0, 0], leg = [-24, -20] }) {
  const period = seconds(ticks);
  return bake(rig, {
    name, ticks, loop: 'loop', flying: true,
    pose: (t) => {
      const flap = Math.cos((t / period) * 2 * Math.PI);
      const late = Math.cos((t / period - 0.16) * 2 * Math.PI);
      const swing = wave(t, period);
      return {
        root: { pos: [0, -1.6 * flap, 0] },
        body: { rot: [lean + 2 * swing, 0, 0] },
        head: { rot: [-lean * 0.85, 0, 0].map((v, i) => v + look(t / period)[i]) },
        tail: { rot: [6 * late, 0, 0] },
        ...wings({ up: up + reach * flap, tip: reach * 0.75 * late, sweep: 4 - 6 * swing, pitch: -lean * 0.9 }),
        ...legs(leg[0] + 4 * swing, leg[1]),
      };
    },
  });
}

/** Climbs, folds its wings and drops on its prey, talons first; they close at the impact, and it beats back up. */
function swoop(rig, { windupTicks, attackTicks, lean }) {
  const [impact, end] = [seconds(windupTicks), seconds(attackTicks)];
  const back = impact * 0.5;
  const at = track([[0, [0, 0, 0]], [back, [0, 7, 5]], [impact, [0, -26, -7], 'in'], [end, [0, 0, 0]]]);
  const tilt = track([[0, lean], [back, lean + 14], [impact, 26, 'in'], [end, lean]]);
  const up = track([[0, 8], [back, 52], [impact, 38], [(impact + end) / 2, -28], [end, 8]]);
  const sweep = track([[0, 4], [back, 10], [impact - 0.1, 46], [impact, 20], [end, 4]]);
  const thigh = track([[0, -24], [back, 10], [impact, 62, 'in'], [end, -24]]);
  const claw = track([[0, -20], [back, 30], [impact - 0.05, 38], [impact, -30, 'linear'], [end, -20]]);
  return bake(rig, {
    name: 'swoop', ticks: attackTicks, keep: [windupTicks], flying: true,
    pose: (t) => ({
      root: { pos: at(t) },
      body: { rot: [tilt(t), 0, 0] },
      head: { rot: [-tilt(t) * 0.6 - 18, 0, 0] },
      ...wings({ up: up(t), tip: up(t) * 0.5, sweep: sweep(t), pitch: -tilt(t) * 0.8 }),
      ...legs(thigh(t), claw(t)),
    }),
  });
}

function hit(rig, { lean }) {
  const shock = track([[0, 0], [0.05, 0.75], [0.1, 1], [0.3, 0]]);
  return bake(rig, {
    name: 'hit', ticks: 6, flying: true,
    pose: (t) => {
      const s = shock(t);
      return {
        root: { pos: [0, -3 * s, 3 * s] },
        body: { rot: [lean + 16 * s, 0, 9 * s] },
        head: { rot: [-lean * 0.85 + 12 * s, -14 * s, 0] },
        ...wings({ up: 8 + 34 * s, tip: 26 * s, sweep: 4 + 16 * s, pitch: -lean * 0.9 }),
        ...legs(-24 + 30 * s, -20),
      };
    },
  });
}

/** Px. Seen from afar, a unit is one item model, which reaches 6 blocks around its feet: it cannot start higher. */
const FAR_FALL = 28;

/** The engine lays a dead unit on what is under it: the clip starts `from` px above, and falls from there. */
function death(rig, { ticks, lean, from, rest }) {
  const [end, ground] = [seconds(ticks), 0.6];
  const height = track([[0, from], [0.1, from + 2], [ground, 0, 'in'], [end, 0]]);
  const tilt = track([[0, [lean, 0, 0]], [ground, rest], [end, rest]]);
  const up = track([[0, 20], [0.2, 74], [ground, 60], [ground + 0.15, 4, 'in'], [end, 4]]);
  const limp = track([[0, 0], [ground, 1], [end, 1]]);
  return bake(rig, {
    name: 'death', ticks, loop: 'hold', falling: true, lift: height,
    pose: (t) => ({
      body: { rot: tilt(t) },
      head: { rot: [-lean * 0.85 * (1 - limp(t)), 34 * limp(t), 0] },
      ...wings({ up: up(t), tip: -up(t) * 0.35, sweep: 12 * limp(t), pitch: -lean * 0.9 * (1 - limp(t)) }),
      ...legs(-24 + 30 * limp(t), -20),
    }),
  });
}

function flyingUnit(id, rig, rest) {
  const { windupTicks, attackTicks, deathTicks, altitude } = unitNumbers(id);
  const { lean } = rig;
  const upright = lean * 0.35;
  const overTheShoulder = (p) => [0, 50 * wave(p, 1), 0];
  const clips = (from) => [
    beat(rig, { name: 'hover', ticks: 16, lean: upright, reach: 40, leg: [-6, -10] }),
    beat(rig, { name: 'fly', ticks: 12, lean, reach: 34 }),
    beat(rig, { name: 'flee', ticks: 8, lean: lean * 1.1, reach: 46, look: overTheShoulder, leg: [-38, -30] }),
    hit(rig, { lean: upright }),
    death(rig, { ticks: deathTicks, lean, from, rest }),
    swoop(rig, { windupTicks, attackTicks, lean: upright }),
  ];
  return { bones: rig.bones, texture: { size: 128, density: 2 }, animations: clips(altitude * 16), farAnimations: clips(FAR_FALL) };
}

/** A foot of three toes in front and one behind, its sole at `y`. */
const talon = (x, y, z, size) => [
  cube('toe_middle', 'brass', [x - 0.45, y, z - 3.4 * size], [x + 0.45, y + 0.9, z]),
  cube('toe_outer', 'brass', [x + 0.6, y, z - 2.7 * size], [x + 1.4, y + 0.9, z]),
  cube('toe_inner', 'brass', [x - 1.4, y, z - 2.7 * size], [x - 0.6, y + 0.9, z]),
  cube('toe_back', 'brass', [x - 0.45, y, z], [x + 0.45, y + 0.9, z + 1.8 * size]),
  cube('claw', 'dark', [x - 0.35, y - 0.3, z - 4.2 * size], [x + 0.35, y + 0.6, z - 3.4 * size]),
];

const HARPY_FACE = [
  'hhhhhhhhhh',
  'hhh....hhh',
  'hh......hh',
  '.hh....hh.',
  '..hh..hh..',
  '.ybs..sby.',
  '..s....s..',
  '..........',
  '..........',
  '...mmmm...',
  '....mm....',
  '..........',
];
const HARPY_LEGEND = { h: ['harpyPlume', 0.25], y: ['brass', 0.9], b: ['dark', 0.2], s: ['skin', 0.25], m: ['mouth', 0.7] };

/** A woman's bust on the legs of a bird, with wings instead of arms. */
export function harpy() {
  const plume = 'harpyPlume';
  const rig = flyer({
    lean: -52,
    middle: [
      {
        name: 'body', parent: 'root', origin: [0, 13, 0],
        cubes: [
          cube('pelvis', plume, [-3.4, 11.2, -2.3], [3.4, 15.6, 2.5]),
          cube('belly', 'skin', [-2.7, 15.4, -1.8], [2.7, 18.6, 1.7]),
          cube('ribs', plume, [-3.6, 18.2, -2.2], [3.6, 24.2, 2.3]),
          cube('wrap', 'cloth', [-3.8, 18.6, -2.7], [3.8, 22.2, 2.5]),
          cube('sash', 'cloth', [-3.6, 14.2, -2.6], [3.6, 15.8, 2.8]),
          cube('ruff', plume, [-3, 23.4, -2.7], [3, 25.2, 2.9], { light: 0.14 }),
          cube('neck', 'skin', [-1.3, 24, -1.2], [1.3, 25.8, 1.3], { light: -0.12 }),
        ],
      },
      {
        name: 'head', parent: 'body', origin: [0, 25, 0.2],
        cubes: [
          cube('skull', 'skin', [-2.5, 25.1, -2.7], [2.5, 31, 2.7], { decal: (p) => p.face === 'north' && drawing(HARPY_FACE, HARPY_LEGEND)(p) }),
          cube('nose', 'skin', [-0.45, 26.9, -3.5], [0.45, 28.3, -2.6], { light: 0.1 }),
          cube('hair', plume, [-2.8, 26, -0.4], [2.8, 31.5, 3.2], { light: -0.1 }),
          cube('crest', plume, [-0.5, 30.6, -2.6], [0.5, 34, 2.4], { light: 0.2 }),
          cube('crest_side', plume, [1, 30.8, -1.6], [1.8, 32.8, 2.8], { light: 0.12 }),
          cube('crest_side', plume, [-1.8, 30.8, -1.6], [-1, 32.8, 2.8], { light: 0.12 }),
          cube('mane', plume, [-2.2, 22.4, 2.6], [2.2, 28, 4], { light: -0.05 }),
        ],
      },
      {
        name: 'tail', parent: 'body', origin: [0, 12.6, 2],
        cubes: [
          cube('tail_middle', plume, [-1.6, 3.6, 1.9], [1.6, 13, 2.8], { light: 0.05 }),
          cube('tail_side', plume, [1.5, 5.2, 2], [3.2, 12.6, 2.7], { light: -0.08 }),
          cube('tail_side', plume, [-3.2, 5.2, 2], [-1.5, 12.6, 2.7], { light: -0.08 }),
        ],
      },
    ],
    right: [
      {
        name: 'wing', parent: 'body', origin: [3.4, 22.6, 0.6],
        cubes: [
          cube('wing_arm', plume, [3, 21.8, -1.6], [14.4, 23.4, 0.4], { light: 0.14 }),
          cube('wing_covert', plume, [3.2, 22, 0.2], [14.2, 23, 4], { light: 0 }),
          cube('wing_secondary', plume, [3.8, 22.2, 3.8], [14, 22.8, 9.4], { light: -0.16 }),
        ],
      },
      {
        name: 'wing_tip', parent: 'wing', origin: [14.2, 22.6, -0.4],
        cubes: [
          cube('tip_arm', plume, [14, 21.95, -1.4], [21, 23.25, 0.3], { light: 0.14 }),
          cube('tip_covert', plume, [14, 22.1, 0.1], [21.4, 22.95, 3.6], { light: 0 }),
          cube('primary_long', plume, [20.8, 22.2, -1], [28, 22.8, 1.8], { light: -0.22 }),
          cube('primary_middle', plume, [18, 22.25, 1.6], [26, 22.75, 4.4], { light: -0.16 }),
          cube('primary_short', plume, [14, 22.3, 3.4], [22.6, 22.7, 8.4], { light: -0.2 }),
        ],
      },
      {
        name: 'leg', parent: 'body', origin: [1.9, 12.4, 0],
        cubes: [
          cube('thigh_plume', plume, [0.2, 7, -2], [3.6, 13, 2.2], { light: -0.05 }),
          cube('shank', 'brass', [1.2, 1.6, -0.7], [2.6, 7.4, 0.7]),
        ],
      },
      { name: 'talon', parent: 'leg', origin: [1.9, 1.8, 0], cubes: talon(1.9, 0.3, 0.4, 1.15) },
    ],
  });
  return flyingUnit('harpy', rig, [82, 0, 8]);
}

const crowEye = ({ face, set, w }) => {
  if (face !== 'east' && face !== 'west') return;
  const x = face === 'east' ? w - 4 : 3;
  for (const [dx, dy] of [[0, 3], [1, 3], [0, 4], [1, 4]]) set(x + dx, dy, 'brass', 1);
  set(face === 'east' ? x + 1 : x, 3, 'dark', 0.1);
};

/** A crow as big as a man is wide: its body lies along Z, so it hardly leans to fly. */
export function crow() {
  const plume = 'crowPlume';
  const rig = flyer({
    lean: -8,
    middle: [
      {
        name: 'body', parent: 'root', origin: [0, 10, 0],
        cubes: [
          cube('trunk', plume, [-3.4, 6.6, -6], [3.4, 13, 5.6]),
          cube('breast', plume, [-2.8, 5.8, -7.4], [2.8, 11.8, -1], { light: 0.08 }),
          cube('rump', plume, [-2.5, 8, 5], [2.5, 12.4, 9]),
          cube('band', 'cloth', [-2.9, 9.2, -8], [2.9, 14, -6.2]),
        ],
      },
      {
        name: 'head', parent: 'body', origin: [0, 12.4, -6.6],
        cubes: [
          cube('crow_head', plume, [-2.5, 11.2, -12.4], [2.5, 16.2, -6.8], { light: 0.05, decal: crowEye }),
          cube('crow_crown', plume, [-1.8, 15.8, -11.4], [1.8, 16.8, -7], { light: 0.12 }),
          cube('beak_upper', 'blackIron', [-0.9, 12.8, -17], [0.9, 14.3, -12.2], { light: 0.1 }),
          cube('beak_tip', 'blackIron', [-0.55, 12.2, -17.8], [0.55, 13.6, -16.6], { light: 0.05 }),
          cube('beak_lower', 'blackIron', [-0.75, 12, -15.8], [0.75, 12.9, -12.2], { light: -0.05 }),
        ],
      },
      {
        name: 'tail', parent: 'body', origin: [0, 11, 8],
        cubes: [
          cube('tail_middle', plume, [-1.8, 10.6, 8], [1.8, 11.4, 17.6], { light: 0.04 }),
          cube('tail_side', plume, [1.6, 10.4, 8], [3.8, 11.1, 15.8], { light: -0.08 }),
          cube('tail_side', plume, [-3.8, 10.4, 8], [-1.6, 11.1, 15.8], { light: -0.08 }),
        ],
      },
    ],
    right: [
      {
        name: 'wing', parent: 'body', origin: [3.1, 12, -2.4],
        cubes: [
          cube('wing_arm', plume, [2.8, 11.3, -5], [12.6, 12.7, -2.8], { light: 0.16 }),
          cube('wing_covert', plume, [3, 11.5, -3], [12.4, 12.4, 1], { light: 0.03 }),
          cube('wing_secondary', plume, [3.4, 11.7, 0.8], [12.2, 12.2, 6], { light: -0.08 }),
        ],
      },
      {
        name: 'wing_tip', parent: 'wing', origin: [12.4, 12, -3.8],
        cubes: [
          cube('tip_arm', plume, [12.2, 11.4, -4.8], [18.4, 12.6, -2.9], { light: 0.16 }),
          cube('tip_covert', plume, [12.2, 11.55, -3], [19, 12.35, 0.6], { light: 0.03 }),
          cube('primary_long', plume, [18.2, 11.7, -4.4], [25, 12.2, -1.6], { light: -0.1 }),
          cube('primary_middle', plume, [16, 11.75, -1.8], [23.2, 12.15, 1.2], { light: -0.05 }),
          cube('primary_short', plume, [12.2, 11.8, 0.4], [20, 12.1, 5], { light: -0.1 }),
        ],
      },
      {
        name: 'leg', parent: 'body', origin: [1.8, 7, 1.6],
        cubes: [
          cube('thigh_plume', plume, [0.6, 4, 0.2], [3, 7.6, 3], { light: -0.05 }),
          cube('shank', 'blackIron', [1.4, 1, 1.2], [2.2, 4.4, 2]),
        ],
      },
      { name: 'talon', parent: 'leg', origin: [1.8, 1.1, 1.6], cubes: talon(1.8, 0.3, 1.6, 0.8).map((c) => ({ ...c, material: 'blackIron' })) },
    ],
  });
  return flyingUnit('crow', rig, [4, 0, 172]);
}
