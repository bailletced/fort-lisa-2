// Footman: open steel helm, mail under a neutral surcoat (tintable), plate limbs; arming sword and heater shield.
import { track } from './math.mjs';
import { bake } from './clips.mjs';
import { cube, inRootSpace } from './rig.mjs';
import { flee, hit, idle, walk } from './gaits.mjs';
import { climb, slung, swim } from './off_ground.mjs';
import { GRIP, human, humanDeath } from './human.mjs';
import { rivets } from './painter.mjs';
import { seconds, unitNumbers } from './units.mjs';

const surcoatCross = ({ face, w, h, set }) => {
  if (face !== 'north') return;
  const c = Math.floor(w / 2);
  for (let y = 2; y < h - 2; y += 1) for (const x of [c - 1, c]) set(x, y, 'cloth', 0.12);
  for (let x = c - 4; x < c + 4; x += 1) for (const y of [4, 5]) set(x, y, 'cloth', 0.12);
};

function sword() {
  const [gx, gy] = GRIP;
  return {
    name: 'sword', parent: 'hand_right', origin: [gx, gy, 0], held: true,
    cubes: [
      cube('grip', 'darkLeather', [gx - 0.45, gy - 0.5, -1.7], [gx + 0.45, gy + 0.5, 1.9]),
      cube('pommel', 'brass', [gx - 0.8, gy - 0.8, 1.8], [gx + 0.8, gy + 0.8, 3.1]),
      cube('guard', 'brass', [gx - 0.55, gy - 2.7, -2.5], [gx + 0.55, gy + 2.7, -1.6]),
      cube('blade', 'steel', [gx - 0.3, gy - 0.95, -14.5], [gx + 0.3, gy + 0.95, -2.4], { light: 0.24 }),
      cube('fuller', 'steel', [gx - 0.4, gy - 0.25, -11], [gx + 0.42, gy + 0.25, -2.4]),
      cube('blade_point', 'steel', [gx - 0.25, gy - 0.6, -15.7], [gx + 0.25, gy + 0.6, -14.5], { light: 0.28 }),
      cube('blade_tip', 'steel', [gx - 0.2, gy - 0.25, -16.6], [gx + 0.2, gy + 0.25, -15.7], { light: 0.3 }),
    ],
  };
}

/** A heater shield in front of the fist: a flat centre and two wings folded back, narrowing to a point. */
function shield() {
  const [gx, gy] = GRIP;
  const board = [
    ['shield_centre', -2, 2, 6.2, -5], ['shield_low', -1.3, 1.3, -5, -7], ['shield_point', -0.6, 0.6, -7, -8.2],
  ].map(([name, x0, x1, top, bottom]) => cube(name, 'cloth', [x0 - gx, gy + bottom, -3], [x1 - gx, gy + top, -2.2]));
  const wing = (sign) => {
    const hinge = [sign * 2 - gx, gy, -3];
    const flap = (name, material, width, top, bottom, front, back) => {
      const [a, b] = [hinge[0], hinge[0] + sign * width];
      return cube(name, material, [Math.min(a, b), gy + bottom, front], [Math.max(a, b), gy + top, back], { origin: hinge, rotation: [0, sign * -16, 0] });
    };
    return [
      flap('shield_wing', 'cloth', 3.2, 6.2, -2.4, -3, -2.2),
      flap('shield_wing_low', 'cloth', 1.9, -2.4, -4.8, -3, -2.2),
      flap('shield_rim', 'steel', 3.5, 6.8, 6, -3.2, -2),
    ];
  };
  return {
    name: 'shield', parent: 'hand_left', origin: [-gx, gy, 0], held: true,
    cubes: [
      ...board,
      ...wing(1),
      ...wing(-1),
      cube('shield_rim_top', 'steel', [-2 - gx, gy + 6, -3.2], [2 - gx, gy + 6.8, -2]),
      cube('shield_cross_pale', 'darkSteel', [-0.6 - gx, gy - 6.6, -3.3], [0.6 - gx, gy + 6, -2.9]),
      cube('shield_cross_bar', 'darkSteel', [-2 - gx, gy + 1.8, -3.3], [2 - gx, gy + 3, -2.9]),
      cube('shield_boss', 'brass', [-1.1 - gx, gy + 1.3, -3.9], [1.1 - gx, gy + 3.5, -3.2], { decal: rivets }),
      cube('shield_strap', 'leather', [-2.4 - gx, gy - 0.6, -2.3], [2.4 - gx, gy + 0.6, -1.5]),
    ],
  };
}

