import { gzipSync } from "node:zlib";
import { describe, expect, it } from "vitest";
import { parseTrace, readTrace, TraceFormatError } from "../src/trace/parse";
import {
    fixtureUrls,
    MINIMAL_URL,
    minimalLines,
    readText,
    schemaAccepts,
    toJsonl,
} from "./support";

type Json = Record<string, unknown>;

/** Narrows a JSON value to an object, so that a test can change one of its fields. */
function o(value: unknown): Json {
    if (typeof value === "object" && value !== null && !Array.isArray(value)) return value as Json;
    throw new Error(`not an object: ${JSON.stringify(value)}`);
}

/** Narrows a JSON value to an array. */
function a(value: unknown): unknown[] {
    if (Array.isArray(value)) return value;
    throw new Error(`not an array: ${JSON.stringify(value)}`);
}

/** The minimal fixture with one line changed by `mutate` (which receives a deep copy). */
function brokenTrace(
    lineIndex: number,
    mutate: (line: Json) => unknown,
): {
    text: string;
    line: unknown;
} {
    const lines = minimalLines();
    const copy = o(structuredClone(lines[lineIndex]));
    const changed = mutate(copy) ?? copy;
    lines[lineIndex] = changed;
    return { text: toJsonl(lines), line: changed };
}

function errorOf(read: () => unknown): TraceFormatError {
    try {
        read();
    } catch (error) {
        if (error instanceof TraceFormatError) return error;
        throw error;
    }
    throw new Error("the trace was accepted");
}

const bytes = (text: string): Uint8Array<ArrayBuffer> => new TextEncoder().encode(text);

describe("parseTrace on the fixtures", () => {
    it.each(fixtureUrls().map((url) => [url.pathname.split("/").at(-1), url] as const))(
        "accepts %s, whose every line the schema accepts",
        (_name, url) => {
            const text = readText(url);
            for (const line of text.trimEnd().split("\n")) {
                expect(schemaAccepts(JSON.parse(line))).toBe(true);
            }
            expect(() => parseTrace(text)).not.toThrow();
        },
    );

    it("reads the height of a zone, absent unless the trace gives it", () => {
        const lines = readText(MINIMAL_URL).trimEnd().split("\n");
        const header = o(JSON.parse(lines[0] ?? ""));
        const zones = a(o(header["arena"])["terrain"]);
        zones.push({ type: "wall", minX: 5, maxX: 5, minZ: 5, maxZ: 5, height: 3 });

        const { terrain } = parseTrace([JSON.stringify(header), ...lines.slice(1)].join("\n"))
            .header.arena;

        expect(terrain.at(-1)?.height).toBe(3);
        expect(terrain[0]).not.toHaveProperty("height");
    });

    it("reads a siege: a blow without target, and an end by objective", () => {
        const text = readText(MINIMAL_URL)
            .replace('["AttackStarted",1,2,', '["AttackStarted",1,null,')
            .replace(/"reason":"[a-z]+"/, '"reason":"objective"');
        for (const line of text.trimEnd().split("\n")) {
            expect(schemaAccepts(JSON.parse(line))).toBe(true);
        }

        const trace = parseTrace(text);

        const blow = trace.ticks[2]?.e.find((event) => event[0] === "AttackStarted");
        expect(blow?.[2]).toBeNull();
        expect(trace.end?.reason).toBe("objective");
    });

    it("reads minimal.jsonl into its header, ticks, debug lines and end", () => {
        const trace = parseTrace(readText(MINIMAL_URL));

        expect(trace.header.scenario.id).toBe("duel");
        expect(trace.header.arena.size).toEqual({ x: 64, z: 40 });
        expect(trace.header.unitTypes.get("footman")?.abilities[0]?.kind).toBe("melee_strike");
        expect(trace.ticks.map((tick) => tick.t)).toEqual([0, 1, 2]);
        expect(trace.ticks[0]?.u[1]).toEqual([
            2,
            "blue",
            "footman",
            53.5,
            65.0,
            20.5,
            3.142,
            "idle",
            120.0,
            null,
            "idle",
            0,
            "hold",
        ]);
        expect([...trace.debug.keys()]).toEqual([1]);
        expect(trace.end?.winner).toBe("red");
    });

    it("reads a seed beyond 2^53 with a warning instead of refusing the trace", () => {
        const text = readText(MINIMAL_URL).replace('"seed":1,', '"seed":18446744073709551615,');

        const trace = parseTrace(text);

        expect(trace.warnings).toHaveLength(1);
        expect(trace.warnings[0]).toContain("unsafe seed");
        expect(parseTrace(readText(MINIMAL_URL)).warnings).toEqual([]);
    });

    it("reads a trace stopped before its end line", () => {
        const lines = minimalLines().slice(0, -1);

        expect(parseTrace(toJsonl(lines)).end).toBeNull();
    });

    it("reads a trace that starts after tick 0 (firstTick > 0)", () => {
        const lines = minimalLines().slice(0, 3);
        o(lines[0])["firstTick"] = 1;
        lines.splice(1, 1);

        expect(parseTrace(toJsonl(lines)).ticks[0]?.t).toBe(1);
    });
});

