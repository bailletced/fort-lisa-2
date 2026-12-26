// The beast of a dwelling: gaunt, high in the shoulders, dark as the night around it but for its pale eyes and teeth.
import { bake } from './clips.mjs';
import { track } from './math.mjs';
import { drawing } from './painter.mjs';
import { both, cube, mirrored } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

const TURN = Math.PI * 2;
const EYES = ['........', '........', 'gg....gg', '.gg..gg.', '........'];

/** A leg of three parts, authored on the right side. */
function leg(end, z, top, thick) {
  return [
    { name: `${end}_thigh`, parent: end === 'fore' ? 'chest' : 'rump', origin: [3.6, top, z], cubes: [
      cube(`${end}_thigh`, 'gloom', [2, top - 9, z - thick], [5.6, top + 2, z + thick]),
    ] },
    { name: `${end}_shin`, parent: `${end}_thigh`, origin: [3.6, top - 8, z], cubes: [
      cube(`${end}_shin`, 'gloom', [2.5, 1.5, z - 1.3], [5.1, top - 7, z + 1.3], { light: -0.1 }),
      cube(`${end}_paw`, 'gloom', [2.1, 0, z - 3.4], [5.5, 2, z + 1.6], { light: 0.08 }),
      cube(`${end}_claws`, 'bone', [2.5, 0, z - 4.4], [5.1, 0.9, z - 3.2]),
    ] },
  ];
}

function sided(bones) {
  const rename = (name, side) => (/^(chest|rump)$/.test(name) ? name : `${name}_${side}`);
  return ['right', 'left'].flatMap((side) => bones.map((bone) => ({
    name: rename(bone.name, side), parent: rename(bone.parent, side),
    origin: side === 'right' ? bone.origin : [-bone.origin[0], bone.origin[1], bone.origin[2]],
    cubes: side === 'right' ? bone.cubes : mirrored(bone.cubes),
  })));
}

function skeleton() {
  return [
    { name: 'root', origin: [0, 0, 0], cubes: [] },
    { name: 'rump', parent: 'root', origin: [0, 15, 4], cubes: [
      cube('belly', 'gloom', [-3.6, 11, -4], [3.6, 18, 5], { light: -0.12 }),
      cube('rump', 'gloom', [-4.6, 11.5, 4], [4.6, 19, 13]),
      cube('spine', 'bone', [-0.8, 18.4, -3], [0.8, 19.8, 11], { light: -0.3 }),
    ] },
    { name: 'tail', parent: 'rump', origin: [0, 17.5, 12.5], cubes: [
      cube('tail', 'gloom', [-1.2, 16.4, 12], [1.2, 18.6, 22]),
      cube('tail_tip', 'gloom', [-0.7, 16.8, 22], [0.7, 18, 28], { light: -0.2 }),
    ] },
    { name: 'chest', parent: 'rump', origin: [0, 16, -3], cubes: [
      cube('chest', 'gloom', [-5.4, 10.5, -13], [5.4, 21, -2]),
      cube('hackles', 'gloom', [-3.4, 20.4, -13], [3.4, 24, -1], { light: 0.12 }),
      ...both([cube('hackle', 'bone', [1, 23.4, -9], [2.2, 27, -7.6], { light: -0.2, rotation: [-24, 0, 0], origin: [1.6, 23.4, -8.3] })]),
    ] },
    { name: 'head', parent: 'chest', origin: [0, 19, -12], cubes: [
      cube('neck', 'gloom', [-3, 15.5, -16], [3, 22, -11]),
      cube('skull', 'gloom', [-4, 16.6, -23], [4, 22.6, -15], { light: 0.06, decal: (region) => region.face === 'north' && drawing(EYES, { g: ['glint', 0.95] })(region) }),
      cube('muzzle', 'gloom', [-2.4, 16.6, -30], [2.4, 19.6, -22.5], { light: -0.05 }),
      cube('nose', 'dark', [-1.3, 18.6, -30.8], [1.3, 20, -29.6]),
      ...both([
        cube('ear', 'gloom', [2, 22, -18], [3.8, 27, -16], { rotation: [22, 0, 0], origin: [3, 22, -17] }),
        cube('fang', 'bone', [1.2, 14.4, -29.4], [2.1, 17, -28.4]),
        cube('eye', 'glint', [3.5, 19.6, -22.2], [4.3, 21, -20.4]),
      ]),
    ] },
    { name: 'jaw', parent: 'head', origin: [0, 16.8, -20], cubes: [
      cube('jaw', 'gloom', [-2, 14.6, -28.6], [2, 16.6, -19], { light: -0.15 }),
      cube('mouth', 'mouth', [-1.7, 16.5, -28], [1.7, 16.9, -20]),
      ...both([cube('tooth', 'bone', [0.9, 16.4, -28.2], [1.7, 17.8, -27.4])]),
    ] },
    ...sided([...leg('fore', -9, 16, 2.4), ...leg('hind', 9, 16, 3)]),
  ];
}

