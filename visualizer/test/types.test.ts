import { describe, expect, it } from "vitest";
import {
    ABILITY_KINDS,
    AFFLICTIONS,
    BEHAVIORS,
    DAMAGE_TYPES,
    END_REASONS,
    EVENT_NAMES,
    HAND_ACTIONS,
    PHASES,
    TAGS,
    TERRAINS,
    TEAMS,
    UNIT_STATES,
} from "../src/trace/types";
import { traceSchema } from "./support";

/** Every value of a keyword, at any depth of the schema. */
function valuesOf(keyword: string, node: unknown): unknown[] {
    if (typeof node !== "object" || node === null) return [];
    return Object.entries(node as Record<string, unknown>).flatMap(([key, value]) =>
        key === keyword ? [value] : valuesOf(keyword, value),
    );
}

const sorted = (names: readonly unknown[]): string[] => names.map(String).sort();

describe("the names of types.ts are those of the schema", () => {
    it("lists every event", () => {
        // Line types are lowercase, `format` is a number, and header.schema an object.
        const events = valuesOf("const", traceSchema).filter(
            (value) => typeof value === "string" && /^[A-Z]/.test(value),
        );

        expect(sorted(EVENT_NAMES)).toEqual(sorted(events));
    });

    it("lists every value of each enumeration", () => {
        const enums = valuesOf("enum", traceSchema) as unknown[][];
        // A nullable enumeration also lists null.
        const names = enums.map((values) =>
            sorted(values.filter((value) => value !== null)).join(),
        );
        const listed = [
            ABILITY_KINDS,
            AFFLICTIONS,
            BEHAVIORS,
            DAMAGE_TYPES,
            END_REASONS,
            HAND_ACTIONS,
            PHASES,
            TAGS,
            TERRAINS,
            TEAMS,
            UNIT_STATES,
        ].map((values) => sorted(values).join());

        expect(new Set(listed)).toEqual(new Set(names));
    });
});
