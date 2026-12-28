// Pikeman: wide kettle hat, breastplate over a quilted gambeson, neutral puffed sleeves and skirt (tintable); a pike
// three blocks long in both hands, with a neutral pennon under its head.
import { track } from './math.mjs';
import { bake } from './clips.mjs';
import { flee, hit, idle, walk } from './gaits.mjs';
import { GRIP, human, humanDeath } from './human.mjs';
import { climb, slung } from './off_ground.mjs';
import { rivets } from './painter.mjs';
import { cube, inRootSpace } from './rig.mjs';
import { seconds, unitNumbers } from './units.mjs';

/** Where the left hand holds the pike, in front of the right one. */
const GUIDE = 7;

function pike() {
  const [gx, gy] = GRIP;
  const shaft = (name, material, half, z0, z1, extra) => cube(name, material, [gx - half, gy - half, z0], [gx + half, gy + half, z1], extra);
  return {
    name: 'pike', parent: 'hand_right', origin: [gx, gy, 0], held: true,
    cubes: [
      shaft('pike_shaft', 'wood', 0.5, -28.5, 12.4, { light: 0.05 }),
      shaft('pike_butt', 'darkSteel', 0.65, 11.6, 13.2),
      shaft('pike_wrap', 'darkLeather', 0.62, -9.5, -4.5),
      shaft('pike_wrap_rear', 'darkLeather', 0.62, -2.4, 2.4),
      shaft('pike_socket', 'darkSteel', 0.72, -29.8, -26.6),
      cube('pike_lug', 'steel', [gx - 0.35, gy - 1.9, -29.9], [gx + 0.35, gy + 1.9, -29.1], { light: 0.1 }),
      cube('pike_blade', 'steel', [gx - 0.35, gy - 1.25, -33], [gx + 0.35, gy + 1.25, -29.6], { light: 0.24 }),
      cube('pike_blade_point', 'steel', [gx - 0.3, gy - 0.7, -34.2], [gx + 0.3, gy + 0.7, -33], { light: 0.28 }),
      cube('pike_tip', 'steel', [gx - 0.2, gy - 0.3, -35], [gx + 0.2, gy + 0.3, -34.2], { light: 0.3 }),
      cube('pennon', 'cloth', [gx - 0.15, gy - 4, -26.4], [gx + 0.15, gy - 0.4, -22.4]),
      cube('pennon_tail', 'cloth', [gx - 0.12, gy - 3, -22.4], [gx + 0.12, gy - 0.5, -19.4]),
    ],
  };
}

function rig() {
  const dress = {
    head: [
      cube('arming_cap', 'gambeson', [2.4, 25.4, -2], [2.95, 29.6, 2.9]),
      cube('arming_cap', 'gambeson', [-2.95, 25.4, -2], [-2.4, 29.6, 2.9]),
      cube('arming_cap_back', 'gambeson', [-2.9, 25.2, 2.5], [2.9, 29.6, 3.1]),
      cube('hat_brim', 'steel', [-4.9, 29.1, -5], [4.9, 29.8, 5.2]),
      cube('hat_bowl', 'steel', [-3.2, 29.7, -3.3], [3.2, 32.2, 3.5]),
      cube('hat_crown', 'steel', [-2.3, 32.1, -2.4], [2.3, 33, 2.6]),
      cube('hat_comb', 'steel', [-0.35, 32, -3], [0.35, 33.6, 3.2], { light: 0.12 }),
      cube('hat_band', 'darkLeather', [-3.35, 29.7, -3.45], [3.35, 30.5, 3.65]),
      cube('chin_strap', 'darkLeather', [2.45, 25.2, -1.7], [3.1, 29.3, -0.9]),
      cube('chin_strap', 'darkLeather', [-3.1, 25.2, -1.7], [-2.45, 29.3, -0.9]),
    ],
    chest: [
      cube('breastplate', 'steel', [-3.7, 18.7, -3.1], [3.7, 23.9, -1.5], { decal: rivets }),
      cube('breastplate_keel', 'steel', [-0.5, 18.9, -3.5], [0.5, 23.4, -3], { light: 0.12 }),
      cube('backplate', 'steel', [-3.7, 18.7, 1.5], [3.7, 23.9, 2.8]),
      cube('plate_strap', 'leather', [2.1, 23.7, -2.6], [3.3, 24.8, 2.6]),
      cube('plate_strap', 'leather', [-3.3, 23.7, -2.6], [-2.1, 24.8, 2.6]),
      cube('collar', 'gambeson', [-2.2, 24, -2], [2.2, 25.4, 2.2]),
    ],
    torso: [
      cube('fauld', 'steel', [-3.75, 16.5, -2.6], [3.75, 18.9, 2.6]),
      cube('belt', 'darkLeather', [-3.7, 14.9, -2.4], [3.7, 16.7, 2.4]),
      cube('buckle', 'brass', [-0.8, 15, -2.75], [0.8, 16.5, -2.3]),
    ],
    thigh: [cube('skirt', 'cloth', [0.05, 8.6, -2.35], [4.05, 14.7, 2.35])],
    shin: [
      cube('boot_leg', 'leather', [0.35, 1.8, -1.8], [3.65, 5.6, 1.8]),
      cube('boot_fold', 'darkLeather', [0.2, 5, -2], [3.8, 6.6, 2]),
    ],
    upper_arm: [
      cube('puffed_sleeve', 'cloth', [3.75, 19.7, -2.1], [7.4, 24.4, 2.1]),
      cube('spaulder', 'steel', [3.7, 23, -2.3], [7.55, 25, 2.3], { decal: rivets }),
    ],
    forearm: [cube('gauntlet', 'leather', [3.95, 13.9, -1.5], [6.7, 16.2, 1.5])],
  };
  return human({
    materials: { torso: 'gambeson', sleeve: 'gambeson', cuff: 'gambeson', glove: 'leather', breeches: 'hose', shin: 'hose', boot: 'darkLeather' },
    dress,
    weapons: [pike()],
  });
}

