// Projectiles as drawn this frame (docs/visualizer.md §Projectiles): a sphere and a trail
// through the positions of the previous ticks, all read from the trace.

import type { TraceIndex } from "../trace/index";
import type { ProjectileTuple } from "../trace/types";
import type { Point } from "./coords";
import { interpolatePoint } from "./interpolate";

export const PROJECTILE_RADIUS = 0.15;
/** Ticks of history drawn behind a projectile. */
export const TRAIL_TICKS = 6;

export interface DisplayProjectile {
    readonly id: number;
    readonly position: Point;
    /** The current position, then the positions of this tick and up to `TRAIL_TICKS − 1` before. */
    readonly trail: readonly Point[];
}

function pointOf([, , , x, y, z]: ProjectileTuple): Point {
    return { x, y, z };
}

export function displayProjectiles(
    index: TraceIndex,
    tick: number,
    fraction: number,
): DisplayProjectile[] {
    const hasNext = fraction > 0 && tick < index.lastTick;
    return index.tick(tick).p.map((projectile) => {
        const id = projectile[0];
        const next = hasNext ? index.projectileAt(tick + 1, id) : undefined;
        const position = interpolatePoint(pointOf(projectile), next && pointOf(next), fraction);
        const trail: Point[] = [position];
        for (let back = 0; back <= TRAIL_TICKS - 1 && tick - back >= index.firstTick; back++) {
            const past = index.projectileAt(tick - back, id);
            if (past === undefined) break;
            trail.push(pointOf(past));
        }
        return { id, position, trail };
    });
}