describe("readTrace", () => {
    it("reads the gzip version of minimal.jsonl like the plain one", async () => {
        const text = readText(MINIMAL_URL);
        const gzipped = new Uint8Array(gzipSync(text));

        expect(gzipped[0]).toBe(0x1f);
        expect(await readTrace(gzipped)).toEqual(parseTrace(text));
    });

    it("reads plain bytes", async () => {
        const text = readText(MINIMAL_URL);

        expect(await readTrace(bytes(text))).toEqual(parseTrace(text));
    });

    it("counts the lines of bytes as those of text", async () => {
        const lines = minimalLines();
        const twoTicks = toJsonl(lines.slice(0, 3)).trimEnd();

        expect((await readTrace(bytes(twoTicks))).ticks).toHaveLength(2);
        await expect(readTrace(bytes(`${twoTicks}\n\n`))).rejects.toMatchObject({
            line: 4,
            reason: "empty line",
        });
        await expect(readTrace(bytes(""))).rejects.toMatchObject({
            line: null,
            reason: "the file is empty",
        });
    });

    it("refuses corrupt gzip data without a line number", async () => {
        const gzipped = new Uint8Array(gzipSync(readText(MINIMAL_URL)));
        const truncated = gzipped.slice(0, 20);

        await expect(readTrace(truncated)).rejects.toMatchObject({
            name: "TraceFormatError",
            line: null,
        });
    });

    it("refuses bytes that are not UTF-8", async () => {
        await expect(readTrace(new Uint8Array([0x7b, 0xff, 0xfe]))).rejects.toMatchObject({
            line: null,
            reason: "the file is not UTF-8 text",
        });
    });
});

