// What a unit looks like (docs/visualizer.md §Unités): a capsule of the PlaceholderRenderer's
// size (docs/architecture.md: 2r × 2r × 1.8, 2.5 high if `large`), red or blue, grey once DEAD.

import type { TraceIndex } from "../trace/index";
import type { BehaviorKind, Team, UnitStateKind, UnitTuple, UnitTypeInfo } from "../trace/types";
import type { Pose } from "./coords";
import { interpolatePose } from "./interpolate";

export const TEAM_COLORS = { red: 0xd23c3c, blue: 0x3c6ed2 } as const;
export const DEAD_COLOR = 0x7c7c7c;

const HEIGHT = 1.8;
const LARGE_HEIGHT = 2.5;

const STATE_LABELS: Readonly<Record<UnitStateKind, string>> = {
    idle: "IDLE",
    moving: "MOVING",
    windup: "WINDUP",
    recover: "RECOVER",
    knocked_back: "KNOCKED BACK",
    dead: "DEAD",
    charging: "CHARGING",
};
/** Labels of moving units, by behavior; `engage` has none and shows MOVING. */
const MOVING_LABELS: Readonly<Partial<Record<BehaviorKind, string>>> = {
    flee: "FLEEING",
    avoid: "AVOIDING",
    advance: "ADVANCING",
};

/** Every text that `unitLabel` may return. */
export const UNIT_LABELS: readonly string[] = [
    ...Object.values(STATE_LABELS),
    ...Object.values(MOVING_LABELS),
];

/** The text above a unit: its behavior if it moves for another reason than to engage, otherwise its state. */
export function unitLabel(unit: Pick<DisplayUnit, "state" | "behavior">): string {
    const reason = unit.state === "moving" ? MOVING_LABELS[unit.behavior] : undefined;
    return reason ?? STATE_LABELS[unit.state];
}

/**
 * A unit as drawn this frame: the fields of its tuple at the current tick that the scene reads,
 * its type from the header, and its interpolated pose.
 */
export interface DisplayUnit {
    readonly id: number;
    readonly team: Team;
    readonly state: UnitStateKind;
    readonly behavior: BehaviorKind;
    readonly hp: number;
    readonly targetId: number | null;
    readonly info: UnitTypeInfo;
    readonly height: number;
    readonly pose: Pose;
}

export function bodyHeight(info: UnitTypeInfo): number {
    return info.tags.includes("large") ? LARGE_HEIGHT : HEIGHT;
}

export function bodyColor(unit: Pick<DisplayUnit, "team" | "state">): number {
    return unit.state === "dead" ? DEAD_COLOR : TEAM_COLORS[unit.team];
}

/** Share of hit points left, clamped to [0, 1] (a corpse may hold a negative `hp`). */
export function hpFraction(hp: number, maxHp: number): number {
    if (maxHp <= 0) return 0;
    return Math.min(1, Math.max(0, hp / maxHp));
}

function poseOf([, , , x, y, z, yaw]: UnitTuple): Pose {
    return { x, y, z, yaw };
}

/** The units of tick `tick`, each moved `fraction` of the way towards its next-tick pose. */
export function displayUnits(index: TraceIndex, tick: number, fraction: number): DisplayUnit[] {
    const hasNext = fraction > 0 && tick < index.lastTick;
    return index.tick(tick).u.map((unit) => {
        const [id, team, type, , , , , state, hp, targetId, , , behavior] = unit;
        const next = hasNext ? index.unitAt(tick + 1, id) : undefined;
        const info = index.unitType(type);
        return {
            id,
            team,
            state,
            behavior,
            hp,
            targetId,
            info,
            height: bodyHeight(info),
            pose: interpolatePose(poseOf(unit), next && poseOf(next), fraction),
        };
    });
}
