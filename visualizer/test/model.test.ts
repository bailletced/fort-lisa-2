import { describe, expect, it } from "vitest";
import { cellsOf, heightAt, laddersOf, unwalkableCells } from "../src/model/arena";
import { topViewDistance } from "../src/model/camera";
import { decisionOf, unitFields } from "../src/model/inspector";
import { hashLabel, markerPercent, parseUnitFilter, traceSummary } from "../src/model/labels";
import { LayerState } from "../src/model/layers";
import { displayProjectiles, TRAIL_TICKS } from "../src/model/projectiles";
import {
    bodyColor,
    bodyHeight,
    DEAD_COLOR,
    displayUnits,
    hpFraction,
    TEAM_COLORS,
    unitLabel,
} from "../src/model/units";
import { TraceIndex } from "../src/trace/index";
import { parseTrace } from "../src/trace/parse";
import { defined, minimalIndex, minimalLines, toJsonl } from "./support";

const index = minimalIndex();

/** Values of minimal.jsonl. */
const RED_X_AT_1 = 10.5;
const RED_X_AT_2 = 10.7;
const FOOTMAN_RADIUS = 0.4;
const FOOTMAN_MAX_HP = 120;

describe("debug layers", () => {
    it("are disabled without debug lines, and cannot be switched on", () => {
        const layers = new LayerState(false);
        for (const id of ["steering", "scores"] as const) {
            layers.set(id, true);
            expect(layers.available(id)).toBe(false);
            expect(layers.isOn(id)).toBe(false);
        }
    });

    it("stay off for a trace without debug lines", () => {
        const text = toJsonl(
            minimalLines().filter((line) => (line as { type: string }).type !== "debug"),
        );
        const layers = new LayerState(new TraceIndex(parseTrace(text)).hasDebug);

        layers.set("steering", true);

        expect(layers.isOn("steering")).toBe(false);
    });

    it("can be switched on and off with debug lines", () => {
        const layers = new LayerState(true);

        layers.set("scores", true);
        expect(layers.isOn("scores")).toBe(true);
        layers.set("scores", false);
        expect(layers.isOn("scores")).toBe(false);
    });

    it("leave targeting on and the other layers off at first", () => {
        const layers = new LayerState(false);

        expect(layers.isOn("targeting")).toBe(true);
        expect(layers.available("range")).toBe(true);
        expect(layers.isOn("range")).toBe(false);
    });
});

describe("units", () => {
    it("are red or blue, grey once dead", () => {
        expect(bodyColor({ team: "red", state: "idle" })).toBe(TEAM_COLORS.red);
        expect(bodyColor({ team: "blue", state: "windup" })).toBe(TEAM_COLORS.blue);
        expect(bodyColor({ team: "blue", state: "dead" })).toBe(DEAD_COLOR);
    });

    it("are 1.8 high, 2.5 if large, like the PlaceholderRenderer", () => {
        const footman = index.unitType("footman");
        expect(bodyHeight(footman)).toBe(1.8);
        expect(bodyHeight({ ...footman, tags: ["large"] })).toBe(2.5);
    });

    it("show the share of hit points left, within [0, 1]", () => {
        expect(hpFraction(FOOTMAN_MAX_HP / 2, FOOTMAN_MAX_HP)).toBe(0.5);
        expect(hpFraction(-3, FOOTMAN_MAX_HP)).toBe(0);
        expect(hpFraction(FOOTMAN_MAX_HP + 10, FOOTMAN_MAX_HP)).toBe(1);
        expect(hpFraction(1, 0)).toBe(0);
    });

    it("are labelled by their state, or by why they move", () => {
        expect(unitLabel({ state: "knocked_back", behavior: "flee" })).toBe("KNOCKED BACK");
        expect(unitLabel({ state: "moving", behavior: "engage" })).toBe("MOVING");
        expect(unitLabel({ state: "moving", behavior: "flee" })).toBe("FLEEING");
        expect(unitLabel({ state: "moving", behavior: "avoid" })).toBe("AVOIDING");
        expect(unitLabel({ state: "moving", behavior: "advance" })).toBe("ADVANCING");
    });

    it("carry the fields of their tuple and their type", () => {
        const [red] = displayUnits(index, 1, 0);

        expect(red).toMatchObject({ id: 1, team: "red", state: "moving", hp: 120, targetId: 2 });
        expect(red?.info.radius).toBe(FOOTMAN_RADIUS);
    });

    it("are drawn at their tick's pose at fraction 0", () => {
        expect(displayUnits(index, 1, 0).map((u) => u.pose.x)).toEqual([RED_X_AT_1, 53.5]);
    });

    it("move towards their next-tick pose with the fraction", () => {
        const [red] = displayUnits(index, 1, 0.5);

        expect(red?.pose.x).toBeCloseTo((RED_X_AT_1 + RED_X_AT_2) / 2);
    });

    it("stay at the last tick's pose", () => {
        expect(displayUnits(index, 2, 0.5)[0]?.pose.x).toBe(RED_X_AT_2);
    });
});