function rig() {
  const dress = {
    head: [
      cube('coif_side', 'mail', [2.4, 24.6, -2.4], [3, 29, 2.9]),
      cube('coif_side', 'mail', [-3, 24.6, -2.4], [-2.4, 29, 2.9]),
      cube('coif_back', 'mail', [-2.9, 24.6, 2.6], [2.9, 29, 3.2]),
      cube('coif_chin', 'mail', [-2.6, 24.5, -3], [2.6, 25.6, -2.2]),
      cube('helm_bowl', 'steel', [-3.2, 29.2, -3.3], [3.2, 31.8, 3.5]),
      cube('helm_crown', 'steel', [-2.4, 31.7, -2.5], [2.4, 32.6, 2.7]),
      cube('helm_ridge', 'steel', [-0.4, 31.6, -3.5], [0.4, 33.1, 3.6], { light: 0.1 }),
      cube('helm_brow', 'brass', [-3.4, 28.8, -3.55], [3.4, 29.6, 0]),
      cube('helm_nasal', 'steel', [-0.35, 27, -3.8], [0.35, 29.2, -3.2], { light: 0.1 }),
      cube('helm_cheek', 'steel', [2.5, 26, -3.2], [3.3, 29, 0.4]),
      cube('helm_cheek', 'steel', [-3.3, 26, -3.2], [-2.5, 29, 0.4]),
      cube('helm_nape', 'steel', [-3.3, 26.9, 0.3], [3.3, 29.3, 3.7]),
    ],
    chest: [
      cube('surcoat', 'cloth', [-3.6, 18.2, -2.75], [3.6, 24.3, 2.75], { decal: surcoatCross }),
      cube('gorget', 'mail', [-2.6, 23.9, -2.4], [2.6, 25, 2.5]),
      cube('shoulder_mail', 'mail', [-4.6, 23.2, -2], [4.6, 24.7, 2]),
    ],
    torso: [
      cube('surcoat_waist', 'cloth', [-3.55, 15.6, -2.35], [3.55, 18.7, 2.35]),
      cube('belt', 'leather', [-3.8, 14.8, -2.6], [3.8, 16, 2.6]),
      cube('buckle', 'brass', [-0.8, 14.7, -2.95], [0.8, 16.1, -2.5]),
    ],
    thigh: [
      cube('surcoat_skirt', 'cloth', [0.05, 8.4, -2.35], [4.05, 14.3, 2.35]),
      cube('mail_skirt', 'mail', [0.15, 7.3, -2.1], [3.95, 8.8, 2.1]),
    ],
    shin: [
      cube('knee', 'steel', [0.3, 5.4, -2.3], [3.7, 7.6, 1.2]),
      cube('greave', 'steel', [0.4, 1.8, -1.95], [3.6, 5.6, 0.6]),
    ],
    upper_arm: [
      cube('pauldron', 'steel', [3.7, 22.1, -2.1], [7.4, 24.9, 2.1], { decal: rivets }),
      cube('pauldron_lame', 'steel', [4.1, 20.7, -1.85], [7.15, 22.3, 1.85]),
    ],
    forearm: [
      cube('elbow', 'steel', [3.85, 17.6, -1.6], [6.9, 19.2, 1.6]),
      cube('vambrace', 'darkSteel', [3.95, 14.4, -1.5], [6.7, 17.3, 1.5]),
    ],
  };
  return human({
    materials: { torso: 'mail', sleeve: 'mail', cuff: 'mail', glove: 'darkSteel', breeches: 'hose', shin: 'darkSteel', boot: 'darkSteel' },
    dress,
    weapons: [sword(), shield()],
  });
}

/**
 * The hero of a dwelling, as a replay shows it (in play, the body of the player does): a footman whose every blow is the
 * same slash, at the timing of its ability.
 */
export function wayfarer() {
  return footman('wayfarer', ['slash_right', 'fire_wave', 'slash_left', 'smash', 'lance_thrust', 'lance_smash']);
}

/** One clip per ability of the unit; without any, its only one is the slash. */
export function footman(unitId = 'footman', abilityIds = []) {
  const blows = abilityIds.length > 0
    ? abilityIds.map((id) => ({ name: id, ...unitNumbers(unitId, id) }))
    : [{ name: 'slash', ...unitNumbers(unitId) }];
  const { deathTicks, speed } = blows[0]; // of the unit: the same in each
  const r = rig();
  const stance = {
    hips: { pos: [0, -0.7, 0], rot: [0, -10, 0] },
    chest: { rot: [-3, -6, 0] },
    head: { rot: [2, 14, 0] },
    feet: { right: { at: [3.1, 0, 2.4] }, left: { at: [-2.6, 0, -2.4] } },
    hands: {
      right: { space: 'chest', at: [6.9, 15.2, -4.6], pole: [0.8, -0.5, 1] },
      left: { space: 'chest', at: [-4.6, 17.4, -5.6], pole: [-1, -0.8, 0.4] },
    },
    held: {
      sword: { space: 'chest', dir: [-0.12, 0.62, -0.78], up: [0, 0.78, 0.62] },
      shield: { space: 'chest', dir: [-0.22, 0.04, -1], up: [0.05, 1, 0] },
    },
  };
  const onItsBack = {
    sword: slung([4.4, 26, 5.4], [-0.5, -0.86, 0], [0.86, -0.5, 0]),
    shield: slung([0, 20, 3.4], [0, 0, 1], [0, 1, 0]),
  };
  const gait = { ticks: 12, speed, contact: 0.3, lift: 3.6, crouch: 1.7, bob: 0.55, lean: -14, twist: 9, armSwing: [0, 0.5, 1.6], footX: 2 };
  return {
    bones: r.bones, texture: { size: 128, density: 2 },
    animations: [
      idle(r, stance, { ticks: 50, breath: 1 }),
      walk(r, stance, gait),
      flee(r, stance, {
        gait,
        hands: {
          right: { space: 'chest', at: [4.6, 30.5, 2.5], pole: [1, 0.3, 0.3] },
          left: { space: 'chest', at: [-4.2, 31, -4.5], pole: [-1, 0.2, 0.1] },
        },
        held: {
          sword: { space: 'chest', dir: [0.5, 0.75, 0.6], up: [0, 0.6, -0.75] },
          shield: { space: 'chest', dir: [-0.15, 0.95, 0.1], up: [0.1, -0.1, 1] },
        },
      }),
      hit(r, stance, { recoil: 1 }),
      humanDeath(r, stance, {
        ticks: deathTicks,
        drop: {
          sword: { point: [15, 0.6, 20], dir: [0.85, 0, 0.5], up: [0.4, 0, -0.9] },
          shield: { point: [-13, 1.2, 14], dir: [-0.12, 1, 0], up: [0.3, 0, 1] },
        },
      }),
      ...blows.map((blow) => slash(r, stance, blow)),
      climb(r, { ticks: 12, held: onItsBack }),
      swim(r, { ticks: 24, held: onItsBack }),
    ],
  };
}