export function pikeman() {
  const { windupTicks, attackTicks, deathTicks, speed } = unitNumbers('pikeman');
  const r = rig();
  // Side-on, left foot and left hand forward.
  const stance = {
    hips: { pos: [0, -0.8, 0], rot: [0, -16, 0] },
    chest: { rot: [-3, -24, 0] },
    head: { rot: [2, 36, 0] },
    feet: { right: { at: [3.1, 0, 3] }, left: { at: [-2.4, 0, -2.8] } },
    hands: {
      right: { space: 'chest', at: [4.6, 14.2, 0.2], pole: [1, -0.4, 1] },
      left: { onto: 'pike', along: GUIDE, pole: [-0.8, -1, 0.2] },
    },
    held: { pike: { space: 'chest', dir: [-0.6, 0.68, -0.42], up: [0, 0.7, 0.7] } },
  };
  const walkStance = { ...stance, held: { pike: { ...stance.held.pike, dir: [-0.56, 0.36, -0.7] } } };
  const gait = { ticks: 12, speed, contact: 0.32, lift: 3.4, crouch: 1.7, bob: 0.5, lean: -12, twist: 6, armSwing: [0, 0.3, 0.7], footX: 2 };
  return {
    bones: r.bones, texture: { size: 128, density: 2 },
    animations: [
      idle(r, stance, { ticks: 50, breath: 1 }),
      walk(r, walkStance, gait),
      flee(r, stance, {
        gait,
        hands: {
          right: { space: 'chest', at: [6, 29.5, 0.5], pole: [1, -0.2, 0.5] },
          left: { space: 'chest', at: [-3.8, 31.2, -2], pole: [-1, 0.3, 0.1] },
        },
        held: { pike: { space: 'chest', dir: [0.25, 0.35, -0.9], up: [0, 0.9, 0.35] } },
      }),
      hit(r, stance, { recoil: 1 }),
      humanDeath(r, stance, {
        ticks: deathTicks, forward: true,
        drop: { pike: { point: [15, 0.7, -12], dir: [-0.25, 0, -1], up: [1, 0, 0] } },
      }),
      thrust(r, stance, windupTicks, attackTicks),
      climb(r, { ticks: 14, held: { pike: slung([1.5, 21, 4.6], [-0.35, 0.94, 0], [0.94, 0.35, 0]) } }),
    ],
  };
}

/** Levels the pike while drawing it back, then drives it home with the whole body behind it. */
function thrust(r, stance, windupTicks, attackTicks) {
  const ready = inRootSpace(r, stance);
  const restYaw = stance.hips.rot[1] + stance.chest.rot[1];
  const [impact, end] = [seconds(windupTicks), seconds(attackTicks)];
  const back = impact * 0.55;
  const { dir: carried, up: carriedUp } = ready.held.pike;
  const at = track([[0, ready.hands.right.at], [back, [4.2, 16.2, 5.4]], [impact, [2, 18, -6], 'in'], [impact + 0.1, [2, 18, -6.4], 'out'], [end, ready.hands.right.at]]);
  const dir = track([[0, carried], [back, [-0.12, 0.05, -1]], [impact, [-0.04, 0.01, -1]], [impact + 0.1, [-0.04, 0.02, -1]], [end, carried]]);
  const up = track([[0, carriedUp], [back, [0, 1, 0]], [impact + 0.1, [0, 1, 0]], [end, carriedUp]]);
  const along = track([[0, GUIDE], [back, GUIDE], [impact, 5.5], [impact + 0.1, 5.5], [end, GUIDE]]);
  const hips = track([[0, stance.hips.pos], [back, [0, -1, 1.4]], [impact, [0, -2.5, -3.2], 'in'], [impact + 0.1, [0, -2.6, -3.4]], [end, stance.hips.pos]]);
  const turn = track([[0, [stance.chest.rot[0], restYaw]], [back, [4, -62]], [impact, [-17, -26], 'in'], [impact + 0.1, [-18, -24]], [end, [stance.chest.rot[0], restYaw]]]);
  const [leftX, , leftZ] = stance.feet.left.at;
  const step = track([[0, leftZ], [back, leftZ], [impact, -8], [impact + 0.15, -8], [end, leftZ]]);
  const stepUp = track([[0, 0], [back, 0], [(back + impact) / 2, 1.3], [impact, 0], [end - 0.1, 0.6], [end, 0]]);
  return bake(r, {
    name: 'thrust', ticks: attackTicks, keep: [windupTicks],
    pose: (t) => {
      const [pitch, yaw] = turn(t);
      const [leaned, turned] = [pitch - stance.chest.rot[0], yaw - restYaw];
      return {
        hips: { pos: hips(t), rot: [0, stance.hips.rot[1] + turned * 0.35, 0] },
        torso: { rot: [leaned * 0.4, turned * 0.3, 0] },
        chest: { rot: [stance.chest.rot[0] + leaned * 0.6, stance.chest.rot[1] + turned * 0.35, 0] },
        head: { rot: [stance.head.rot[0] - leaned * 0.75, stance.head.rot[1] - turned * 0.9, 0] },
        feet: { right: stance.feet.right, left: { at: [leftX, stepUp(t), step(t)] } },
        hands: { right: { at: at(t), pole: stance.hands.right.pole }, left: { onto: 'pike', along: along(t), pole: stance.hands.left.pole } },
        held: { pike: { dir: dir(t), up: up(t) } },
      };
    },
  });
}
