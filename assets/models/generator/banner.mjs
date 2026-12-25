// The banner of a castle: a standard on a stone plinth, which waves in the wind and topples when it falls.
import { bake } from './clips.mjs';
import { drawing } from './painter.mjs';
import { cube } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const TOP = 76;
const STRIPS = 4;
const STRIP = 9;
const POLE = 1.4;

/** One strip of the cloth, hung after the previous one: a flag bends along its length. */
function strip(index) {
  const x = POLE + index * STRIP;
  const height = 30 - index * 1.5;
  const bottom = TOP - 4 - height;
  const crest = CREST[index - 1];
  return {
    name: `cloth_${index}`, parent: index === 0 ? 'pole' : `cloth_${index - 1}`, origin: [x, TOP - 4 - height / 2, 0],
    cubes: [
      cube(`cloth_${index}`, 'azure', [x, bottom + 3, -0.4], [x + STRIP, TOP - 4, 0.4], { decal: crest && drawn(crest) }),
      cube(`hem_${index}`, 'brass', [x, bottom, -0.5], [x + STRIP, bottom + 3, 0.5]),
    ],
  };
}

/** The other face shows the crest from behind. */
const drawn = (rows) => (region) => {
  const seen = region.face === 'north' ? rows.map((row) => [...row.padEnd(STRIP, '.')].reverse().join('')) : rows;
  drawing(seen, { g: ['brass', 0.8] })(region);
};

/** A tower, half on each of the two middle strips. */
const CREST = [
  ['', '', '', '', '', '', '....g.ggg', '....g.ggg', '....ggggg', '....ggggg', '.....gggg', '.....gggg', '.....gggg',
    '.....gggg', '.....gg..', '.....gg..', '.....gg..', '....ggg..', '....ggg..'],
  ['', '', '', '', '', '', 'ggg.g', 'ggg.g', 'ggggg', 'ggggg', 'gggg', 'gggg', 'gggg', 'gggg', '..gg', '..gg', '..gg',
    '..ggg', '..ggg'],
];

export function banner() {
  const { attackTicks, deathTicks, windupTicks } = unitNumbers('banner');
  const bones = [
    { name: 'root', origin: [0, 0, 0], cubes: [] },
    {
      name: 'plinth', parent: 'root', origin: [0, 0, 0],
      cubes: [
        cube('step', 'steel', [-18, 0, -18], [18, 5, 18], { light: -0.2 }),
        cube('block', 'steel', [-12, 5, -12], [12, 13, 12], { light: -0.1 }),
        cube('socket', 'darkSteel', [-4, 13, -4], [4, 17, 4]),
      ],
    },
    {
      name: 'pole', parent: 'root', origin: [0, 15, 0],
      cubes: [
        cube('pole', 'wood', [-POLE, 13, -POLE], [POLE, TOP, POLE]),
        cube('knob', 'brass', [-2.4, TOP, -2.4], [2.4, TOP + 3, 2.4]),
        cube('spike', 'brass', [-1, TOP + 3, -1], [1, TOP + 9, 1], { light: 0.1 }),
      ],
    },
    ...Array.from({ length: STRIPS }, (_, index) => strip(index)),
  ];
  const rig = { bones, byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])) };
  const loop = (name, ticks) => bake(rig, { name, ticks, loop: 'loop', pose: (t) => waving(t, seconds(ticks), 1) });
  return {
    bones, texture: { size: 256, density: 1 },
    animations: [
      loop('wave', 60),
      bake(rig, { name: 'flutter', ticks: attackTicks, keep: [windupTicks], pose: (t) => waving(t, seconds(attackTicks), 1) }),
      bake(rig, {
        name: 'hit', ticks: 6,
        pose: (t) => ({ ...waving(t, seconds(6), 1), pole: { rot: [0, 0, 5 * Math.sin((t / seconds(6)) * Math.PI * 2)] } }),
      }),
      bake(rig, { name: 'death', ticks: deathTicks, loop: 'hold', pose: (t) => toppling(t / seconds(deathTicks)) }),
    ],
  };
}

/** The wave runs along the cloth, wider at its free end. */
function waving(time, period, strength) {
  const pose = {};
  for (let i = 0; i < STRIPS; i += 1) {
    const phase = (time / period) * Math.PI * 2 - i * 1.1;
    pose[`cloth_${i}`] = { rot: [0, strength * (6 + i * 3) * Math.sin(phase), 0] };
  }
  return pose;
}

/** It cracks, then falls backwards, faster and faster, onto its plinth. */
function toppling(progress) {
  const fall = Math.max(0, (progress - 0.15) / 0.6);
  const angle = fall >= 1 ? 84 : 84 * fall ** 2.2;
  return { ...waving(progress, 1, 1 - Math.min(1, progress)), pole: { rot: [angle, 0, 0] } };
}
