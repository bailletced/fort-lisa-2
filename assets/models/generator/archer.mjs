// Archer: green hood and mantle, neutral tunic (tintable), leather bracers; a yew bow as tall as two thirds of the
// archer, whose string really bends, and a quiver over the right shoulder.
import { add, track } from './math.mjs';
import { arrowCubes } from './arrow.mjs';
import { bake } from './clips.mjs';
import { flee, hit, idle, walk } from './gaits.mjs';
import { climb, slung, swim } from './off_ground.mjs';
import { GRIP, human, humanDeath } from './human.mjs';
import { cube, inRootSpace } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

// The bow, from its grip: the string is tied `TIE_Y` above and below it, `BRACE` behind it.
const TIE_Y = 9.7;
const BRACE = 4.2;
const FULL_DRAW = 6.4;
const STRING_LENGTH = Math.hypot(TIE_Y, FULL_DRAW);

function bow() {
  const [x, gy] = [-GRIP[0], GRIP[1]];
  // Two straight pieces per limb follow the curve; `bow_tip`, almost upright, gives a slight recurve.
  const limb = (sign) => {
    const piece = (name, material, y0, z0, angle, length, half) => cube(name, material,
      [x - half, sign > 0 ? gy + y0 : gy - y0 - length, z0 - 0.5], [x + half, sign > 0 ? gy + y0 + length : gy - y0, z0 + 0.5],
      { origin: [x, gy + sign * y0, z0], rotation: [sign * angle, 0, 0], light: 0.08 });
    return [
      piece('bow_limb', 'yew', 1.6, -0.1, 16, 5.1, 0.6),
      piece('bow_limb_outer', 'yew', 6.4, 1.3, 40, 4.2, 0.5),
      piece('bow_tip', 'bone', 9.45, 3.95, 4, 1.7, 0.4),
    ];
  };
  return {
    name: 'bow', parent: 'hand_left', origin: [x, gy, 0], held: true,
    cubes: [
      cube('bow_riser', 'yew', [x - 0.65, gy - 2.2, -0.8], [x + 0.65, gy + 2.2, 0.5], { light: 0.05 }),
      cube('bow_grip', 'darkLeather', [x - 0.8, gy - 1.2, -0.95], [x + 0.8, gy + 1.2, 0.7]),
      ...limb(1),
      ...limb(-1),
    ],
  };
}

/**
 * Half of the string, turning around its tie. At rest the two halves overlap on one line; drawn, they meet at the nock,
 * so that nothing has to stretch.
 */
function bowstring(name, sign) {
  const [x, gy] = [-GRIP[0], GRIP[1]];
  return {
    name, parent: 'bow', origin: [x, gy + sign * TIE_Y, BRACE],
    cubes: [cube('string', 'string', [x - 0.18, sign > 0 ? gy + TIE_Y - STRING_LENGTH : gy - TIE_Y, BRACE - 0.18], [x + 0.18, sign > 0 ? gy + TIE_Y : gy - TIE_Y + STRING_LENGTH, BRACE + 0.18])],
  };
}

function arrowNocked() {
  return { name: 'arrow_nocked', parent: 'hand_right', origin: GRIP, held: true, cubes: arrowCubes(GRIP, -1) };
}

function quiver() {
  const tilt = { origin: [1.4, 19, 3.6], rotation: [0, 0, -24] };
  return {
    name: 'quiver', parent: 'chest', origin: [1.4, 19, 3.6],
    cubes: [
      cube('quiver_body', 'leather', [-0.3, 13.8, 2.6], [3.1, 23.6, 5.2], tilt),
      cube('quiver_rim', 'darkLeather', [-0.5, 23, 2.4], [3.3, 24.2, 5.4], tilt),
      cube('quiver_foot', 'darkLeather', [-0.5, 13.4, 2.4], [3.3, 14.6, 5.4], tilt),
      cube('quiver_arrow', 'feather', [0, 24.2, 3], [0.7, 27, 3.7], tilt),
      cube('quiver_arrow', 'feather', [1.1, 24.2, 3.9], [1.8, 27.6, 4.6], tilt),
      cube('quiver_arrow', 'feather', [2.1, 24.2, 3], [2.8, 26.8, 3.7], tilt),
    ],
  };
}

