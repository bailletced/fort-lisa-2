import { describe, expect, it } from "vitest";
import { unwalkableCells } from "../src/model/arena";
import { decisionOf, unitFields } from "../src/model/inspector";
import { LAYERS, LayerState } from "../src/model/layers";
import { displayProjectiles, TRAIL_TICKS } from "../src/model/projectiles";
import {
    bodyColor,
    bodyHeight,
    DEAD_COLOR,
    displayUnits,
    hpFraction,
    TEAM_COLORS,
} from "../src/model/units";
import { defined, minimalIndex } from "./support";

const index = minimalIndex();

describe("debug layers", () => {
    const debugLayers = LAYERS.filter((layer) => layer.needsDebug).map((layer) => layer.id);

    it("are steering and target scores", () => {
        expect(debugLayers).toEqual(["steering", "scores"]);
    });

    it("are disabled without debug lines, and cannot be switched on", () => {
        const layers = new LayerState(false);
        for (const id of debugLayers) {
            layers.set(id, true);
            expect(layers.available(id)).toBe(false);
            expect(layers.isOn(id)).toBe(false);
        }
    });

    it("can be switched on with debug lines", () => {
        const layers = new LayerState(true);
        for (const id of debugLayers) {
            expect(layers.available(id)).toBe(true);
            layers.set(id, true);
            expect(layers.isOn(id)).toBe(true);
            layers.set(id, false);
            expect(layers.isOn(id)).toBe(false);
        }
    });

    it("leaves the other layers available without debug lines, targeting on", () => {
        const layers = new LayerState(false);
        expect(
            LAYERS.filter((layer) => !layer.needsDebug).every((l) => layers.available(l.id)),
        ).toBe(true);
        expect(layers.isOn("targeting")).toBe(true);
        expect(layers.isOn("range")).toBe(false);
    });
});

describe("units", () => {
    it("are red or blue, grey once dead", () => {
        expect(bodyColor(defined(index.tick(0).u[0]))).toBe(TEAM_COLORS.red);
        expect(bodyColor(defined(index.tick(0).u[1]))).toBe(TEAM_COLORS.blue);
        expect(bodyColor(defined(index.tick(2).u[1]))).toBe(DEAD_COLOR);
    });

    it("are 1.8 high, 2.5 if large, like the PlaceholderRenderer", () => {
        const footman = index.unitType("footman");
        expect(bodyHeight(footman)).toBe(1.8);
        expect(bodyHeight({ ...footman, tags: ["large"] })).toBe(2.5);
    });

    it("show the share of hit points left", () => {
        expect(hpFraction(60, 120)).toBe(0.5);
        expect(hpFraction(-3, 120)).toBe(0);
        expect(hpFraction(130, 120)).toBe(1);
        expect(hpFraction(1, 0)).toBe(0);
    });

    it("are drawn at their tick's pose, interpolated towards the next one", () => {
        const atTick = displayUnits(index, 1, 0);
        const halfway = displayUnits(index, 1, 0.5);

        expect(atTick.map((u) => u.pose.x)).toEqual([10.5, 53.5]);
        expect(halfway[0]?.pose.x).toBeCloseTo(10.6);
        expect(halfway[0]?.radius).toBe(0.4);
        expect(displayUnits(index, 2, 0.5)[0]?.pose.x).toBe(10.7);
    });
});

describe("projectiles", () => {
    it("are drawn with their trail of past positions", () => {
        const [projectile] = displayProjectiles(index, 2, 0);

        expect(projectile?.position).toEqual({ x: 11, y: 66.2, z: 20.5 });
        expect(projectile?.trail.length).toBeLessThanOrEqual(TRAIL_TICKS + 1);
        expect(projectile?.trail.at(-1)).toMatchObject({ x: 11, y: 66.2, z: 20.5 });
    });
});

describe("arena", () => {
    it("has the outer ring of cells unwalkable (engine.md §8, Grille)", () => {
        const arena = { ...index.header.arena, size: { x: 4, z: 3 } };
        const cells = unwalkableCells(arena).map(({ i, j }) => `${String(i)},${String(j)}`);

        expect(cells).toHaveLength(4 * 3 - 2);
        expect(cells).not.toContain("1,1");
        expect(cells).not.toContain("2,1");
        expect(cells).toContain("3,2");
    });
});

describe("inspector", () => {
    it("names every field of the tuple after header.schema", () => {
        const fields = unitFields(defined(index.unitAt(1, 1)));

        expect(fields.map((f) => f.name)).toEqual(index.header.schema.unit);
        expect(fields.find((f) => f.name === "state")?.value).toBe("approach");
        expect(
            unitFields(defined(index.unitAt(0, 1))).find((f) => f.name === "targetId")?.value,
        ).toBe("null");
    });

    it("finds the decision of a unit in the debug line", () => {
        expect(decisionOf(index.debugAt(1), 2)?.[1]).toBe(1);
        expect(decisionOf(index.debugAt(2), 2)).toBeUndefined();
    });
});
