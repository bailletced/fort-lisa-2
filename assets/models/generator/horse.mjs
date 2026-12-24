// A war horse to be ridden: its bones, how its legs reach the ground, and its gaits. It faces -Z, withers 28 px high.
// The rig of the rider is a biped whose hips hang from the `barrel`; `mountRider` places the horse first.
import { add, fromEuler, multiply, rotate, sub } from './math.mjs';
import { cube, mirrored } from './rig.mjs';

const LEGS = {
  fore: { shoulder: [4, 20, -9], hinge: [4, 11.5, -9], fetlock: [4, 3, -9], parent: 'barrel', pole: [0, 0, -1], hingeSign: -1 },
  hind: { shoulder: [4.2, 20, 12], hinge: [4.2, 11.5, 12], fetlock: [4.2, 3, 12], parent: 'croup', pole: [0, 0, 1], hingeSign: 1 },
};
const SIDES = { right: 1, left: -1 };
const HOOVES = Object.keys(LEGS).flatMap((end) => Object.keys(SIDES).map((side) => `${end}_${side}`));
const both = (cubes) => [...cubes, ...mirrored(cubes)];

const legCubes = {
  fore: {
    upper: [
      cube('fore_arm', 'horseCoat', [2, 13, -11.6], [6.1, 21.6, -6.6]),
      cube('fore_gaskin', 'horseCoat', [2.4, 10.8, -10.8], [5.6, 14, -7.4]),
    ],
    lower: [
      cube('fore_knee', 'horseCoat', [2.5, 10, -10.6], [5.5, 13, -7.6], { light: 0.05 }),
      cube('fore_cannon', 'horseCoat', [2.9, 3, -10.1], [5.1, 10.6, -8]),
      cube('fore_guard', 'blackIron', [2.6, 5, -10.7], [5.4, 10, -9.8]),
    ],
  },
  hind: {
    upper: [
      cube('hind_thigh', 'horseCoat', [1.8, 14, 8], [6.5, 23, 15.4]),
      cube('hind_gaskin', 'horseCoat', [2.3, 10.8, 9.6], [6, 15, 14.2]),
    ],
    lower: [
      cube('hind_hock', 'horseCoat', [2.7, 9.8, 10.6], [5.7, 13, 14], { light: 0.05 }),
      cube('hind_cannon', 'horseCoat', [3.1, 3, 11], [5.3, 10.4, 13.2]),
    ],
  },
};

function legBones(end) {
  const { shoulder, hinge, fetlock, parent } = LEGS[end];
  const [x, , z] = fetlock;
  const hoof = [
    cube('feather', 'mane', [x - 1.7, 1.6, z - 1.5], [x + 1.7, 5, z + 2]),
    cube('hoof', 'blackIron', [x - 1.6, 0, z - 2.4], [x + 1.6, 2, z + 1.4], { light: -0.1 }),
  ];
  return Object.entries(SIDES).flatMap(([side, sign]) => {
    const at = (p) => [sign * p[0], p[1], p[2]];
    const own = (cubes) => (sign > 0 ? cubes : mirrored(cubes));
    return [
      { name: `${end}_upper_${side}`, parent, origin: at(shoulder), cubes: own(legCubes[end].upper) },
      { name: `${end}_lower_${side}`, parent: `${end}_upper_${side}`, origin: at(hinge), cubes: own(legCubes[end].lower) },
      { name: `${end}_hoof_${side}`, parent: `${end}_lower_${side}`, origin: at(fetlock), cubes: own(hoof) },
    ];
  });
}

