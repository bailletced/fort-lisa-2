// What a unit looks like (docs/visualizer.md §Unités): a capsule of the PlaceholderRenderer's
// size (docs/architecture.md: 2r × 2r × 1.8, 2.5 high if `large`), red or blue, grey once DEAD.

import type { TraceIndex } from "../trace/index";
import type { UnitStateName, UnitTuple, UnitTypeInfo } from "../trace/types";
import type { Pose } from "./coords";
import { interpolatePose } from "./interpolate";

export const TEAM_COLORS = { red: 0xd23c3c, blue: 0x3c6ed2 } as const;
export const DEAD_COLOR = 0x7c7c7c;

const HEIGHT = 1.8;
const LARGE_HEIGHT = 2.5;

export const STATE_LABELS: Readonly<Record<UnitStateName, string>> = {
    idle: "IDLE",
    approach: "APPROACH",
    windup: "WINDUP",
    recover: "RECOVER",
    knocked_back: "KNOCKED BACK",
    dead: "DEAD",
};

/** A unit as drawn this frame: its tuple at the current tick and its interpolated pose. */
export interface DisplayUnit {
    readonly tuple: UnitTuple;
    readonly id: number;
    readonly radius: number;
    readonly height: number;
    readonly maxHp: number;
    readonly info: UnitTypeInfo;
    readonly pose: Pose;
}

export function bodyHeight(info: UnitTypeInfo): number {
    return info.tags.includes("large") ? LARGE_HEIGHT : HEIGHT;
}

export function bodyColor(unit: UnitTuple): number {
    return unit[7] === "dead" ? DEAD_COLOR : TEAM_COLORS[unit[1]];
}

/** Share of hit points left, in [0, 1]. */
export function hpFraction(hp: number, maxHp: number): number {
    if (maxHp <= 0) return 0;
    return Math.min(1, Math.max(0, hp / maxHp));
}

function poseOf(unit: UnitTuple): Pose {
    return { x: unit[3], y: unit[4], z: unit[5], yaw: unit[6] };
}

/** The units of tick `tick`, each moved `fraction` of the way towards its next-tick pose. */
export function displayUnits(index: TraceIndex, tick: number, fraction: number): DisplayUnit[] {
    const hasNext = fraction > 0 && tick < index.lastTick;
    return index.tick(tick).u.map((unit) => {
        const next = hasNext ? index.unitAt(tick + 1, unit[0]) : undefined;
        const info = index.unitType(unit[2]);
        return {
            tuple: unit,
            id: unit[0],
            radius: info.radius,
            height: bodyHeight(info),
            maxHp: info.maxHp,
            info,
            pose: interpolatePose(poseOf(unit), next && poseOf(next), fraction),
        };
    });
}