describe("projectiles", () => {
    it("are drawn at their tick's position, interpolated towards the next one", () => {
        const lines = minimalLines();
        (lines[2] as { p: unknown[] }).p = [[1, 1, 2, 10.8, 65.9, 20.5]];
        const [projectile] = displayProjectiles(new TraceIndex(parseTrace(toJsonl(lines))), 1, 0.5);

        expect(projectile?.position.x).toBeCloseTo(10.9);
        expect(projectile?.position.y).toBeCloseTo(66.05);
    });

    it("trail through their positions of the previous ticks", () => {
        // Lines 1, 2 and 4 of minimal.jsonl are the ticks 0, 1 and 2 (line 3 is debug).
        const lines = minimalLines();
        (lines[1] as { p: unknown[] }).p = [[1, 1, 2, 10.6, 65.6, 20.5]];
        (lines[2] as { p: unknown[] }).p = [[1, 1, 2, 10.8, 65.9, 20.5]];
        const [projectile] = displayProjectiles(new TraceIndex(parseTrace(toJsonl(lines))), 2, 0);

        expect(projectile?.position).toEqual({ x: 11, y: 66.2, z: 20.5 });
        expect(projectile?.trail.map((point) => point.x)).toEqual([11, 11, 10.8, 10.6]);
    });

    it("trail at most TRAIL_TICKS ticks back", () => {
        const flights = Array.from({ length: TRAIL_TICKS + 4 }, (_, tick) => tick);
        const lines = minimalLines().slice(0, 2) as Record<string, unknown>[];
        const tickZero = defined(lines[1]);
        const ticks = flights.map((t) => ({ ...tickZero, t, p: [[1, 1, 2, t, 66, 20.5]] }));
        const long = new TraceIndex(parseTrace(toJsonl([lines[0], ...ticks])));
        const last = defined(flights.at(-1));

        const [projectile] = displayProjectiles(long, last, 0);

        expect(projectile?.trail).toHaveLength(TRAIL_TICKS + 1);
        expect(projectile?.trail.at(-1)?.x).toBe(last - (TRAIL_TICKS - 1));
    });
});