/** Cocked over the right shoulder, cut down across the body, then the arm swings through and comes back. */
function slash(r, stance, { name, windupTicks, attackTicks }) {
  const ready = inRootSpace(r, stance);
  const restYaw = stance.hips.rot[1] + stance.chest.rot[1];
  const [impact, end] = [seconds(windupTicks), seconds(attackTicks)];
  const back = impact * 0.6;
  const from = ready.held.sword;
  const at = track([[0, ready.hands.right.at], [back, [8.2, 25.6, 1.5]], [impact, [1.8, 19.5, -9.6], 'in'], [impact + 0.1, [-4.2, 14.2, -7], 'out'], [end, ready.hands.right.at]]);
  const dir = track([[0, from.dir], [back, [0.25, 0.75, 0.6]], [impact - 0.05, [0.12, 0.75, -0.65], 'in'], [impact, [-0.1, -0.05, -1], 'linear'], [impact + 0.1, [-0.7, -0.6, -0.4], 'out'], [end, from.dir]]);
  const up = track([[0, from.up], [back, [0.1, 0.6, -0.8]], [impact, [0.25, 1, 0]], [impact + 0.1, [0.5, 0.6, -0.6]], [end, from.up]]);
  const shieldAt = track([[0, ready.hands.left.at], [back, [-3.6, 18.6, -7]], [impact, [-7.6, 17.6, -3.4]], [impact + 0.1, [-7.8, 17.2, -2.6]], [end, ready.hands.left.at]]);
  const shieldDir = track([[0, ready.held.shield.dir], [back, [-0.1, 0.05, -1]], [impact, [-0.75, 0.05, -0.7]], [end, ready.held.shield.dir]]);
  const hips = track([[0, stance.hips.pos], [back, [0.3, -0.5, 0.9]], [impact, [-0.4, -1.9, -2.6], 'in'], [impact + 0.1, [-0.4, -2, -2.8]], [end, stance.hips.pos]]);
  const turn = track([[0, [stance.chest.rot[0], restYaw]], [back, [5, -44]], [impact, [-12, 22], 'in'], [impact + 0.1, [-15, 32], 'out'], [end, [stance.chest.rot[0], restYaw]]]);
  const [leftX, , leftZ] = stance.feet.left.at;
  const step = track([[0, leftZ], [back, leftZ], [impact, -6.2], [impact + 0.15, -6.2], [end, leftZ]]);
  const stepUp = track([[0, 0], [back, 0], [(back + impact) / 2, 1.2], [impact, 0], [end - 0.1, 0.6], [end, 0]]);
  return bake(r, {
    name, ticks: attackTicks, keep: [windupTicks],
    pose: (t) => {
      const [pitch, yaw] = turn(t);
      const [leaned, turned] = [pitch - stance.chest.rot[0], yaw - restYaw];
      return {
        hips: { pos: hips(t), rot: [0, stance.hips.rot[1] + turned * 0.35, 0] },
        torso: { rot: [leaned * 0.4, turned * 0.25, 0] },
        chest: { rot: [stance.chest.rot[0] + leaned * 0.6, stance.chest.rot[1] + turned * 0.4, 0] },
        head: { rot: [stance.head.rot[0] - leaned * 0.5, stance.head.rot[1] - turned * 0.85, 0] },
        feet: { right: stance.feet.right, left: { at: [leftX, stepUp(t), step(t)] } },
        hands: {
          right: { at: at(t), pole: stance.hands.right.pole },
          left: { at: shieldAt(t), pole: stance.hands.left.pole },
        },
        held: { sword: { dir: dir(t), up: up(t) }, shield: { dir: shieldDir(t), up: ready.held.shield.up } },
      };
    },
  });
}
