import { describe, expect, it } from "vitest";
import { parseTrace } from "../src/trace/parse";
import { TraceIndex } from "../src/trace/index";
import { MINIMAL_URL, minimalIndex, readText } from "./support";

describe("TraceIndex", () => {
    const index = minimalIndex();
    const trace = parseTrace(readText(MINIMAL_URL));

    it("spans the ticks of the trace", () => {
        expect(index.firstTick).toBe(0);
        expect(index.lastTick).toBe(2);
    });

    it("gives back the tick line of each tick", () => {
        for (const line of trace.ticks) {
            expect(index.tick(line.t)).toEqual(line);
        }
    });

    it("clamps a tick outside the trace to its bounds", () => {
        expect(index.tick(-5).t).toBe(0);
        expect(index.tick(99).t).toBe(2);
        expect(index.clamp(1.4)).toBe(1);
    });

    it("gives back the tuple of each unit at each tick", () => {
        for (const line of trace.ticks) {
            for (const unit of line.u) {
                expect(index.unitAt(line.t, unit[0])).toEqual(unit);
            }
        }
        expect(index.unitAt(2, 2)?.[7]).toBe("dead");
    });

    it("gives nothing for a unit or projectile that is not there", () => {
        expect(index.unitAt(1, 3)).toBeUndefined();
        expect(index.projectileAt(1, 1)).toBeUndefined();
    });

    it("gives back the tuple of a projectile", () => {
        expect(index.projectileAt(2, 1)).toEqual([1, 1, 2, 11.0, 66.2, 20.5]);
    });

    it("lists the StateChanged of a unit in order", () => {
        expect(index.stateChanges(1)).toEqual([{ t: 1, from: "idle", to: "approach" }]);
        expect(index.stateChanges(99)).toEqual([]);
    });

    it("lists the deaths for the timeline markers", () => {
        expect(index.deaths).toEqual([{ t: 2, unitId: 2, killerId: 1 }]);
    });

    it("lists every event with its tick, in emission order", () => {
        expect(index.events.map((e) => [e.t, e.event[0]])).toEqual([
            [0, "UnitSpawned"],
            [0, "UnitSpawned"],
            [1, "BattleStarted"],
            [1, "StateChanged"],
            [1, "StateChanged"],
            [2, "AttackStarted"],
            [2, "ProjectileLaunched"],
            [2, "ProjectileExpired"],
            [2, "Damaged"],
            [2, "KnockedBack"],
            [2, "Died"],
            [2, "Removed"],
            [2, "MatchEnded"],
        ]);
        expect(index.events.map((e) => e.order)).toEqual([...index.events.keys()]);
    });

    it("lists the unit ids", () => {
        expect(index.unitIds).toEqual([1, 2]);
    });

    it("gives the debug line of a tick and knows the trace has some", () => {
        expect(index.hasDebug).toBe(true);
        expect(index.debugAt(1)?.steering).toHaveLength(2);
        expect(index.debugAt(2)).toBeUndefined();
    });

    it("knows a trace without debug line has none", () => {
        const text = readText(MINIMAL_URL)
            .split("\n")
            .filter((line) => !line.startsWith('{"type":"debug"'))
            .join("\n");

        expect(new TraceIndex(parseTrace(text)).hasDebug).toBe(false);
    });

    it("gives the unit type described by the header", () => {
        expect(index.unitType("footman").radius).toBe(0.4);
        expect(() => index.unitType("dragon")).toThrow(RangeError);
    });
});