describe("arena", () => {
    it("adds the walls to the unwalkable cells, unless a later zone covers them", () => {
        const cell = (i: number) => ({ minX: i, maxX: i, minZ: 1, maxZ: 1 });
        const terrain = [
            { type: "wall", minX: 1, maxX: 3, minZ: 1, maxZ: 1 },
            { type: "ladder", ...cell(2) },
            { type: "water", ...cell(4) },
        ] as const;
        const arena = { ...index.header.arena, size: { x: 6, z: 3 }, terrain };

        const inside = unwalkableCells(arena).filter(({ i, j }) => j === 1 && i > 0 && i < 5);

        expect(inside).toEqual([
            { i: 1, j: 1 },
            { i: 3, j: 1 },
        ]);
    });

    it("leans each ladder on the wall beside it", () => {
        const zone = (type: "wall" | "ladder", i: number, j: number) => ({
            type,
            minX: i,
            maxX: i,
            minZ: j,
            maxZ: j,
        });
        for (const [i, j] of [
            [4, 5],
            [6, 5],
            [5, 4],
            [5, 6],
        ] as const) {
            const terrain = [zone("ladder", 5, 5), zone("wall", i, j)];
            const arena = { ...index.header.arena, terrain };

            expect(laddersOf(arena)).toEqual([{ cell: { i: 5, j: 5 }, wall: { i, j } }]);
        }
    });

    it("tells the towers from the walls, and makes them higher", () => {
        const zone = (type: "wall" | "tower", i: number) => ({
            type,
            minX: i,
            maxX: i,
            minZ: 1,
            maxZ: 1,
        });
        const terrain = [zone("wall", 1), zone("tower", 3)];
        const arena = { ...index.header.arena, size: { x: 6, z: 3 }, terrain };

        expect(cellsOf(arena, "wall")).toEqual([{ i: 1, j: 1 }]);
        expect(cellsOf(arena, "tower")).toEqual([{ i: 3, j: 1 }]);
        expect(unwalkableCells(arena)).toContainEqual({ i: 3, j: 1 });
        expect(heightAt(arena, { i: 1, j: 1 })).toBe(arena.border.height);
        expect(heightAt(arena, { i: 3, j: 1 })).toBe(arena.border.height + 8);
    });

    it("draws each wall at its height, and the towers above the highest", () => {
        const cell = (i: number) => ({ minX: i, maxX: i, minZ: 1, maxZ: 1 });
        const terrain = [
            { type: "wall", ...cell(1), height: 7 },
            { type: "wall", ...cell(2), height: 1 },
            { type: "tower", ...cell(3) },
        ] as const;
        const arena = { ...index.header.arena, size: { x: 6, z: 3 }, terrain };

        expect([1, 2, 3].map((i) => heightAt(arena, { i, j: 1 }))).toEqual([7, 1, 7 + 8]);
    });

    it("has the outer ring of cells unwalkable (engine.md §8, Grille)", () => {
        const arena = { ...index.header.arena, size: { x: 4, z: 3 } };
        const cells = unwalkableCells(arena).map(({ i, j }) => `${String(i)},${String(j)}`);

        expect(cells).toHaveLength(4 * 3 - 2);
        expect(cells).not.toContain("1,1");
        expect(cells).not.toContain("2,1");
        expect(cells).toContain("3,2");
    });
});

describe("top view", () => {
    const fov = 50;
    const halfHeight = Math.tan((fov * Math.PI) / 360);

    it("fits the depth (Z) of a wide screen in the vertical field of view", () => {
        expect(topViewDistance(64, 40, 2, fov)).toBeCloseTo(40 / (2 * halfHeight));
    });

    it("fits the width (X) of a narrow screen in the horizontal field of view", () => {
        const aspect = 0.5;
        const distance = topViewDistance(64, 40, aspect, fov);

        expect(distance).toBeCloseTo(64 / aspect / (2 * halfHeight));
        expect(2 * distance * halfHeight * aspect).toBeCloseTo(64);
    });
});

describe("panel labels", () => {
    it("show the tick, its phase and its hash", () => {
        expect(hashLabel(index.tick(1))).toBe("t 1 · battle · h 0a9e44c1d27f6b38");
    });

    it("summarise the trace, with its warnings", () => {
        expect(traceSummary("duel.jsonl", index.header, true, ["unsafe seed"])).toBe(
            "duel.jsonl · duel · seed 1 · engine 0.1.0 · debug · ⚠ unsafe seed",
        );
        expect(traceSummary("duel.jsonl", index.header, false, [])).toContain("no debug lines");
    });

    it("place a timeline marker in percent of the bar", () => {
        expect(markerPercent(15, 10, 20)).toBe(50);
        expect(markerPercent(3, 3, 3)).toBe(0);
    });

    it("read the unit filter of the event log", () => {
        expect(parseUnitFilter(" 12 ")).toBe(12);
        expect(parseUnitFilter("")).toBeNull();
        expect(parseUnitFilter("1.5")).toBeNull();
        expect(parseUnitFilter("x")).toBeNull();
    });
});

describe("inspector", () => {
    it("names every field of the tuple after header.schema", () => {
        const fields = unitFields(defined(index.unitAt(1, 1)));

        expect(fields.map((f) => f.name)).toEqual(index.header.schema.unit);
        expect(fields.find((f) => f.name === "state")?.value).toBe("moving");
    });

    it("shows a missing target as null", () => {
        const fields = unitFields(defined(index.unitAt(0, 1)));

        expect(fields.find((f) => f.name === "targetId")?.value).toBe("null");
    });

    it("finds the decision of a unit in the debug line", () => {
        expect(decisionOf(index.debugAt(1), 2)?.[1]).toBe(1);
        expect(decisionOf(index.debugAt(2), 2)).toBeUndefined();
    });
});