/** The bones of the horse, `root` excluded, parents first. */
export function horseBones() {
  return [
    {
      name: 'barrel', parent: 'root', origin: [0, 20, 8],
      cubes: [
        cube('ribs', 'horseCoat', [-5.4, 16.6, -9], [5.4, 27.6, 7]),
        cube('breast', 'horseCoat', [-4.9, 16.2, -13], [4.9, 26.6, -8.6]),
        cube('breast_muscle', 'horseCoat', [-3.9, 17, -14], [3.9, 23, -12.6], { light: 0.05 }),
        cube('withers', 'horseCoat', [-2.6, 27, -9.5], [2.6, 29, -3]),
        cube('peytral', 'blackIron', [-5.3, 21.4, -14.4], [5.3, 24.2, -12.4]),
        cube('peytral_boss', 'paleSteel', [-1.2, 21.2, -15], [1.2, 24, -14.2]),
        cube('peytral_side', 'blackIron', [5, 21.8, -12.6], [5.8, 23.8, -5]),
        cube('peytral_side', 'blackIron', [-5.8, 21.8, -12.6], [-5, 23.8, -5]),
        cube('saddle_cloth', 'shroud', [-6, 19, -5.4], [6, 28.2, 5.4]),
        cube('saddle_trim', 'cloth', [-6.15, 17.8, -5.5], [6.15, 19.3, 5.5]),
        cube('girth', 'darkLeather', [-5.6, 16.2, -2], [5.6, 18, 1]),
        cube('saddle', 'darkLeather', [-3.6, 27.8, -4.4], [3.6, 29.6, 5]),
        cube('saddle_pommel', 'blackIron', [-1.6, 29, -5.2], [1.6, 31.6, -3.8]),
        cube('saddle_cantle', 'blackIron', [-3.8, 29, 4.2], [3.8, 32, 5.4]),
      ],
    },
    {
      name: 'croup', parent: 'barrel', origin: [0, 23, 6],
      cubes: [
        cube('loin', 'horseCoat', [-5.2, 17.2, 5.5], [5.2, 27.4, 10]),
        cube('rump', 'horseCoat', [-5.6, 17.4, 8.4], [5.6, 28, 16]),
        cube('rump_end', 'horseCoat', [-4, 19, 15.6], [4, 26.6, 17.2]),
        cube('crupper', 'shroud', [-6, 20.6, 7], [6, 28.5, 14.4]),
        cube('crupper_trim', 'cloth', [-6.15, 19.4, 6.9], [6.15, 20.9, 14.5]),
      ],
    },
    {
      name: 'neck', parent: 'barrel', origin: [0, 24, -10],
      cubes: [
        cube('neck_base', 'horseCoat', [-3.3, 21.6, -14.2], [3.3, 32, -5.8]),
        cube('neck_top', 'horseCoat', [-2.6, 31, -13.6], [2.6, 40, -7.4]),
        ...[0, 1, 2].map((i) => cube('neck_plate', 'blackIron', [-3 + i * 0.25, 27 + i * 4.2, -7.6 - i * 0.3], [3 - i * 0.25, 30.6 + i * 4.2, -5.2 - i * 0.7])),
      ],
    },
    {
      name: 'mane', parent: 'neck', origin: [0, 36, -6],
      cubes: [
        cube('mane_crest', 'mane', [-0.8, 27, -5.8], [0.8, 41, -3.6]),
        cube('mane_lock', 'mane', [-3.9, 25, -9.6], [-2.5, 38, -5.4]),
        cube('mane_lock_long', 'mane', [-4.1, 21.6, -8.4], [-3, 27, -5.8]),
      ],
    },
    {
      name: 'horse_head', parent: 'neck', origin: [0, 38, -10.5],
      cubes: [
        cube('horse_skull', 'horseCoat', [-2.7, 34.8, -15.4], [2.7, 41, -7.6]),
        cube('horse_muzzle', 'horseCoat', [-2.1, 35.4, -21.4], [2.1, 39.8, -15]),
        cube('horse_nose', 'horseCoat', [-2.3, 35.2, -23.6], [2.3, 39, -21], { light: 0.06 }),
        cube('chanfron', 'blackIron', [-1.9, 39.6, -22], [1.9, 40.5, -14.6]),
        cube('chanfron_brow', 'blackIron', [-3, 38.4, -15.9], [3, 41.8, -12.4]),
        cube('chanfron_ridge', 'paleSteel', [-0.4, 40.4, -21], [0.4, 42.6, -11.6]),
        ...both([
          cube('horse_eye', 'glint', [2.6, 37.4, -14.9], [3.15, 38.4, -13.4]),
          cube('horse_ear', 'horseCoat', [1, 41, -10.4], [2.3, 44.2, -9]),
          cube('horse_nostril', 'glint', [0.8, 37.4, -23.75], [1.5, 38, -23.5], { light: -0.3 }),
        ]),
        cube('forelock', 'mane', [-1.2, 41, -12], [1.2, 43, -7]),
      ],
    },
    {
      name: 'horse_jaw', parent: 'horse_head', origin: [0, 36, -10],
      cubes: [
        cube('horse_jaw', 'horseCoat', [-1.9, 33.2, -22], [1.9, 35.5, -9], { light: -0.05 }),
        cube('horse_teeth', 'bone', [-1.6, 35.3, -21.8], [1.6, 35.9, -18.6]),
      ],
    },
    {
      name: 'tail', parent: 'croup', origin: [0, 26.4, 16.6],
      cubes: [cube('tail', 'mane', [-1.5, 16.6, 15.4], [1.5, 27.4, 18])],
    },
    {
      name: 'tail_tip', parent: 'tail', origin: [0, 17.4, 16.7],
      cubes: [cube('tail_brush', 'mane', [-2, 8, 14.9], [2, 18.4, 18.5]), cube('tail_end', 'mane', [-1.2, 4, 15.6], [1.2, 8.6, 17.8])],
    },
    ...legBones('fore'),
    ...legBones('hind'),
  ];
}

