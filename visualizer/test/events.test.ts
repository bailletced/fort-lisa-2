import { describe, expect, it } from "vitest";
import { eventUnits, formatEvent, logEntries } from "../src/model/events";
import type { TraceEvent } from "../src/trace/types";
import { minimalIndex } from "./support";

const { events } = minimalIndex();
const all = { unitId: null, type: null };

describe("event log", () => {
    it("lists the events of the current and previous ticks, newest first", () => {
        const entries = logEntries(events, 1, all, 100);

        expect(entries.map((e) => [e.t, e.event[0]])).toEqual([
            [1, "StateChanged"],
            [1, "StateChanged"],
            [1, "BattleStarted"],
            [0, "UnitSpawned"],
            [0, "UnitSpawned"],
        ]);
    });

    it("filters by type", () => {
        const entries = logEntries(events, 2, { unitId: null, type: "Died" }, 100);

        expect(entries.map((e) => e.event)).toEqual([["Died", 2, 1]]);
    });

    it("filters by unit, whatever its role in the event", () => {
        const entries = logEntries(events, 2, { unitId: 2, type: null }, 100);

        expect(entries.map((e) => e.event[0])).toEqual([
            "Removed",
            "Died",
            "KnockedBack",
            "Damaged",
            "ProjectileLaunched",
            "AttackStarted",
            "StateChanged",
            "UnitSpawned",
        ]);
    });

    it("stops at the limit", () => {
        expect(logEntries(events, 2, all, 3)).toHaveLength(3);
    });

    it("is empty before the first event", () => {
        expect(logEntries(events, -1, all, 10)).toEqual([]);
    });
});

describe("events", () => {
    const cases: [TraceEvent, readonly number[], string][] = [
        [["BattleStarted"], [], "BattleStarted"],
        [["UnitSpawned", 1], [1], "UnitSpawned #1"],
        [["StateChanged", 1, "idle", "moving"], [1], "StateChanged #1 idle → moving"],
        [["AttackStarted", 1, 2, "sword_slash"], [1, 2], "AttackStarted #1 → #2 sword_slash"],
        [["AttackStarted", 1, null, "sweep"], [1], "AttackStarted #1 sweep"],
        [["ProjectileLaunched", 7, 1, 2], [1, 2], "ProjectileLaunched p7 #1 → #2"],
        [["ProjectileExpired", 7], [], "ProjectileExpired p7"],
        [["Damaged", 1, 2, 12.5, "pierce", 7.5], [1, 2], "Damaged #1 → #2 12.5 pierce (hp 7.5)"],
        [
            ["KnockedBack", 2, 1, 1, 0, 3, 8],
            [2, 1],
            "KnockedBack #2 by #1 dir (1, 0) 3 blocks in 8 ticks",
        ],
        [["Frightened", 2, 1, 80], [2, 1], "Frightened #2 by #1 for 80 ticks"],
        [["Interacted", 3, "raise_ruin", "breach"], [3], "Interacted #3 raise_ruin breach"],
        [["Interacted", 3, "take_light", null], [3], "Interacted #3 take_light"],
        [["Afflicted", 2, 1, "marked", 120], [2, 1], "Afflicted #2 by #1 marked for 120 ticks"],
        [["Died", 2, 1], [2, 1], "Died #2 killed by #1"],
        [["Died", 2, null], [2], "Died #2"],
        [["Removed", 2], [2], "Removed #2"],
        [["MatchEnded", null, "timeout"], [], "MatchEnded winner=draw reason=timeout"],
        [["MatchEnded", "red", "elimination"], [], "MatchEnded winner=red reason=elimination"],
    ];

    it.each(cases)("%j concerns units %j and reads %j", (event, units, text) => {
        expect(eventUnits(event)).toEqual(units);
        expect(formatEvent(event)).toBe(text);
    });
});
