// Geometry of the debug layers (docs/visualizer.md §Calques), as flat segment lists
// [ax, ay, az, bx, by, bz, …] in engine coordinates. Everything is read from the trace: the
// target is the tuple's `targetId`, the vectors and scores come from the `debug` line.

import type { DebugLine } from "../trace/types";
import type { DisplayUnit } from "./units";

/** Steering vectors are in blocks per tick: scaled by the tick rate, they show one second of motion. */
export const STEERING_SCALE = 20;
const CIRCLE_SEGMENTS = 32;
/** Cosine and sine of each corner of a circle, the first one repeated at the end: drawn for every unit, every frame. */
const CIRCLE_CORNERS = Array.from({ length: CIRCLE_SEGMENTS + 1 }, (_, k) => {
    const angle = (2 * Math.PI * k) / CIRCLE_SEGMENTS;
    return [Math.cos(angle), Math.sin(angle)] as const;
});
/** Circles float a little above the floor so that they are not hidden by it. */
const CIRCLE_LIFT = 0.05;

export type Segments = number[];

function middle(unit: DisplayUnit): [number, number, number] {
    return [unit.pose.x, unit.pose.y + unit.height / 2, unit.pose.z];
}

function alive(unit: DisplayUnit): boolean {
    return unit.state !== "dead";
}

export interface TargetLinks {
    /** Units moving to their target: dotted line. */
    readonly moving: Segments;
    /** Units in `windup`: solid line to their target. */
    readonly windup: Segments;
}

export function targetLinks(units: readonly DisplayUnit[]): TargetLinks {
    const byId = new Map(units.map((unit) => [unit.id, unit]));
    const links: TargetLinks = { moving: [], windup: [] };
    for (const unit of units) {
        const { state, behavior, targetId } = unit;
        if ((state !== "moving" && state !== "windup") || targetId === null) continue;
        if (behavior !== "engage") continue; // it may keep a target while it runs away
        const target = byId.get(targetId);
        if (target === undefined) continue;
        links[state].push(...middle(unit), ...middle(target));
    }
    return links;
}

function circle(out: Segments, x: number, y: number, z: number, radius: number): void {
    CIRCLE_CORNERS.forEach(([cos, sin], k) => {
        const cornerX = x + radius * cos;
        const cornerZ = z + radius * sin;
        if (k > 0) out.push(cornerX, y, cornerZ);
        if (k < CIRCLE_SEGMENTS) out.push(cornerX, y, cornerZ);
    });
}

/**
 * One circle per ability of each living unit, of radius `radius + range`: ranges are edge to
 * edge (docs/engine.md §1), so a target is in range once its edge crosses the circle.
 */
export function rangeCircles(units: readonly DisplayUnit[]): Segments {
    const out: Segments = [];
    for (const unit of units.filter(alive)) {
        for (const ability of unit.info.abilities) {
            const { x, y, z } = unit.pose;
            circle(out, x, y + CIRCLE_LIFT, z, unit.info.radius + ability.range);
        }
    }
    return out;
}

/** The collision circle (radius `r`) of each living unit. */
export function collisionCircles(units: readonly DisplayUnit[]): Segments {
    const out: Segments = [];
    for (const unit of units.filter(alive)) {
        circle(out, unit.pose.x, unit.pose.y + CIRCLE_LIFT, unit.pose.z, unit.info.radius);
    }
    return out;
}

export interface SteeringVectors {
    readonly desired: Segments;
    readonly separation: Segments;
}

/** The desired velocity and the separation of each unit of the `debug` line. */
export function steeringVectors(
    debug: DebugLine | undefined,
    units: readonly DisplayUnit[],
): SteeringVectors {
    const vectors: SteeringVectors = { desired: [], separation: [] };
    if (debug === undefined) return vectors;
    const byId = new Map(units.map((unit) => [unit.id, unit]));
    for (const [id, desiredX, desiredZ, separationX, separationZ] of debug.steering) {
        const unit = byId.get(id);
        if (unit === undefined) continue;
        const { x, z } = unit.pose;
        const y = unit.pose.y + CIRCLE_LIFT * 2;
        vectors.desired.push(
            x,
            y,
            z,
            x + desiredX * STEERING_SCALE,
            y,
            z + desiredZ * STEERING_SCALE,
        );
        vectors.separation.push(
            x,
            y,
            z,
            x + separationX * STEERING_SCALE,
            y,
            z + separationZ * STEERING_SCALE,
        );
    }
    return vectors;
}

interface ScoreLabel {
    readonly x: number;
    readonly y: number;
    readonly z: number;
    readonly text: string;
}

export interface TargetScores {
    /** From each deciding unit to its chosen target. */
    readonly chosen: Segments;
    /** From each deciding unit to its other candidates. */
    readonly others: Segments;
    /** The score of each candidate, above it. */
    readonly labels: readonly ScoreLabel[];
}

/** The three best candidates of each decision of the `debug` line, with their scores. */
export function targetScores(
    debug: DebugLine | undefined,
    units: readonly DisplayUnit[],
): TargetScores {
    const scores = { chosen: [] as Segments, others: [] as Segments, labels: [] as ScoreLabel[] };
    if (debug === undefined) return scores;
    const byId = new Map(units.map((unit) => [unit.id, unit]));
    for (const [id, chosenId, candidates] of debug.decisions) {
        const unit = byId.get(id);
        if (unit === undefined) continue;
        for (const [candidateId, score] of candidates) {
            const candidate = byId.get(candidateId);
            if (candidate === undefined) continue;
            const segments = candidateId === chosenId ? scores.chosen : scores.others;
            segments.push(...middle(unit), ...middle(candidate));
            const [x, y, z] = middle(candidate);
            scores.labels.push({
                x,
                y: y + candidate.height / 2 + 0.9,
                z,
                text: `#${String(id)}: ${String(score)}`,
            });
        }
    }
    return scores;
}
