// The weapons a player holds: their shape in every look, and the clips of the hand that holds them, one pose per tick.
// A weapon stands on its grip, at the origin: blade towards +Y, leading edge towards +X, flat sides towards ±Z.
import { add, cross, dot, fromAxes, normalize, rotate, scale, sub, track } from './math.mjs';
import { paintAtlas } from './painter.mjs';
import { both, cube } from './rig.mjs';

const TEXTURE = { size: 128, density: 2 };
/** One turn of the fire in 8 frames of 2 ticks: the client plays it by itself, even in a clip of one frame. */
const ANIMATED = { frames: 8, frameTicks: 2 };

const box = (name, material, halfX, [bottom, top], halfZ, extra) => cube(name, material, [-halfX, bottom, -halfZ], [halfX, top, halfZ], extra);
/** A box turned by `degrees` around the Z axis, on its own middle. */
const turned = (name, material, [x, y], [width, height, depth], degrees, extra) => cube(name, material,
  [x - width / 2, y - height / 2, -depth / 2], [x + width / 2, y + height / 2, depth / 2], { origin: [x, y, 0], rotation: [0, 0, degrees], ...extra });

/** Tongues that leave both edges and lick upwards, longer towards the point. */
function flames({ from, to, halfWidth }) {
  const count = 5;
  return Array.from({ length: count }, (_, i) => {
    const y = from + ((to - from) * (i + 0.4)) / count;
    const long = 1.4 + (to - from) * (0.14 + 0.05 * i);
    return both([
      turned(`flame_${i}`, 'blaze', [halfWidth + 0.6, y], [1.7, long, 0.7], -17),
      turned(`flame_tip_${i}`, 'blaze', [halfWidth + 1.9, y + long * 0.52], [0.9, long * 0.6, 0.5], -28, { light: -0.12 }),
    ]);
  }).flat();
}

/** Broken rings around the blade, along which a spark runs. */
function arcs({ from, to, halfWidth }) {
  const ring = (index, y, radius, gaps) => Array.from({ length: 8 }, (_, i) => i).filter((i) => !gaps.includes(i)).map((i) => {
    const long = radius * 0.83;
    return cube(`arc_${index}_${i}`, 'arc', [-long / 2, y - 0.35, radius - 0.35], [long / 2, y + 0.35, radius + 0.35], { origin: [0, y, 0], rotation: [0, i * 45, 0] });
  });
  const span = to - from;
  return [
    ...ring(0, from + span * 0.12, halfWidth + 3.4, [2, 3]),
    ...ring(1, from + span * 0.48, halfWidth + 2.6, [6, 7]),
    ...ring(2, from + span * 0.82, halfWidth + 1.9, [1, 4]),
  ];
}

/** Crystals that grew out of the edges. */
const shards = ({ from, to, halfWidth }) => [0.08, 0.3, 0.55, 0.78].flatMap((share, i) => {
  const y = from + (to - from) * share;
  const long = (5.6 - 0.9 * i) * Math.min(1, (to - from) / 13);
  return both([
    turned(`shard_${i}`, 'ice', [halfWidth + 0.7, y], [1.6, long, 1.1], -30 + 3 * i, { light: 0.1 }),
    turned(`shard_tip_${i}`, 'glint', [halfWidth + 0.7 + long * 0.32, y + long * 0.5], [0.8, long * 0.5, 0.6], -30 + 3 * i),
  ]);
});

/** What changes from one look to the next. `trim` goes around the blade, whose half width is given at any height. */
const LOOKS = {
  bare: { blade: 'steel', core: 'darkSteel', guard: 'darkSteel', gem: 'darkSteel', wake: 'steelWake', trim: () => [] },
  courage: { blade: 'redGold', core: 'blaze', guard: 'brass', gem: 'blaze', wake: 'fireWake', trim: flames, animated: true },
  justice: { blade: 'whiteGold', core: 'arc', guard: 'brass', gem: 'arc', wake: 'arcWake', trim: arcs, animated: true },
  patience: { blade: 'ice', core: 'glint', guard: 'paleSteel', gem: 'glint', wake: 'iceWake', trim: shards },
};
/** Materials that give light, 0 to 15: a blade must be seen in a night without any. */
const SHINING = { blaze: 15, arc: 15, glint: 15, fireWake: 15, arcWake: 15, iceWake: 13, steelWake: 9, redGold: 7, whiteGold: 9, ice: 8 };

