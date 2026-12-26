// Turns pose functions into Blockbench clips: every tick is solved, then the keyframes a straight line already gives
// are dropped. WSEE plays whole ticks, so what it shows is what was solved, within `TOLERANCE`.
import { lowestPoint, solve, solveGrounded } from './rig.mjs';
import { seconds } from './units.mjs';

const REST = { rotation: [0, 0, 0], position: [0, 0, 0], scale: [1, 1, 1] };
/** How deep a cube may sink into the ground, in px, before the build reports it. */
const GROUND_TOLERANCE = 0.75;
/** Largest error a dropped keyframe may cause: degrees, px, factor. */
const TOLERANCE = { rotation: 0.25, position: 0.02, scale: 0.005 };

/**
 * @param pose (time in seconds) → pose of the solver
 * @param ticks length in ticks; a looping clip must give the same pose at 0 and at its end
 * @param keep ticks whose keyframe is never dropped: the impact or the release
 * @param falling whether the body, not the feet, must stay in contact with the ground
 * @param lift (time in seconds) → px that a falling body still is above the ground
 * @param flying whether there is no ground under it
 * @param tolerance largest error a dropped keyframe may cause, per channel
 */
export function bake(rig, { name, ticks, loop = 'once', keep = [], falling = false, lift = () => 0, flying = false, tolerance = TOLERANCE, pose }) {
  const frames = [];
  const misses = new Set();
  let deepest = { y: 0 };
  for (let tick = 0; tick <= ticks; tick += 1) {
    const time = seconds(tick);
    const solved = falling ? solveGrounded(rig, pose(time), frames[tick - 1], lift(time)) : solve(rig, pose(time), frames[tick - 1]);
    solved.misses.forEach((miss) => misses.add(miss));
    frames.push(solved.locals);
    const lowest = lowestPoint(rig.bones.filter((bone) => !bone.buried), solved);
    if (lowest.y < deepest.y) deepest = { ...lowest, tick };
  }
  if (misses.size > 0) console.warn(`  ${name}: ${[...misses].slice(0, 3).join(', ')}`);
  if (!flying && deepest.y < -GROUND_TOLERANCE) console.warn(`  ${name}: ${deepest.cube} ${(-deepest.y).toFixed(1)} px underground at tick ${deepest.tick}`);
  const bones = {};
  for (const bone of rig.bones) {
    for (const channel of Object.keys(REST)) {
      const values = frames.map((frame) => {
        const value = frame[bone.name][channel];
        return (Array.isArray(value) ? value : [value, value, value]).map((v) => Math.round(v * 100) / 100 + 0);
      });
      const isRest = values.every((v) => v.every((c, i) => Math.abs(c - REST[channel][i]) < tolerance[channel]));
      if (isRest) continue;
      const kept = keyTicks(values, tolerance[channel], keep);
      (bones[bone.name] ??= {})[channel] = kept.map((tick) => [seconds(tick), ...values[tick]]);
    }
  }
  return { name, length: seconds(ticks), loop, bones };
}

/** Ramer-Douglas-Peucker on the ticks: keeps few keyframes, whose linear interpolation stays within `tolerance`. */
function keyTicks(values, tolerance, keep) {
  const last = values.length - 1;
  const kept = new Set([0, last, ...keep]);
  const refine = (from, to) => {
    let [worst, at] = [tolerance, -1];
    for (let tick = from + 1; tick < to; tick += 1) {
      const t = (tick - from) / (to - from);
      const error = Math.max(...values[tick].map((v, i) => Math.abs(v - (values[from][i] + (values[to][i] - values[from][i]) * t))));
      if (error > worst) [worst, at] = [error, tick];
    }
    if (at < 0) return;
    kept.add(at);
    refine(from, at);
    refine(at, to);
  };
  const fixed = [...kept].sort((a, b) => a - b);
  for (let i = 1; i < fixed.length; i += 1) refine(fixed[i - 1], fixed[i]);
  return [...kept].sort((a, b) => a - b);
}