/**
 * Places the horse of a pose, before its rider: `barrel`, `neck`… as free bones, and `hooves.<fore|hind>_<side>` as
 * `{ at, tilt, space }`: the sole under the fetlock in the space of a bone (default `root`), its toe down by `tilt`.
 */
export function mountRider(solver) {
  for (const name of ['root', 'barrel', 'croup', 'neck', 'mane', 'horse_head', 'horse_jaw', 'tail', 'tail_tip']) solver.placeFree(name);
  for (const key of HOOVES) {
    const [end, side] = key.split('_');
    const { fetlock, pole, hingeSign, parent } = LEGS[end];
    const { at, tilt = 0, space = 'root' } = solver.pose.hooves[key];
    const tip = [SIDES[side] * fetlock[0], fetlock[1], fetlock[2]];
    // A tipped hoof stands on its toe, which holds the fetlock higher.
    const height = fetlock[1] + 2 * Math.sin((Math.max(0, tilt) * Math.PI) / 180);
    solver.placeLimb([`${end}_upper_${side}`, `${end}_lower_${side}`], {
      tip, target: solver.pointOf(space, add(at, [0, height, 0])), pole: rotate(solver.worlds[parent].rotation, pole), hingeSign,
    });
    solver.placeOriented(`${end}_hoof_${side}`, multiply(solver.worlds[space].rotation, fromEuler([-tilt, 0, 0])));
  }
}

/** The four hooves at rest, each moved by `offsets.<key>`. */
export function standing(offsets = {}) {
  return Object.fromEntries(HOOVES.map((key) => {
    const [end, side] = key.split('_');
    const { fetlock } = LEGS[end];
    return [key, { at: add([SIDES[side] * fetlock[0], 0, fetlock[2]], offsets[key] ?? [0, 0, 0]) }];
  }));
}

/**
 * The hooves at phase `p` of a gait. On the ground, for a fraction `contact` of the cycle, a hoof goes back at exactly
 * `speed` px/s, so it does not slide. `phases` says when each hoof lands; `gather` moves the hind hooves forward and the
 * fore ones back, under the body.
 */
export function gaitHooves(p, { period, speed, contact, lift, phases, gather = 0 }) {
  const reach = (speed * contact * period) / 2;
  const rest = standing();
  return Object.fromEntries(HOOVES.map((key) => {
    const q = (((p - phases[key]) % 1) + 1) % 1;
    const middle = add(rest[key].at, [0, 0, key.startsWith('fore') ? gather : -gather]);
    if (q < contact) {
      const step = q / contact;
      return [key, { at: add(middle, [0, 0, -reach + 2 * reach * step]), tilt: 35 * Math.max(0, 2 * step - 1) ** 2 }];
    }
    const s = (q - contact) / (1 - contact);
    const height = lift * Math.sin(Math.PI * s) ** 1.1;
    return [key, { at: add(middle, [0, height, reach - 2 * reach * (s * s * (3 - 2 * s))]), tilt: 35 + 45 * Math.sin(Math.PI * Math.min(1, s * 1.3)) - 35 * s }];
  }));
}

/** Two hooves in a pose, `weight` of the way from one to the other; both in the same space. */
export const blendHooves = (from, to, weight) => Object.fromEntries(HOOVES.map((key) => {
  const [a, b] = [from[key], to[key]];
  return [key, { at: add(a.at, sub(b.at, a.at).map((v) => v * weight)), tilt: (a.tilt ?? 0) + ((b.tilt ?? 0) - (a.tilt ?? 0)) * weight, space: b.space }];
}));