/** Degrees between two slabs. */
const FAN_STEP = 10;

/**
 * What a stroke leaves behind the blade: a fan of slabs, ever fainter. In two bands, so that neighbours hardly overlap:
 * a client may let the nearest hide the others.
 */
const fan = (material, { from, to }) => [[from, (from + to) / 2], [(from + to) / 2, to]].flatMap(([bottom, top], band) => {
  const width = ((bottom + top) / 2) * Math.tan((FAN_STEP * Math.PI) / 180);
  return [0, 1, 2, 3, 4].map((i) => cube(`wake_${band}_${i}`, material, [-width, bottom, -0.05], [0, top - (band * i * i) / 5, 0.05], {
    origin: [0, 0, 0], rotation: [0, 0, 3 + FAN_STEP * i], opacity: 0.95 - 0.19 * i, flat: true,
  }));
});
/** Behind a thrust: four streaks along the shaft. */
const streaks = (material, { from, to }) => [0, 90, 45, 135].map((degrees, i) => cube(
  `streak_${i}`, material, [-2.6, from, -0.05], [2.6, to, 0.05], { origin: [0, 0, 0], rotation: [0, degrees, 0], opacity: 0.55, flat: true },
));

function sword({ blade, core, guard, gem, trim }) {
  return [
    turned('pommel', guard, [0, -5.6], [2.6, 2.6, 2.4], 45),
    box('pommel_gem', gem, 0.7, [-6.3, -4.9], 1.5),
    box('grip', 'darkLeather', 0.95, [-4.6, 4.2], 0.85),
    ...[-2.8, -0.2, 2.4].map((y) => box('grip_ring', guard, 1.1, [y, y + 0.6], 1)),
    box('guard', guard, 5.4, [4.3, 5.6], 0.9),
    ...both([turned('quillon', guard, [5.7, 5.9], [1.1, 2.7, 1.4], -24)]),
    turned('guard_boss', guard, [0, 5], [3.4, 3.4, 2.8], 45),
    turned('guard_gem', gem, [0, 5], [1.7, 1.7, 3.3], 45),
    box('ricasso', blade, 1.5, [5.6, 8.6], 0.65, { light: -0.1 }),
    box('blade', blade, 2.1, [8.2, 29.4], 0.42),
    box('ridge', blade, 1.1, [8, 30.6], 0.68, { light: 0.12 }),
    box('fuller', core, 0.42, [8.2, 25], 0.76),
    box('point_base', blade, 1.55, [29.2, 32], 0.4),
    box('point_middle', blade, 0.98, [31.6, 34], 0.36, { light: 0.08 }),
    box('point', blade, 0.45, [33.6, 35.8], 0.3, { light: 0.16 }),
    ...trim({ from: 9, to: 31, halfWidth: 2.1 }),
  ];
}

function lance({ blade, core, guard, gem, trim }) {
  return [
    box('butt', guard, 0.9, [-14, -11], 0.9),
    box('shaft', 'wood', 0.65, [-11.4, 20], 0.65),
    box('grip', 'darkLeather', 0.85, [-3.4, 3.4], 0.85),
    ...[-4, 3.4, 12].map((y) => box('shaft_ring', guard, 0.95, [y, y + 0.7], 0.95)),
    box('socket', guard, 1.15, [17, 21], 1.05),
    ...both([turned('wing', guard, [2.2, 20.6], [1, 4.4, 0.7], -38)]),
    turned('socket_gem', gem, [0, 19.2], [1.3, 1.3, 2.6], 45),
    box('head_base', blade, 1.7, [20.4, 22], 0.5),
    box('head', blade, 2.5, [21.8, 26], 0.42),
    box('head_upper', blade, 1.8, [25.8, 28.4], 0.38, { light: 0.06 }),
    box('head_narrow', blade, 1.1, [28.2, 30.4], 0.34, { light: 0.1 }),
    box('head_point', blade, 0.5, [30.2, 32.6], 0.3, { light: 0.16 }),
    box('ridge', blade, 0.6, [20.8, 30], 0.66, { light: 0.12 }),
    box('fuller', core, 0.3, [21.4, 27.4], 0.76),
    ...trim({ from: 18.5, to: 28, halfWidth: 2.3 }),
  ];
}

