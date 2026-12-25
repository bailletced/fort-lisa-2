// What a human does off the ground: up a ladder and in the water. Its weapons hang on its back meanwhile.
import { bake } from './clips.mjs';
import { wave } from './gaits.mjs';
import { bentLeg } from './rig.mjs';
import { seconds } from './units.mjs';

const SIDES = [['right', 1], ['left', -1]];
const bySide = (of) => Object.fromEntries(SIDES.map(([side, sign]) => [side, of(sign)]));

/** A weapon carried on the back: where its grip is and where it points, both relative to the chest. */
export const slung = (point, dir, up) => ({ space: 'chest', dir, up, at: { point, space: 'chest', weight: 1 } });

/** One hand and the opposite foot go up while the two others hold; a ladder is half a block in front of the unit. */
export function climb(rig, { ticks, held }) {
  const period = seconds(ticks);
  return bake(rig, {
    name: 'climb', ticks, loop: 'loop',
    pose: (t) => {
      const stride = wave(t, period);
      // Off the rung while it goes up.
      const lifted = (sign) => 1.4 * Math.max(0, sign * Math.cos((t / period) * 2 * Math.PI));
      return {
        hips: { pos: [0.5 * stride, 0.5, -0.6], rot: [-4, 5 * stride, 0] },
        torso: { rot: [-4, 0, 3 * stride] },
        chest: { rot: [-3, -8 * stride, 3 * stride] },
        head: { rot: [16, 5 * stride, 0] },
        feet: bySide((s) => ({ at: [s * 2.4, 5.5 - s * 5.2 * stride, -4 + lifted(-s)], heel: 12 })),
        hands: bySide((s) => ({ at: [s * 4.2, 24.5 + s * 5.5 * stride, -7.4 + lifted(s)], pole: [s, -0.7, 0.5] })),
        held,
      };
    },
  });
}

/** Degrees. */
const LYING = -74;

/** Front crawl: the arms take turns pulling under the body and coming back over the water, and the legs beat. */
export function swim(rig, { ticks, held }) {
  const period = seconds(ticks);
  const legs = (s, t) => {
    const beat = s * wave(t, period / 2);
    return bentLeg([4 + 15 * beat, 0, s * 3, -10 + 8 * beat, -38, 0, 0]);
  };
  return bake(rig, {
    name: 'swim', ticks, loop: 'loop',
    pose: (t) => {
      const roll = wave(t, period);
      return {
        // The engine puts the feet 1.2 blocks under the ground (SWIM_DEPTH): the surface is 17 px above them.
        root: { pos: [0, 10 + 0.5 * wave(t, period / 2), 14], rot: [LYING, 0, 0] },
        hips: { rot: [0, 6 * roll, 0] },
        chest: { rot: [6, 14 * roll, 0] },
        head: { rot: [46, -14 * roll, 0] },
        feet: bySide((s) => legs(s, t)),
        hands: bySide((s) => {
          const turn = (t / period + (s > 0 ? 0 : 0.5)) * 2 * Math.PI;
          return { space: 'chest', at: [s * 5.8, 23.4 + 9.6 * Math.cos(turn), -8.8 * Math.sin(turn)], pole: [s, 0, 0.4] };
        }),
        held,
      };
    },
  });
}