describe("a schema error gives its line number", () => {
    // [description, 0-based line index in minimal.jsonl, mutation, text expected in the message]
    const cases: [string, number, (line: Json) => unknown, string][] = [
        ["an unknown header key", 0, (l) => void (l["extra"] = 1), 'unknown key "extra"'],
        [
            "a missing header key",
            0,
            (l) => {
                delete l["seed"];
            },
            'misses the key "seed"',
        ],
        ["format 2", 0, (l) => void (l["format"] = 2), "format must be 1"],
        [
            "another tuple schema",
            0,
            (l) => void a(o(l["schema"])["unit"]).reverse(),
            "schema must be exactly",
        ],
        [
            "a non-integer arena size",
            0,
            (l) => void (o(o(l["arena"])["size"])["x"] = 1.5),
            "arena.size.x must be an integer",
        ],
        [
            "an unknown terrain",
            0,
            (l) => void (o(a(o(l["arena"])["terrain"])[0])["type"] = "lava"),
            "arena.terrain[0].type must be one of",
        ],
        [
            "a wall height that is no integer",
            0,
            (l) => void (o(a(o(l["arena"])["terrain"])[0])["height"] = "3"),
            "arena.terrain[0].height must be an integer",
        ],
        [
            "a repeated tag",
            0,
            (l) => void (footman(l)["tags"] = ["infantry", "infantry"]),
            "unitTypes.footman.tags must not repeat a tag",
        ],
        [
            "a unit type without ability",
            0,
            (l) => void (footman(l)["abilities"] = []),
            "unitTypes.footman.abilities must have at least 1 item",
        ],
        [
            "an unknown ability kind",
            0,
            (l) => void (o(a(footman(l)["abilities"])[0])["kind"] = "fireball"),
            "unitTypes.footman.abilities[0].kind must be one of",
        ],
        [
            "a malformed scenario hash",
            0,
            (l) => void (scenario(l)["sha256"] = "abc"),
            "scenario.sha256",
        ],
        ["an unknown line type", 2, (l) => void (l["type"] = "frame"), "type must be one of"],
        ["a line that is an array", 1, () => [1, 2], "line must be an object"],
        [
            "a tick without projectiles",
            1,
            (l) => {
                delete l["p"];
            },
            'misses the key "p"',
        ],
        [
            "an unknown unit state",
            1,
            (l) => void (unitOf(l, 0)[7] = "sleeping"),
            "u[0][7] must be one of",
        ],
        [
            "a unit tuple of 12 items",
            1,
            (l) => void unitOf(l, 0).pop(),
            "u[0] must have exactly 13 items",
        ],
        ["a unit id of 0", 1, (l) => void (unitOf(l, 0)[0] = 0), "u[0][0] must be at least 1"],
        ["a green unit", 1, (l) => void (unitOf(l, 0)[1] = "green"), "u[0][1] must be one of"],
        ["a text coordinate", 1, (l) => void (unitOf(l, 0)[3] = "x"), "u[0][3] must be a number"],
        [
            "a non-integer target",
            1,
            (l) => void (unitOf(l, 0)[9] = 1.5),
            "u[0][9] must be an integer",
        ],
        [
            "a non-integer animation start",
            1,
            (l) => void (unitOf(l, 0)[11] = 0.5),
            "u[0][11] must be an integer",
        ],
        [
            "an unknown behavior",
            1,
            (l) => void (unitOf(l, 0)[12] = "panic"),
            "u[0][12] must be one of",
        ],
        ["a malformed hash", 1, (l) => void (l["h"] = "XYZ"), "h must be 16 hexadecimal digits"],
        ["an unknown phase", 1, (l) => void (l["phase"] = "pause"), "phase must be one of"],
        [
            "a projectile tuple of 7 items",
            4,
            (l) => void a(a(l["p"])[0]).push(0),
            "p[0] must have exactly 6 items",
        ],
        [
            "an unknown event",
            2,
            (l) => void (a(l["e"])[0] = ["Teleported", 1]),
            "e[0][0] must be one of",
        ],
        [
            "an unknown damage type",
            4,
            (l) => void (eventOf(l, 3)[4] = "fire"),
            "e[3][4] must be one of",
        ],
        [
            "a non-integer killer",
            4,
            (l) => void (eventOf(l, 5)[2] = "x"),
            "e[5][2] must be an integer",
        ],
        [
            "a green winner of MatchEnded",
            4,
            (l) => void (eventOf(l, 7)[1] = "green"),
            "e[7][1] must be one of",
        ],
        [
            "a StateChanged of 3 items",
            2,
            (l) => void eventOf(l, 1).pop(),
            "e[1] must have exactly 4 items",
        ],
        [
            "4 candidates in a decision",
            3,
            (l) =>
                void (a(a(l["decisions"])[0])[2] = [
                    [2, 1],
                    [3, 1],
                    [4, 1],
                    [5, 1],
                ]),
            "decisions[0][2] must have at most 3 items",
        ],
        [
            "a steering tuple of 4 items",
            3,
            (l) => void a(a(l["steering"])[0]).pop(),
            "steering[0] must have exactly 5 items",
        ],
        ["an unknown end key", 5, (l) => void (l["extra"] = true), 'unknown key "extra"'],
        [
            "negative kills",
            5,
            (l) => void (stats(l)["kills"] = -1),
            "stats.red.kills must be at least 0",
        ],
        [
            "negative damage",
            5,
            (l) => void (stats(l)["damageDealt"] = -1),
            "stats.red.damageDealt must be at least 0",
        ],
        ["a green winner", 5, (l) => void (l["winner"] = "green"), "winner must be one of"],
        [
            "an unknown end reason",
            5,
            (l) => void (l["reason"] = "surrender"),
            "reason must be one of",
        ],
    ];

    it.each(cases)("%s, which the schema also refuses", (_name, index, mutate, message) => {
        const { text, line } = brokenTrace(index, mutate);

        expect(schemaAccepts(line)).toBe(false);
        const error = errorOf(() => parseTrace(text));
        expect(error.line).toBe(index + 1);
        expect(error.message).toContain(`line ${String(index + 1)}: `);
        expect(error.message).toContain(message);
    });

    it("gives the line number of invalid JSON", () => {
        const lines = toJsonl(minimalLines()).split("\n");
        lines[2] = "{not json";

        expect(errorOf(() => parseTrace(lines.join("\n"))).line).toBe(3);
    });
});