/**
 * `gripY`: where the grip is in the item model, so that the whole weapon is within its bounds, −16 to 32. `size`: its
 * scale in the hand, in first and in third person. `icon`: its scale in the hotbar.
 */
const SHAPES = {
  sword: { build: sword, gripY: -8, size: { first: 0.6, third: 0.6 }, icon: 0.46, wakes: ({ wake: material }) => ({ sweep: fan(material, { from: 10, to: 34 }) }) },
  lance: { build: lance, gripY: -1, size: { first: 0.92, third: 1 }, icon: 0.44, wakes: ({ wake: material }) => ({ sweep: fan(material, { from: 19, to: 31 }), thrust: streaks(material, { from: 4, to: 24 }) }) },
};

// ---- Clips. A pose is where the grip is and where the blade points, seen from the eyes: X to the right, Y up, −Z ahead,
// in blocks. `plane` is the axis the stroke turns about: the leading edge is on the side the blade goes to.

const pose = (grip, blade, plane) => ({ grip, blade, plane });
/** `keys`: `[tick, pose, easing]`. `wake`: the one its stroke leaves, `[name, first tick, last tick]`. */
const clip = (ticks, keys, wake) => ({ ticks, keys, wake });

const SWORD_IDLE = pose([0.5, -0.5, -0.82], [-0.2, 0.9, -0.36], [0.5, 0.3, 0.82]);
const LANCE_IDLE = pose([0.52, -0.46, -0.72], [-0.3, 0.56, -0.77], [0.5, 0.55, 0.62]);
const FROM_RIGHT = [-0.35, 0.9, 0.3];
const FROM_LEFT = [-0.3, -0.9, -0.3];
/** Leaning, so that the flat of the blade shows from above. */
const DOWNWARDS = [-0.82, 0.5, 0.2];

/** Lands on tick 8, the windupTicks of its abilities (data/units/wayfarer.yaml): the hand is quick to it, slow after it. */
const overhead = (idle, reach) => clip(16, [
  [0, idle],
  [3, pose([0.42, 0.02, -0.7], [0.1, 0.98, 0.1], [-0.6, 0.2, 0.6])],
  [5, pose([0.3, 0.24, -0.66], [0.06, 0.86, 0.5], DOWNWARDS), 'out'],
  [6, pose([0.28, 0.28, -0.64], [0.05, 0.8, 0.6], DOWNWARDS)],
  [7, pose([0.26, -0.04, -0.8 - reach / 2], [-0.06, 0.8, -0.6], DOWNWARDS), 'in'],
  [8, pose([0.24, -0.4, -0.8 - reach], [-0.34, 0.02, -0.94], DOWNWARDS), 'linear'],
  [9, pose([0.24, -0.48, -0.8 - reach], [-0.36, -0.14, -0.92], DOWNWARDS)],
  [11, pose([0.24, -0.46, -0.8 - reach], [-0.36, -0.1, -0.92], DOWNWARDS)],
  [16, idle],
], ['sweep', 7, 9]);

/** The fire leaves on tick 6, the windupTicks of its ability. */
const casting = (idle, reach) => clip(14, [
  [0, idle],
  [3, pose([0.32, -0.42, -0.62], [0.05, 0.99, -0.02], [0.1, 0.1, 0.98]), 'out'],
  [4, pose([0.34, -0.4, -0.58], [0.1, 0.98, 0.06], [0, 0.2, 0.95])],
  [5, pose([0.3, -0.3, -0.82 - reach / 2], [0, 0.82, -0.57], FROM_RIGHT), 'in'],
  [6, pose([0.2, -0.24, -1.05 - reach], [-0.34, 0.34, -0.88], FROM_RIGHT), 'linear'],
  [9, pose([0.2, -0.25, -1.02 - reach], [-0.34, 0.37, -0.87], FROM_RIGHT)],
  [14, idle],
], ['sweep', 5, 7]);

