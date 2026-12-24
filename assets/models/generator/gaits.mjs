// Clips every biped shares, around the stance of its unit: idle, walk, hit.
import { add, scale } from './math.mjs';
import { bake } from './clips.mjs';
import { seconds, TICKS_PER_SECOND } from './units.mjs';

export const wave = (t, period) => Math.sin((t / period) * 2 * Math.PI);

/** Adds rotations and offsets to bones of a pose. */
export function shifted(pose, changes) {
  const result = { ...pose };
  for (const [bone, { rot = [0, 0, 0], pos = [0, 0, 0] }] of Object.entries(changes)) {
    const base = pose[bone] ?? {};
    result[bone] = { ...base, rot: add(base.rot ?? [0, 0, 0], rot), pos: add(base.pos ?? [0, 0, 0], pos) };
  }
  return result;
}

const moveHands = (pose, offsets) => ({
  ...pose,
  hands: Object.fromEntries(Object.entries(pose.hands).map(([side, hand]) => [
    side, hand.at ? { ...hand, at: add(hand.at, offsets[side]) } : hand,
  ])),
});

/** Breathing: the chest rises, the head looks around a little, the feet do not move. */
export function idle(rig, stance, { ticks, breath, extra = () => ({}) }) {
  const period = seconds(ticks);
  return bake(rig, {
    name: 'idle', ticks, loop: 'loop',
    pose: (t) => {
      const lungs = 0.5 - 0.5 * Math.cos((t / period) * 2 * Math.PI);
      return shifted(moveHands(stance, { right: [0, 0.35 * breath * lungs, 0], left: [0, 0.35 * breath * lungs, 0] }), {
        torso: { rot: [1.2 * breath * lungs, 0, 0] },
        chest: { pos: [0, 0.3 * breath * lungs, 0], rot: [1.5 * breath * lungs, 0, 0] },
        head: { rot: [-1.5 * lungs, 5 * wave(t, period), 0] },
        ...extra(lungs),
      });
    },
  });
}

/** How high the heel is, in degrees, when the foot leaves the ground. */
const PUSH_OFF = 45;

/**
 * Running cycle. During `contact` (a fraction of the cycle) a foot moves back exactly at the unit's speed, so it does
 * not slide on the ground; then it swings forward. `crouch` lowers the hips, `bob` is their vertical amplitude.
 * `armSwing` is the offset of a hand when the foot of its side is in front, reversed half a cycle later; `lift` is how high
 * a foot rises and `footX` how far it stays from the middle. Lengths are in px; `lean`, `twist` and `sway` in degrees.
 */
export function walk(rig, stance, { name = 'walk', ticks, speed, contact, lift, crouch, bob, lean, twist, sway = 0, armSwing, footX, extra = () => ({}) }) {
  const period = seconds(ticks);
  const reach = (speed * contact * period) / 2;
  const foot = (side, phase) => {
    const p = ((phase % 1) + 1) % 1;
    const x = side * footX;
    if (p < contact) {
      const step = p / contact;
      return { at: [x, 0, -reach + 2 * reach * step], heel: PUSH_OFF * Math.max(0, 2 * step - 1) ** 1.5 };
    }
    const q = (p - contact) / (1 - contact);
    return { at: [x, lift * Math.sin(Math.PI * q) ** 1.2, reach - 2 * reach * (q * q * (3 - 2 * q))], heel: PUSH_OFF * Math.max(0, 1 - 1.4 * q) };
  };
  return bake(rig, {
    name, ticks, loop: 'loop',
    pose: (t) => {
      const p = t / period;
      // +1 when the right foot is in front, -1 when the left one is.
      const stride = Math.cos(2 * Math.PI * p);
      const height = -crouch - bob * Math.cos(4 * Math.PI * (p - contact / 2));
      const pose = moveHands(stance, {
        right: scale(armSwing, stride),
        left: scale([-armSwing[0], armSwing[1], armSwing[2]], -stride),
      });
      return {
        ...shifted(pose, {
          hips: { rot: [lean * 0.35, twist * stride, sway * Math.sin(2 * Math.PI * (p - contact / 2) + Math.PI / 2)], pos: [0, height, 0] },
          torso: { rot: [lean * 0.3, -twist * 0.6 * stride, 0] },
          chest: { rot: [lean * 0.35, -twist * 1.2 * stride, 0] },
          head: { rot: [-lean * 0.8, twist * 0.8 * stride, 0] },
          ...extra(p),
        }),
        feet: { right: foot(1, p), left: foot(-1, p + 0.5) },
      };
    },
  });
}

/**
 * Fear: the walk of the unit in a hurry, hands over its head, looking back over one shoulder then the other, trembling.
 * `hands` and `held` replace those of the stance.
 */
export function flee(rig, stance, { gait, hands, held }) {
  return walk(rig, { ...stance, chest: {}, head: {}, hands, held: { ...stance.held, ...held } }, {
    ...gait, name: 'flee', lift: gait.lift * 1.35, bob: gait.bob * 1.6,
    extra: (p) => {
      const tremble = Math.sin(6 * Math.PI * p);
      return {
        ...gait.extra?.(p),
        chest: { rot: [0, 0, 5 * wave(p, 1)] },
        head: { rot: [6, 62 * wave(p, 1), 5 * tremble] },
        hand_right: { rot: [0, 0, 14 * tremble] },
        hand_left: { rot: [0, 0, -14 * tremble] },
      };
    },
  });
}

/** Flinch on Damaged and Frightened: 0.3 s, thrown back, then back to the stance. */
export function hit(rig, stance, { recoil, extra = () => ({}) }) {
  const shock = [0, 0.75, 1, 0.65, 0.35, 0.12, 0];
  return bake(rig, {
    name: 'hit', ticks: 6,
    pose: (t) => {
      const s = shock[Math.round(t * TICKS_PER_SECOND)] * recoil;
      return shifted(moveHands(stance, { right: [0.8 * s, 1 * s, 0.6 * s], left: [-0.8 * s, 1.2 * s, 0.6 * s] }), {
        hips: { pos: [0, -0.5 * s, 1.1 * s], rot: [3 * s, 0, 0] },
        torso: { rot: [5 * s, 0, 0] },
        chest: { rot: [9 * s, 9 * s, -3 * s] },
        head: { rot: [12 * s, -12 * s, 5 * s] },
        ...extra(s),
      });
    },
  });
}
