// The light of a dwelling: a flame in an open cage of brass. It burns, carried or not, and gutters when it dies.
import { bake } from './clips.mjs';
import { cube } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const TURN = Math.PI * 2;

function skeleton() {
  const bars = [[-4.4, -4.4], [3.4, -4.4], [-4.4, 3.4], [3.4, 3.4]];
  return [
    { name: 'root', origin: [0, 0, 0], cubes: [] },
    { name: 'cage', parent: 'root', origin: [0, 0, 0], cubes: [
      cube('foot', 'brass', [-3, 0, -3], [3, 1.4, 3], { light: -0.1 }),
      cube('dish', 'brass', [-5, 1.4, -5], [5, 3, 5]),
      ...bars.map(([x, z], index) => cube(`bar_${index}`, 'brass', [x, 3, z], [x + 1, 13, z + 1])),
      cube('crown', 'brass', [-5, 13, -5], [5, 14.2, 5]),
      cube('cap', 'brass', [-2.6, 14.2, -2.6], [2.6, 16, 2.6], { light: 0.08 }),
      cube('ring', 'brass', [-0.6, 16, -2], [0.6, 19, 2]),
    ] },
    { name: 'flame', parent: 'root', origin: [0, 3, 0], cubes: [
      cube('flame', 'flame', [-2.6, 3, -2.6], [2.6, 9, 2.6]),
    ] },
    { name: 'tongue', parent: 'flame', origin: [0, 7, 0], cubes: [
      cube('tongue', 'flame', [-1.7, 8, -1.7], [1.7, 12.4, 1.7], { light: 0.2 }),
    ] },
  ];
}

/**
 * Two waves, of 2 and 3 cycles per period, so that the loop goes unnoticed. The flame is square: a quarter turn per
 * period brings it back to its start.
 */
function burning(t, period, strength = 1) {
  const a = Math.sin((t / period) * TURN * 2);
  const b = Math.sin((t / period) * TURN * 3 + 1);
  return {
    flame: { rot: [4 * a, (t / period) * 90, 4 * b], scale: strength * (1 + 0.08 * b) },
    tongue: { rot: [9 * b, 0, 9 * a], scale: 1 + 0.16 * a },
  };
}

export function light() {
  const { attackTicks, deathTicks, windupTicks } = unitNumbers('light');
  const bones = skeleton();
  const rig = { bones, byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])) };
  return {
    bones, texture: { size: 128, density: 2 },
    animations: [
      bake(rig, { name: 'burn', ticks: 40, loop: 'loop', pose: (t) => burning(t, seconds(40)) }),
      bake(rig, { name: 'flicker', ticks: attackTicks, keep: [windupTicks], pose: (t) => burning(t, seconds(attackTicks)) }),
      bake(rig, { name: 'hit', ticks: 6, pose: (t) => ({ ...burning(t, seconds(6), 0.6), cage: { rot: [0, 0, 7 * Math.sin((t / seconds(6)) * TURN)] } }) }),
      bake(rig, {
        name: 'death', ticks: deathTicks, loop: 'hold',
        pose: (t) => {
          const gone = Math.min(1, t / seconds(deathTicks * 0.7));
          return burning(t, seconds(deathTicks), Math.max(0.02, 1 - gone));
        },
      }),
    ],
  };
}
