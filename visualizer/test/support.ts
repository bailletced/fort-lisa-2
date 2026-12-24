// Shared test helpers: the normative schema compiled by ajv, and the trace fixtures.

import { readdirSync, readFileSync } from "node:fs";
import { Ajv2020 } from "ajv/dist/2020.js";
import { parseTrace } from "../src/trace/parse";
import { TraceIndex } from "../src/trace/index";

const SCHEMA_URL = new URL(
    "../../battle/infra-trace/src/main/resources/trace-v1.schema.json",
    import.meta.url,
);

/** Fixture folders: the shared ones (J0, stream D) and the visualizer's own. */
const FIXTURE_DIRS = [
    new URL("../../battle/infra-trace/src/test/resources/fixtures/", import.meta.url),
    new URL("./fixtures/", import.meta.url),
];

export const MINIMAL_URL = new URL("minimal.jsonl", FIXTURE_DIRS[0]);

export function readText(url: URL): string {
    return readFileSync(url, "utf8");
}

/** Every `.jsonl` fixture, shared and local. */
export function fixtureUrls(): URL[] {
    return FIXTURE_DIRS.flatMap((dir) => {
        let names: string[];
        try {
            names = readdirSync(dir);
        } catch {
            return [];
        }
        return names
            .filter((name) => name.endsWith(".jsonl"))
            .sort()
            .map((name) => new URL(name, dir));
    });
}

/** trace-v1.schema.json, as plain JSON. */
export const traceSchema = JSON.parse(readText(SCHEMA_URL)) as object;

const ajv = new Ajv2020({ allErrors: true, strict: false });
const validateLine = ajv.compile(traceSchema);

/** Whether trace-v1.schema.json accepts one parsed line. */
export function schemaAccepts(line: unknown): boolean {
    return validateLine(line);
}

/** The lines of the minimal fixture, parsed as plain JSON, for tests that break one of them. */
export function minimalLines(): unknown[] {
    return readText(MINIMAL_URL)
        .trimEnd()
        .split("\n")
        .map((line) => JSON.parse(line) as unknown);
}

export function toJsonl(lines: readonly unknown[]): string {
    return lines.map((line) => JSON.stringify(line)).join("\n") + "\n";
}

export function minimalIndex(): TraceIndex {
    return new TraceIndex(parseTrace(readText(MINIMAL_URL)));
}

/** The value, or a failed test if it is missing. */
export function defined<T>(value: T | undefined): T {
    if (value === undefined) throw new Error("expected a value");
    return value;
}