describe("the line order is checked", () => {
    function orderError(edit: (lines: unknown[]) => void): TraceFormatError {
        const lines = minimalLines();
        edit(lines);
        return errorOf(() => parseTrace(toJsonl(lines)));
    }

    it("refuses a trace that does not start with its header", () => {
        expect(orderError((lines) => lines.shift())).toMatchObject({ line: 1 });
    });

    it("refuses a second header", () => {
        expect(orderError((lines) => lines.splice(1, 0, lines[0]))).toMatchObject({ line: 2 });
    });

    it("refuses a missing tick", () => {
        const error = orderError((lines) => lines.splice(2, 2));
        expect(error).toMatchObject({ line: 3 });
        expect(error.reason).toBe("tick 2 where tick 1 was expected");
    });

    it("refuses a first tick other than header.firstTick", () => {
        expect(orderError((lines) => lines.splice(1, 1))).toMatchObject({ line: 2 });
    });

    it("refuses a debug line away from its tick", () => {
        expect(orderError((lines) => lines.splice(4, 0, ...lines.splice(3, 1)))).toMatchObject({
            line: 5,
        });
    });

    it("refuses an end line of another tick", () => {
        expect(orderError((lines) => (o(lines[5])["t"] = 3))).toMatchObject({ line: 6 });
    });

    it("refuses a line after the end line", () => {
        expect(orderError((lines) => lines.push(lines[5]))).toMatchObject({ line: 7 });
    });

    it("refuses units not sorted by id", () => {
        const error = orderError((lines) => void a(o(lines[1])["u"]).reverse());
        expect(error).toMatchObject({ line: 2 });
        expect(error.reason).toContain("sorted by id");
    });

    it("refuses a unit type that the header does not describe", () => {
        const error = orderError((lines) => (unitOf(o(lines[2]), 1)[2] = "dragon"));
        expect(error).toMatchObject({ line: 3 });
        expect(error.reason).toContain('"dragon"');
    });

    it("refuses an empty line", () => {
        expect(orderError((lines) => lines.splice(2, 0, ""))).toMatchObject({ line: 3 });
    });

    it("refuses an empty file and a trace without tick, without line number", () => {
        expect(errorOf(() => parseTrace(""))).toMatchObject({ line: null });
        const headerOnly = errorOf(() => parseTrace(toJsonl(minimalLines().slice(0, 1))));
        expect(headerOnly).toMatchObject({ line: null });
        expect(headerOnly.reason).toContain("no tick recorded");
    });
});

function footman(line: Json): Json {
    return o(o(line["unitTypes"])["footman"]);
}

function scenario(line: Json): Json {
    return o(line["scenario"]);
}

function unitOf(line: Json, index: number): unknown[] {
    return a(a(line["u"])[index]);
}

function eventOf(line: Json, index: number): unknown[] {
    return a(a(line["e"])[index]);
}

function stats(line: Json): Json {
    return o(o(line["stats"])["red"]);
}