/** Every leg, from `angles(end, side)`: the angle at the hip, then the one at the knee. */
const legs = (angles) => Object.fromEntries(['fore', 'hind'].flatMap((end) => ['right', 'left'].flatMap((side) => {
  const [thigh, shin] = angles(end, side);
  return [[`${end}_thigh_${side}`, { rot: [thigh, 0, 0] }], [`${end}_shin_${side}`, { rot: [shin, 0, 0] }]];
})));

/** `thrown` from 0, standing, to 1, thrown back by the blow. */
function recoiling(thrown) {
  return {
    ...lurking(0, 1),
    root: { pos: [0, -1, 4 * thrown], rot: [14 * thrown, 0, 10 * thrown] },
    head: { rot: [30 * thrown, 24 * thrown, 0] },
  };
}

/** Low on its legs, breathing, its head swaying to one side as it breathes in, to the other as it breathes out. */
function lurking(t, period) {
  const breath = Math.sin((t / period) * TURN);
  return {
    root: { pos: [0, -1.4, 0] },
    chest: { rot: [2 + breath, 0, 0] },
    head: { rot: [-8 + 2 * breath, 7 * Math.sin((t / period) * TURN * 0.5) ** 2 * Math.sign(breath || 1), 0] },
    jaw: { rot: [-9 - 4 * breath, 0, 0] },
    tail: { rot: [-26, 10 * breath, 0] },
    ...legs((end) => (end === 'fore' ? [12, -22] : [-10, 20])),
  };
}

/** A gallop: gathered in the air, then stretched, the hind legs pushing half a cycle after the fore legs. */
function galloping(t, period) {
  const phase = (t / period) * TURN;
  return {
    root: { pos: [0, 1.4 + 2.2 * Math.sin(phase), 0], rot: [6 * Math.cos(phase), 0, 0] },
    chest: { rot: [-7 * Math.cos(phase), 0, 0] },
    head: { rot: [6 + 5 * Math.cos(phase), 0, 0] },
    jaw: { rot: [-14, 0, 0] },
    tail: { rot: [-4 + 14 * Math.sin(phase), 0, 0] },
    ...legs((end, side) => {
      const own = phase + (end === 'fore' ? 0 : Math.PI * 0.9) + (side === 'left' ? 0.55 : 0);
      const swing = Math.sin(own);
      const folded = Math.max(0, Math.cos(own));
      return end === 'fore' ? [44 * swing, -58 * folded - 4] : [42 * swing, 52 * folded + 4];
    }),
  };
}

/** It gathers on its hind legs, leaps at the throat with the jaws shut on the very tick of the damage, and lands. */
function biting(windup, end) {
  const lunge = track([[0, 0], [windup * 0.55, -1], [windup, 1.5, 'linear'], [end, 0]]);
  const jaw = track([[0, -9], [windup * 0.6, -46], [windup, -2, 'linear'], [end, -9]]);
  return (t) => {
    const push = lunge(t);
    return {
      root: { pos: [0, -1.4 + 2.4 * Math.max(0, push), -7 * push], rot: [7 * Math.max(0, push), 0, 0] },
      chest: { rot: [2 + 5 * push, 0, 0] },
      head: { rot: [-8 + 12 * push, 0, push > 0 ? 9 * push : 0] },
      jaw: { rot: [jaw(t), 0, 0] },
      tail: { rot: [-26 + 22 * push, 0, 0] },
      ...legs((limb) => (limb === 'fore' ? [12 + 30 * Math.max(0, push), -22] : [-10 - 24 * push, 20 + 8 * push])),
    };
  };
}

/** Thrown on its side, its legs stiffen, then nothing. */
function dying(length) {
  const fall = track([[0, 0], [length * 0.35, 1, 'linear'], [length, 1]]);
  return (t) => {
    const down = fall(t);
    return {
      root: { rot: [0, 0, 88 * down] },
      head: { rot: [-8 + 26 * down, 0, 0] },
      jaw: { rot: [-9 - 22 * down, 0, 0] },
      tail: { rot: [-26 + 20 * down, 0, 0] },
      ...legs((end) => (end === 'fore' ? [12 + 18 * down, -22] : [-10 - 22 * down, 20])),
    };
  };
}

export function hound() {
  const { attackTicks, deathTicks, windupTicks } = unitNumbers('hound');
  const bones = skeleton();
  const rig = { bones, byName: Object.fromEntries(bones.map((bone) => [bone.name, bone])) };
  const recoil = (t) => Math.sin((t / seconds(6)) * Math.PI);
  return {
    bones, texture: { size: 256, density: 2 },
    animations: [
      bake(rig, { name: 'idle', ticks: 40, loop: 'loop', pose: (t) => lurking(t, seconds(40)) }),
      bake(rig, { name: 'run', ticks: 9, loop: 'loop', flying: true, pose: (t) => galloping(t, seconds(9)) }),
      bake(rig, { name: 'bite', ticks: attackTicks, keep: [windupTicks], pose: biting(seconds(windupTicks), seconds(attackTicks)) }),
      bake(rig, {
        name: 'hit', ticks: 6,
        pose: (t) => recoiling(recoil(t)),
      }),
      bake(rig, { name: 'death', ticks: deathTicks, loop: 'hold', falling: true, pose: dying(seconds(deathTicks)) }),
    ],
  };
}