const CLIPS = {
  sword: {
    idle: clip(1, [[0, SWORD_IDLE]]),
    // From the right to the left, then back: one follows the other.
    slash_right: clip(10, [
      [0, SWORD_IDLE],
      [1, pose([0.54, -0.38, -0.84], [0.16, 0.96, -0.22], [0, 0.4, 0.9])],
      [2, pose([0.56, -0.3, -0.84], [0.42, 0.88, -0.2], [-0.2, 0.6, 0.6]), 'out'],
      [3, pose([0.26, -0.28, -0.88], [0.02, 0.56, -0.83], FROM_RIGHT), 'linear'],
      [4, pose([-0.1, -0.36, -0.84], [-0.84, 0.12, -0.5], FROM_RIGHT), 'linear'],
      [5, pose([-0.24, -0.48, -0.78], [-0.97, -0.2, -0.12], FROM_RIGHT), 'out'],
      [6, pose([-0.24, -0.5, -0.78], [-0.97, -0.24, -0.06], FROM_RIGHT)],
      [10, SWORD_IDLE],
    ], ['sweep', 3, 5]),
    slash_left: clip(10, [
      [0, SWORD_IDLE],
      [1, pose([0.02, -0.34, -0.74], [-0.66, 0.74, -0.06], FROM_LEFT)],
      [2, pose([-0.1, -0.28, -0.7], [-0.86, 0.5, 0.06], FROM_LEFT), 'out'],
      [3, pose([0.2, -0.28, -0.88], [-0.06, 0.56, -0.83], FROM_LEFT), 'linear'],
      [4, pose([0.46, -0.36, -0.84], [0.8, 0.14, -0.55], FROM_LEFT), 'linear'],
      [5, pose([0.5, -0.42, -0.84], [0.96, -0.14, -0.2], FROM_LEFT), 'out'],
      [6, pose([0.5, -0.43, -0.84], [0.97, -0.17, -0.14], FROM_LEFT)],
      [10, SWORD_IDLE],
    ], ['sweep', 3, 5]),
    smash: overhead(SWORD_IDLE, 0),
    cast: casting(SWORD_IDLE, 0),
  },
  lance: {
    idle: clip(1, [[0, LANCE_IDLE]]),
    thrust: clip(10, [
      [0, LANCE_IDLE],
      [2, pose([0.56, -0.36, -0.36], [-0.2, 0.16, -0.96], [0.3, 0.9, 0.2]), 'out'],
      [3, pose([0.52, -0.34, -0.42], [-0.18, 0.12, -0.97], [0.3, 0.9, 0.2])],
      [4, pose([0.3, -0.3, -1.6], [-0.12, 0.1, -0.98], [0.3, 0.9, 0.2]), 'linear'],
      [6, pose([0.3, -0.31, -1.5], [-0.12, 0.11, -0.98], [0.3, 0.9, 0.2])],
      [10, LANCE_IDLE],
    ], ['thrust', 4, 5]),
    smash: overhead(LANCE_IDLE, 0.15),
    cast: casting(LANCE_IDLE, 0.15),
  },
};

/** Where the client puts the middle of a held item, in blocks from the eyes, before its `display` (26.4.1). */
const FIRST_PERSON_HAND = [0.56, -0.52, -0.72];
/** The palm, in blocks from where the client puts an item held by a player it shows: X right, Y ahead, Z up. */
const THIRD_PERSON_PALM = [0, -0.12, 0.09];
const DEGREES = 180 / Math.PI;

/** The `display` that puts the grip at `grip` and turns the weapon along `blade`, from an item placed at `origin`. */
function display({ grip, blade, plane }, origin, size, gripY) {
  const y = normalize(blade);
  const x = normalize(cross(plane, y));
  const m = fromAxes(x, y, cross(x, y));
  const inModel = [0, (gripY - 8) / 16, 0]; // the client turns an item around its middle
  const translation = sub(sub(grip, origin), rotate(m, scale(inModel, size)));
  // The client turns around z, then y, then x.
  const rotation = [Math.atan2(-m[5], m[8]), Math.asin(Math.max(-1, Math.min(1, m[2]))), Math.atan2(-m[1], m[0])];
  const round = (v) => Math.round(v * 1000) / 1000 + 0;
  if (Math.abs(dot(normalize(plane), y)) > 0.97) throw new Error(`the blade points along the axis of its stroke: ${blade}`);
  return { rotation: rotation.map((v) => round(v * DEGREES)), translation: translation.map((v) => round(v * 16)), scale: [size, size, size] };
}

