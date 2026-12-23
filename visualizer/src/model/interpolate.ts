// Display interpolation between two ticks: the only thing the visualizer computes
// (docs/visualizer.md). It never changes what a tick shows: at fraction 0 the pose is the trace's.

import type { Point, Pose } from "./coords";

function lerp(a: number, b: number, f: number): number {
    return a + (b - a) * f;
}

/** Interpolates an angle along the shorter arc, so that ±π does not spin a unit around. */
export function lerpAngle(a: number, b: number, f: number): number {
    let delta = (b - a) % (2 * Math.PI);
    if (delta > Math.PI) delta -= 2 * Math.PI;
    if (delta < -Math.PI) delta += 2 * Math.PI;
    return a + delta * f;
}

/** The pose between `from` (current tick) and `to` (next tick, if the thing is still there). */
export function interpolatePose(from: Pose, to: Pose | undefined, fraction: number): Pose {
    if (to === undefined || fraction <= 0) return from;
    return { ...interpolatePoint(from, to, fraction), yaw: lerpAngle(from.yaw, to.yaw, fraction) };
}

/** The point between `from` (current tick) and `to` (next tick, if the thing is still there). */
export function interpolatePoint(from: Point, to: Point | undefined, fraction: number): Point {
    if (to === undefined || fraction <= 0) return from;
    return {
        x: lerp(from.x, to.x, fraction),
        y: lerp(from.y, to.y, fraction),
        z: lerp(from.z, to.z, fraction),
    };
}
