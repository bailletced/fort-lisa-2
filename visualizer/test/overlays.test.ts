import { describe, expect, it } from "vitest";
import {
    collisionCircles,
    rangeCircles,
    STEERING_SCALE,
    steeringVectors,
    targetLinks,
    targetScores,
} from "../src/model/overlays";
import { displayUnits } from "../src/model/units";
import type { DebugLine } from "../src/trace/types";
import { defined, minimalIndex } from "./support";

const index = minimalIndex();

/** Values of minimal.jsonl: feet at y 65, footman 1.8 high, radius 0.4, sword range 0.6. */
const MIDDLE_Y = 65 + 1.8 / 2;
const RED = [10.5, MIDDLE_Y, 20.5];
const BLUE = [53.5, MIDDLE_Y, 20.5];
const RADIUS = 0.4;
const SWORD_RANGE = 0.6;
const SEGMENTS_PER_CIRCLE = 32;

/** Segments [ax, ay, az, bx, by, bz, …] as pairs of points. */
function pairs(segments: readonly number[]): number[][][] {
    const out: number[][][] = [];
    for (let i = 0; i < segments.length; i += 6) {
        out.push([segments.slice(i, i + 3), segments.slice(i + 3, i + 6)]);
    }
    return out;
}

describe("targeting layer", () => {
    it("links units to the target they move to with the dotted style", () => {
        const links = targetLinks(displayUnits(index, 1, 0));

        expect(pairs(links.moving)).toEqual([
            [RED, BLUE],
            [BLUE, RED],
        ]);
        expect(links.windup).toEqual([]);
    });

    it("links units in windup with the solid style, and not dead units", () => {
        const links = targetLinks(displayUnits(index, 2, 0));

        expect(pairs(links.windup)).toEqual([
            [
                [10.7, MIDDLE_Y, 20.5],
                [53.3, MIDDLE_Y, 20.5],
            ],
        ]);
        expect(links.moving).toEqual([]);
    });

    it("draws nothing for a unit that flees, though it keeps its target", () => {
        const [red] = displayUnits(index, 1, 0);

        const links = targetLinks([{ ...defined(red), behavior: "flee" }]);

        expect(links).toEqual({ moving: [], windup: [] });
    });

    it("draws nothing for units without target", () => {
        const links = targetLinks(displayUnits(index, 0, 0));

        expect(links).toEqual({ moving: [], windup: [] });
    });
});

describe("range and collision layers", () => {
    it("draw a circle of radius r + range per ability", () => {
        const range = pairs(rangeCircles(displayUnits(index, 1, 0)));

        expect(range).toHaveLength(2 * SEGMENTS_PER_CIRCLE);
        expect(range[0]?.[0]?.[0]).toBeCloseTo(defined(RED[0]) + RADIUS + SWORD_RANGE);
    });

    it("draw the collision circle of radius r", () => {
        const collision = pairs(collisionCircles(displayUnits(index, 1, 0)));

        expect(collision[0]?.[0]?.[0]).toBeCloseTo(defined(RED[0]) + RADIUS);
    });

    it("skip dead units", () => {
        const units = displayUnits(index, 2, 0);

        expect(pairs(collisionCircles(units))).toHaveLength(SEGMENTS_PER_CIRCLE);
        expect(pairs(rangeCircles(units))).toHaveLength(SEGMENTS_PER_CIRCLE);
    });
});

describe("steering and scores layers", () => {
    /** A debug line of tick 1 where unit 1 weighs two candidates and is pushed aside. */
    const debug: DebugLine = {
        type: "debug",
        t: 1,
        decisions: [
            [
                1,
                2,
                [
                    [2, 42.2],
                    [1, 5],
                ],
                "sword_slash",
                [["sword_slash", 1]],
            ],
        ],
        steering: [[1, 0.2, 0, 0.05, -0.1]],
    };

    it("draw the desired velocity, scaled to one second", () => {
        const [desired] = pairs(steeringVectors(debug, displayUnits(index, 1, 0)).desired);

        expect(desired?.[1]?.[0]).toBeCloseTo(defined(RED[0]) + 0.2 * STEERING_SCALE);
    });

    it("draw the separation, scaled to one second", () => {
        const [separation] = pairs(steeringVectors(debug, displayUnits(index, 1, 0)).separation);

        expect(separation?.[1]?.[0]).toBeCloseTo(defined(RED[0]) + 0.05 * STEERING_SCALE);
        expect(separation?.[1]?.[2]).toBeCloseTo(defined(RED[2]) - 0.1 * STEERING_SCALE);
    });

    it("tell the chosen candidate from the others, each with its score", () => {
        const scores = targetScores(debug, displayUnits(index, 1, 0));

        expect(pairs(scores.chosen)).toEqual([[RED, BLUE]]);
        expect(pairs(scores.others)).toEqual([[RED, RED]]);
        expect(scores.labels.map((l) => l.text)).toEqual(["#1: 42.2", "#1: 5"]);
    });

    it("draw nothing without a debug line", () => {
        const units = displayUnits(index, 2, 0);

        expect(steeringVectors(undefined, units)).toEqual({ desired: [], separation: [] });
        expect(targetScores(undefined, units)).toEqual({ chosen: [], others: [], labels: [] });
    });
});
