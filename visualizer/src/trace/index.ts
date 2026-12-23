// Random access into a parsed trace: by tick and by unit (docs/visualizer.md §Organisation).
// Built once per loaded file; every query afterwards is a lookup or a binary search.

import type {
    DebugLine,
    HeaderLine,
    ProjectileTuple,
    TickLine,
    Trace,
    TraceEvent,
    UnitStateName,
    UnitTuple,
    UnitTypeInfo,
} from "./types";

export interface StateChange {
    readonly t: number;
    readonly from: UnitStateName;
    readonly to: UnitStateName;
}

export interface Death {
    readonly t: number;
    readonly unitId: number;
    readonly killerId: number | null;
}

/** One event and the tick that emitted it; `order` is its rank in the whole trace. */
export interface TimedEvent {
    readonly t: number;
    readonly order: number;
    readonly event: TraceEvent;
}

/** Binary search in tuples sorted by id (their first element), as every trace writes them. */
function findById<T extends readonly [number, ...unknown[]]>(
    tuples: readonly T[],
    id: number,
): T | undefined {
    let low = 0;
    let high = tuples.length - 1;
    while (low <= high) {
        const middle = (low + high) >>> 1;
        const candidate = tuples[middle];
        if (candidate === undefined) return undefined;
        if (candidate[0] === id) return candidate;
        if (candidate[0] < id) low = middle + 1;
        else high = middle - 1;
    }
    return undefined;
}

export class TraceIndex {
    readonly header: HeaderLine;
    readonly firstTick: number;
    readonly lastTick: number;
    /** Whether the trace has `debug` lines (written with `--debug`). */
    readonly hasDebug: boolean;
    /** Every event of the trace, in emission order. */
    readonly events: readonly TimedEvent[];
    /** The `Died` events, for the markers of the timeline. */
    readonly deaths: readonly Death[];
    /** Every unit id that appears in a tick, sorted. */
    readonly unitIds: readonly number[];

    private readonly ticks: readonly TickLine[];
    private readonly debug: ReadonlyMap<number, DebugLine>;
    private readonly stateChangesByUnit: ReadonlyMap<number, readonly StateChange[]>;

    constructor(readonly trace: Trace) {
        this.header = trace.header;
        this.ticks = trace.ticks;
        this.debug = trace.debug;
        this.hasDebug = trace.debug.size > 0;
        this.firstTick = trace.header.firstTick;
        this.lastTick = this.firstTick + trace.ticks.length - 1;

        const events: TimedEvent[] = [];
        const deaths: Death[] = [];
        const changes = new Map<number, StateChange[]>();
        const ids = new Set<number>();
        for (const line of trace.ticks) {
            for (const unit of line.u) ids.add(unit[0]);
            for (const event of line.e) {
                events.push({ t: line.t, order: events.length, event });
                if (event[0] === "Died")
                    deaths.push({ t: line.t, unitId: event[1], killerId: event[2] });
                if (event[0] === "StateChanged") {
                    const list = changes.get(event[1]) ?? [];
                    list.push({ t: line.t, from: event[2], to: event[3] });
                    changes.set(event[1], list);
                }
            }
        }
        this.events = events;
        this.deaths = deaths;
        this.stateChangesByUnit = changes;
        this.unitIds = [...ids].sort((a, b) => a - b);
    }

    /** Clamps any number to a tick of the trace. */
    clamp(t: number): number {
        return Math.min(this.lastTick, Math.max(this.firstTick, Math.round(t)));
    }

    /** The `tick` line of tick `t`; `t` is clamped to the trace. */
    tick(t: number): TickLine {
        const line = this.ticks[this.clamp(t) - this.firstTick];
        if (line === undefined) throw new RangeError(`no tick ${String(t)}`);
        return line;
    }

    /** The tuple of unit `id` at tick `t`, or `undefined` if it is not (or no longer) there. */
    unitAt(t: number, id: number): UnitTuple | undefined {
        return findById(this.tick(t).u, id);
    }

    /** The tuple of projectile `id` at tick `t`, or `undefined`. */
    projectileAt(t: number, id: number): ProjectileTuple | undefined {
        return findById(this.tick(t).p, id);
    }

    /** The `debug` line of tick `t`, if the trace has one. */
    debugAt(t: number): DebugLine | undefined {
        return this.debug.get(t);
    }

    /** The `StateChanged` events of unit `id`, in order. */
    stateChanges(id: number): readonly StateChange[] {
        return this.stateChangesByUnit.get(id) ?? [];
    }

    /** The type of a unit as the header describes it. */
    unitType(type: string): UnitTypeInfo {
        const info = this.header.unitTypes.get(type);
        if (info === undefined) throw new RangeError(`unit type "${type}" is not in the header`);
        return info;
    }
}
