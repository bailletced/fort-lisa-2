// The event log (docs/visualizer.md §Journal): events of the current and previous ticks,
// filtered by unit and by type, newest first.

import type { TimedEvent } from "../trace/index";
import type { EventName, TraceEvent } from "../trace/types";

export interface EventFilter {
    readonly unitId: number | null;
    readonly type: EventName | null;
}

/** The units an event is about, whatever their role (projectile ids are not units). */
export function eventUnits(event: TraceEvent): readonly number[] {
    switch (event[0]) {
        case "BattleStarted":
        case "MatchEnded":
        case "ProjectileExpired":
            return [];
        case "UnitSpawned":
        case "StateChanged":
        case "Removed":
        case "Interacted":
            return [event[1]];
        case "AttackStarted":
            return event[2] === null ? [event[1]] : [event[1], event[2]];
        case "Damaged":
        case "KnockedBack":
        case "Frightened":
        case "Afflicted":
            return [event[1], event[2]];
        case "ProjectileLaunched":
            return [event[2], event[3]];
        case "Died":
            return event[2] === null ? [event[1]] : [event[1], event[2]];
    }
}

const unit = (id: number): string => `#${String(id)}`;

/** One line of text for an event, with every field of its tuple. */
export function formatEvent(event: TraceEvent): string {
    switch (event[0]) {
        case "BattleStarted":
            return "BattleStarted";
        case "UnitSpawned":
            return `UnitSpawned ${unit(event[1])}`;
        case "StateChanged":
            return `StateChanged ${unit(event[1])} ${event[2]} → ${event[3]}`;
        case "AttackStarted":
            // A hero has no target: it strikes where it looks.
            return event[2] === null
                ? `AttackStarted ${unit(event[1])} ${event[3]}`
                : `AttackStarted ${unit(event[1])} → ${unit(event[2])} ${event[3]}`;
        case "ProjectileLaunched":
            return `ProjectileLaunched p${String(event[1])} ${unit(event[2])} → ${unit(event[3])}`;
        case "ProjectileExpired":
            return `ProjectileExpired p${String(event[1])}`;
        case "Damaged":
            return `Damaged ${unit(event[1])} → ${unit(event[2])} ${String(event[3])} ${event[4]} (hp ${String(event[5])})`;
        case "KnockedBack":
            return `KnockedBack ${unit(event[1])} by ${unit(event[2])} dir (${String(event[3])}, ${String(event[4])}) ${String(event[5])} blocks in ${String(event[6])} ticks`;
        case "Frightened":
            return `Frightened ${unit(event[1])} by ${unit(event[2])} for ${String(event[3])} ticks`;
        case "Interacted":
            return `Interacted ${unit(event[1])} ${event[2]}${event[3] === null ? "" : ` ${event[3]}`}`;
        case "Afflicted":
            return `Afflicted ${unit(event[1])} by ${unit(event[2])} ${event[3]} for ${String(event[4])} ticks`;
        case "Died":
            return `Died ${unit(event[1])}${event[2] === null ? "" : ` killed by ${unit(event[2])}`}`;
        case "Removed":
            return `Removed ${unit(event[1])}`;
        case "MatchEnded":
            return `MatchEnded winner=${event[1] ?? "draw"} reason=${event[2]}`;
    }
}

function matches(entry: TimedEvent, filter: EventFilter): boolean {
    if (filter.type !== null && entry.event[0] !== filter.type) return false;
    return filter.unitId === null || eventUnits(entry.event).includes(filter.unitId);
}

/** Index of the first event after tick `tick` (events are in tick order). */
function endOfTick(events: readonly TimedEvent[], tick: number): number {
    let low = 0;
    let high = events.length;
    while (low < high) {
        const middle = (low + high) >>> 1;
        if ((events[middle]?.t ?? Infinity) <= tick) low = middle + 1;
        else high = middle;
    }
    return low;
}

/** Events of tick `tick` and before that pass `filter`, newest first, at most `limit`. */
export function logEntries(
    events: readonly TimedEvent[],
    tick: number,
    filter: EventFilter,
    limit: number,
): TimedEvent[] {
    const entries: TimedEvent[] = [];
    for (let i = endOfTick(events, tick) - 1; i >= 0 && entries.length < limit; i--) {
        const entry = events[i];
        if (entry !== undefined && matches(entry, filter)) entries.push(entry);
    }
    return entries;
}