/** The same gesture for who looks on: the arm hangs, its hand turns the weapon as the player sees it turn. */
const inPalm = ({ blade, plane }) => {
  const ahead = ([x, y, z]) => [x, -z, y];
  return { grip: THIRD_PERSON_PALM, blade: ahead(blade), plane: ahead(plane) };
};

function framesOf({ ticks, keys, wake: [wakeName, first, last] = [] }, { size, gripY }) {
  const channel = (name) => track(keys.map(([tick, value, easing]) => [tick, value[name], easing]));
  const [grip, blade, plane] = ['grip', 'blade', 'plane'].map(channel);
  return Array.from({ length: ticks }, (_, tick) => {
    const held = pose(grip(tick), blade(tick), plane(tick));
    return {
      ...(tick >= first && tick <= last && { wake: wakeName }),
      display: {
        firstperson_righthand: display(held, FIRST_PERSON_HAND, size.first, gripY),
        thirdperson_righthand: display(inPalm(held), [0, 0, 0], size.third, gripY),
      },
    };
  });
}

/** Every clip of every shape: per tick, the `display` of the item and the wake of the stroke, if any. */
export const heldClips = () => Object.fromEntries(Object.entries(SHAPES).map(([shape, own]) => [
  shape, Object.fromEntries(Object.entries(CLIPS[shape]).map(([name, one]) => [name, framesOf(one, own)])),
]));

const NEUTRAL = (icon) => ({
  gui: { rotation: [0, 0, -45], translation: [0, 0, 0], scale: [icon, icon, icon] },
  ground: { rotation: [0, 0, -90], translation: [0, 2, 0], scale: [0.4, 0.4, 0.4] },
  fixed: { rotation: [0, 180, -45], translation: [0, 0, 0], scale: [0.5, 0.5, 0.5] },
});

/** The item model of a weapon: its cubes, moved to where an item model has its middle. */
function itemModel(cubes, texture, { gripY, icon }) {
  const shift = [8, gripY, 8];
  const round = (v) => Math.round(v * 1000) / 1000 + 0;
  const elements = cubes.map((c) => {
    const [from, to] = [c.from, c.to].map((corner) => add(corner, shift).map(round));
    if ([...from, ...to].some((v) => v < -16 || v > 32)) throw new Error(`${c.name} is out of the bounds of an item model: ${from} to ${to}`);
    const sides = c.flat ? ['north', 'south'] : Object.keys(c.uv);
    const faces = Object.fromEntries(sides.map((side) => {
      const [u1, v1, u2, v2] = c.uv[side].map((v) => round((v / TEXTURE.size) * 16));
      // Painted once for both sides: the strong end of a wake is on the side of the blade on each.
      return [side, { uv: c.flat && side === 'north' ? [u2, v1, u1, v2] : [u1, v1, u2, v2], texture: '#0' }];
    }));
    const [x, y, z] = c.rotation ?? [0, 0, 0];
    return {
      from, to, faces,
      ...(c.rotation && { rotation: { x, y, z, origin: add(c.origin, shift).map(round) } }),
      ...(SHINING[c.material] && { light_emission: SHINING[c.material] }),
    };
  });
  return { gui_light: 'front', textures: { 0: texture, particle: texture }, elements, display: NEUTRAL(icon) };
}

/** Every weapon in every look: `<shape>/<look>`, its item model, the same with each wake, and its texture. */
export function heldWeapons() {
  return Object.entries(SHAPES).flatMap(([shape, own]) => Object.entries(LOOKS).map(([lookName, look]) => {
    const name = `${shape}/${lookName}`;
    const [body, wakes] = [own.build(look), own.wakes(look)];
    const { image, used } = paintAtlas([...body, ...Object.values(wakes).flat()], { ...TEXTURE, frames: look.animated ? ANIMATED.frames : 1 });
    const texture = `fortlisa:item/held/${name}`;
    return {
      name, image, used,
      animation: look.animated && { animation: { frametime: ANIMATED.frameTicks, interpolate: true } },
      model: itemModel(body, texture, own),
      wakes: Object.fromEntries(Object.entries(wakes).map(([wakeName, cubes]) => [wakeName, itemModel([...body, ...cubes], texture, own)])),
    };
  }));
}
