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
import { minimalIndex } from "./support";

const index = minimalIndex();

/** Segments [ax, ay, az, bx, by, bz, …] as pairs of points. */
function pairs(segments: readonly number[]): number[][][] {
    const out: number[][][] = [];
    for (let i = 0; i < segments.length; i += 6) {
        out.push([segments.slice(i, i + 3), segments.slice(i + 3, i + 6)]);
    }
    return out;
}

describe("targeting layer", () => {
    it("links units in approach to their target with the dotted style", () => {
        const links = targetLinks(displayUnits(index, 1, 0));

        expect(pairs(links.approach)).toEqual([
            [
                [10.5, 65.9, 20.5],
                [53.5, 65.9, 20.5],
            ],
            [
                [53.5, 65.9, 20.5],
                [10.5, 65.9, 20.5],
            ],
        ]);
        expect(links.windup).toEqual([]);
    });

    it("links units in windup with the solid style, and not dead units", () => {
        const links = targetLinks(displayUnits(index, 2, 0));

        expect(pairs(links.windup)).toHaveLength(1);
        expect(links.approach).toEqual([]);
    });

    it("draws nothing for units without target", () => {
        const links = targetLinks(displayUnits(index, 0, 0));

        expect(links).toEqual({ approach: [], windup: [] });
    });
});

describe("range and collision layers", () => {
    it("draw a circle of radius r + range per ability, and of radius r", () => {
        const units = displayUnits(index, 1, 0);
        const range = pairs(rangeCircles(units));
        const collision = pairs(collisionCircles(units));
        const [first] = range;

        expect(range).toHaveLength(2 * 32);
        expect(first?.[0]?.[0]).toBeCloseTo(10.5 + 0.4 + 0.6);
        expect(collision[0]?.[0]?.[0]).toBeCloseTo(10.5 + 0.4);
    });

    it("skip dead units", () => {
        expect(pairs(collisionCircles(displayUnits(index, 2, 0)))).toHaveLength(32);
    });
});

describe("steering and scores layers", () => {
    it("draw the debug vectors, scaled to one second", () => {
        const vectors = steeringVectors(index.debugAt(1), displayUnits(index, 1, 0));
        const [desired] = pairs(vectors.desired);

        expect(desired?.[1]?.[0]).toBeCloseTo(10.5 + 0.2 * STEERING_SCALE);
        expect(pairs(vectors.separation)).toHaveLength(2);
    });

    it("draw the candidates of each decision, with their score", () => {
        const scores = targetScores(index.debugAt(1), displayUnits(index, 1, 0));

        expect(pairs(scores.chosen)).toHaveLength(2);
        expect(scores.others).toEqual([]);
        expect(scores.labels.map((l) => l.text)).toEqual(["#1: 42.2", "#2: 42.2"]);
    });

    it("draw nothing without a debug line", () => {
        const units = displayUnits(index, 2, 0);

        expect(steeringVectors(undefined, units)).toEqual({ desired: [], separation: [] });
        expect(targetScores(undefined, units)).toEqual({ chosen: [], others: [], labels: [] });
    });
});