function rig() {
  const dress = {
    head: [
      cube('hood_top', 'wool', [-3.1, 29.7, -3.2], [3.1, 32, 3.3]),
      cube('hood_peak', 'wool', [-2.2, 31.5, -2.2], [2.2, 32.6, 3.7]),
      cube('hood_side', 'wool', [2.4, 25, -3.1], [3.2, 30.2, 3.3]),
      cube('hood_side', 'wool', [-3.2, 25, -3.1], [-2.4, 30.2, 3.3]),
      cube('hood_back', 'wool', [-3, 25, 2.6], [3, 31, 3.7]),
      cube('hood_tail', 'wool', [-1.3, 27.6, 3.5], [1.3, 31.3, 5]),
      cube('hood_chin', 'wool', [-2.7, 24.6, -3], [2.7, 25.5, -1]),
    ],
    chest: [
      cube('mantle', 'wool', [-4.7, 22.6, -2.9], [4.7, 24.8, 2.9]),
      cube('mantle_collar', 'wool', [-3.1, 24.4, -2.6], [3.1, 25.4, 2.8]),
      cube('mantle_point', 'wool', [-2, 21, -2.95], [2, 22.8, -2.2]),
      cube('strap', 'leather', [-0.7, 17.8, -2.7], [0.7, 23.6, -2.2], { origin: [0, 21, -2.5], rotation: [0, 0, -38] }),
    ],
    torso: [
      cube('belt', 'leather', [-3.6, 14.8, -2.3], [3.6, 16, 2.3]),
      cube('buckle', 'brass', [-0.7, 14.7, -2.6], [0.7, 16.1, -2.2]),
      cube('pouch', 'darkLeather', [2.1, 13.2, -2.9], [4, 15.3, -1.6]),
    ],
    thigh: [cube('tunic_skirt', 'cloth', [0.15, 9, -2.15], [3.85, 14.6, 2.15])],
    shin: [
      cube('boot_leg', 'leather', [0.5, 2, -1.75], [3.5, 5.4, 1.75]),
      cube('boot_cuff', 'darkLeather', [0.35, 4.9, -1.95], [3.65, 6, 1.95]),
    ],
    upper_arm: [cube('mantle_shoulder', 'wool', [3.8, 21.9, -1.9], [7, 24.7, 1.9])],
    forearm: [
      cube('bracer', 'leather', [4, 14.3, -1.4], [6.6, 17.2, 1.4]),
      cube('bracer_lace', 'darkLeather', [3.9, 15.5, -1.5], [6.7, 16.1, 1.5]),
    ],
  };
  return human({
    slim: 0.3,
    materials: { torso: 'cloth', sleeve: 'linen', cuff: 'linen', glove: 'skin', breeches: 'hose', shin: 'hose', boot: 'darkLeather' },
    dress,
    weapons: [bow(), bowstring('bowstring', 1), bowstring('bowstring_lower', -1), arrowNocked(), quiver()],
  });
}

export function archer() {
  const { windupTicks, attackTicks, deathTicks, speed } = unitNumbers('archer');
  const r = rig();
  const stance = {
    hips: { pos: [0, -0.6, 0], rot: [0, -16, 0] },
    chest: { rot: [-2, -10, 0] },
    head: { rot: [1, 24, 0] },
    feet: { right: { at: [3, 0, 2.6] }, left: { at: [-2.4, 0, -2.4] } },
    hands: {
      right: { space: 'chest', at: [6.2, 14.6, -4.2], pole: [0.8, -0.5, 1] },
      left: { space: 'chest', at: [-6.4, 15.4, -5], pole: [-1, -0.6, 0.6] },
    },
    held: {
      // Canted, the belly of the bow turned outwards: its curve shows from the front and from the side.
      bow: { space: 'chest', dir: [-0.62, -0.3, -0.72], up: [-0.3, 0.92, -0.2] },
      arrow_nocked: { space: 'chest', dir: [-0.42, -0.3, -0.85], up: [0, 1, 0] },
    },
  };
  // The nocked arrow goes back to the quiver.
  const onItsBack = {
    bow: slung([-1.5, 20, 5.8], [0, 0, 1], [0.5, 0.86, 0]),
    arrow_nocked: { space: 'chest', dir: [0, 0, -1], up: [0, 1, 0], scale: 0 },
  };
  const gait = { ticks: 12, speed, contact: 0.29, lift: 4, crouch: 1.7, bob: 0.6, lean: -13, twist: 9, armSwing: [0, 0.6, 1.6], footX: 1.9 };
  return {
    bones: r.bones, texture: { size: 128, density: 2 },
    animations: [
      idle(r, stance, { ticks: 50, breath: 0.9 }),
      walk(r, stance, gait),
      flee(r, stance, {
        gait,
        hands: {
          right: { space: 'chest', at: [4.2, 30.4, -1.5], pole: [1, 0.3, 0.1] },
          left: { space: 'chest', at: [-5, 31, -1], pole: [-1, 0.3, 0.1] },
        },
        held: {
          bow: { space: 'chest', dir: [-0.5, 0.8, -0.2], up: [-0.3, 0, 1] },
          arrow_nocked: { space: 'chest', dir: [0.4, 0.8, 0.5], up: [0, 0, 1] },
        },
      }),
      hit(r, stance, { recoil: 1.1 }),
      humanDeath(r, stance, {
        ticks: deathTicks,
        drop: {
          bow: { point: [-15, 0.8, 17], dir: [-0.8, 0, -0.6], up: [-0.6, 0, 0.8] },
          arrow_nocked: { point: [15, 0.5, 22], dir: [0.6, 0, -0.8], up: [0, 1, 0] },
        },
      }),
      shoot(r, stance, windupTicks, attackTicks),
      climb(r, { ticks: 14, held: onItsBack }),
      swim(r, { ticks: 24, held: onItsBack }),
    ],
  };
}

/** Nocks, draws to the jaw, lets go: the hand flies back, fetches the next arrow and comes down with it. */
function shoot(r, stance, windupTicks, attackTicks) {
  const ready = inRootSpace(r, stance);
  const restYaw = stance.hips.rot[1] + stance.chest.rot[1];
  const [release, end] = [seconds(windupTicks), seconds(attackTicks)];
  const [raised, drawn, hold] = [0.2, release - 0.15, release - 0.05];
  const BOW = [-2.2, 24.3, -14.4];
  // Nocked with the bow close to the chest, which is then pushed away while the string is pulled.
  const NOCKING = [-1.2, 20.6, -9.4];
  const quiverMouth = [0.6, 27.6, 5.6];
  const bowAt = track([[0, ready.hands.left.at], [raised, NOCKING], [drawn, BOW], [release + 0.1, BOW], [end, ready.hands.left.at]]);
  const bowDir = track([[0, ready.held.bow.dir], [raised, [0, 0, -1]], [release + 0.1, [0, 0, -1]], [end, ready.held.bow.dir]]);
  const bowUp = track([[0, ready.held.bow.up], [raised, [0.12, 1, 0]], [release + 0.1, [0.12, 1, 0]], [end, ready.held.bow.up]]);
  const pull = track([[0, 0], [raised, 0], [drawn, FULL_DRAW], [hold, FULL_DRAW], [release, -0.5, 'linear'], [release + 0.05, 0.3], [release + 0.1, 0], [end, 0]]);
  const onString = (t) => add(bowAt(t), [0.3, 0, BRACE + pull(t)]);
  const handAt = track([
    [0, ready.hands.right.at], [raised, onString(raised)], [hold, onString(hold)],
    [release, [0.6, 24.6, -1.4], 'linear'], [release + 0.1, [3.4, 25.6, 3.4], 'out'], [release + 0.2, quiverMouth], [end, ready.hands.right.at],
  ]);
  // While drawing, the hand follows the string itself: easing between two keys would leave it.
  const drawAt = (t) => (t >= raised && t <= hold ? onString(t) : handAt(t));
  const elbow = track([[0, stance.hands.right.pole], [raised, [1, 0.1, 0.8]], [release, [1, 0.25, 1]], [release + 0.2, [1, 0.6, 0.2]], [end, stance.hands.right.pole]]);
  const arrowDir = track([[0, ready.held.arrow_nocked.dir], [raised, [0, 0, -1]], [release, [0, 0, -1]], [release + 0.2, [-0.2, -0.95, -0.2]], [end, ready.held.arrow_nocked.dir]]);
  const turn = track([[0, restYaw], [raised, -46], [drawn, -64], [release, -64], [release + 0.1, -58], [release + 0.2, -54], [end, restYaw]]);
  const lean = track([[0, 0], [raised, 0], [drawn, 4], [hold, 4], [release, 1], [release + 0.1, 3], [end, 0]]);
  return bake(r, {
    name: 'shoot', ticks: attackTicks, keep: [windupTicks],
    pose: (t) => {
      const turned = turn(t) - restYaw;
      const angle = (Math.atan2(pull(t), TIE_Y) * 180) / Math.PI;
      const flying = t > release - 1e-6 && t < release + 0.2 - 1e-6;
      return {
        hips: { pos: stance.hips.pos, rot: [0, stance.hips.rot[1] + turned * 0.35, 0] },
        torso: { rot: [lean(t) * 0.5, turned * 0.3, 0] },
        chest: { rot: [stance.chest.rot[0] + lean(t) * 0.5, stance.chest.rot[1] + turned * 0.35, 0] },
        head: { rot: [stance.head.rot[0] - lean(t) * 0.6, stance.head.rot[1] - turned * 0.94, 0] },
        feet: stance.feet,
        hands: { left: { at: bowAt(t), pole: [-1, -0.8, 0.2] }, right: { at: drawAt(t), pole: elbow(t) } },
        held: {
          bow: { dir: bowDir(t), up: bowUp(t) },
          arrow_nocked: { dir: arrowDir(t), up: [0, 1, 0], scale: flying ? 0 : 1 },
        },
        bowstring: { rot: [-angle, 0, 0] },
        bowstring_lower: { rot: [angle, 0, 0] },
      };
    },
  });
}
