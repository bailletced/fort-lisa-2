// Reads a trace file: JSON Lines, gzip or not (docs/data-formats.md §Trace). Every line is
// checked against the schema and the line order; the first fault stops the reading and names
// its line, so that a human can open the file at that line.

import { decodeLine, SchemaError } from "./decode";
import type { DebugLine, EndLine, HeaderLine, TickLine, Trace } from "./types";

/** A trace that cannot be read. `line` is 1-based, `null` when the fault is the whole file. */
export class TraceFormatError extends Error {
    constructor(
        readonly line: number | null,
        readonly reason: string,
    ) {
        super(line === null ? reason : `line ${String(line)}: ${reason}`);
        this.name = "TraceFormatError";
    }
}

const GZIP_MAGIC = [0x1f, 0x8b] as const;

function isGzip(bytes: Uint8Array): boolean {
    return bytes[0] === GZIP_MAGIC[0] && bytes[1] === GZIP_MAGIC[1];
}

async function gunzip(bytes: Uint8Array<ArrayBuffer>): Promise<Uint8Array<ArrayBuffer>> {
    const stream = new Blob([bytes]).stream().pipeThrough(new DecompressionStream("gzip"));
    try {
        return new Uint8Array(await new Response(stream).arrayBuffer());
    } catch (cause) {
        const reason = cause instanceof Error ? cause.message : String(cause);
        throw new TraceFormatError(null, `invalid gzip data: ${reason}`);
    }
}

/**
 * Reads the bytes of a `.jsonl` or `.jsonl.gz` file. Gzip is recognised by its magic number,
 * not by the file name, so a renamed file still opens.
 */
export async function readTrace(bytes: Uint8Array<ArrayBuffer>): Promise<Trace> {
    const raw = isGzip(bytes) ? await gunzip(bytes) : bytes;
    let text: string;
    try {
        text = new TextDecoder("utf-8", { fatal: true }).decode(raw);
    } catch {
        throw new TraceFormatError(null, "the file is not UTF-8 text");
    }
    return parseTrace(text);
}

function decodeAt(lineNumber: number, text: string): ReturnType<typeof decodeLine> {
    let value: unknown;
    try {
        value = JSON.parse(text);
    } catch (cause) {
        const reason = cause instanceof Error ? cause.message : String(cause);
        throw new TraceFormatError(lineNumber, `invalid JSON: ${reason}`);
    }
    try {
        return decodeLine(value);
    } catch (cause) {
        if (cause instanceof SchemaError) throw new TraceFormatError(lineNumber, cause.message);
        throw cause;
    }
}

function requireSortedIds(
    lineNumber: number,
    name: string,
    tuples: readonly (readonly [number, ...unknown[]])[],
): void {
    for (let i = 1; i < tuples.length; i++) {
        const previous = tuples[i - 1]?.[0] ?? 0;
        const current = tuples[i]?.[0] ?? 0;
        if (current <= previous) {
            throw new TraceFormatError(
                lineNumber,
                `${name}[${String(i)}] has id ${String(current)} after id ${String(previous)}: tuples must be sorted by id`,
            );
        }
    }
}

function requireKnownTypes(
    lineNumber: number,
    line: TickLine,
    unitTypes: ReadonlyMap<string, unknown>,
): void {
    line.u.forEach((unit, i) => {
        if (!unitTypes.has(unit[2])) {
            throw new TraceFormatError(
                lineNumber,
                `u[${String(i)}][2] is the unit type "${unit[2]}", which the header does not describe`,
            );
        }
    });
}

/** Parses the text of a trace: header, then each tick and its optional debug line, then end. */
export function parseTrace(text: string): Trace {
    const lines = text.split("\n");
    if (lines.at(-1) === "") lines.pop();
    if (lines.length === 0) throw new TraceFormatError(null, "the file is empty");

    let header: HeaderLine | null = null;
    const ticks: TickLine[] = [];
    const debug = new Map<number, DebugLine>();
    let end: EndLine | null = null;
    let previousType: string | null = null;

    for (const [index, text] of lines.entries()) {
        const lineNumber = index + 1;
        if (text.trim() === "") throw new TraceFormatError(lineNumber, "empty line");
        if (end !== null) throw new TraceFormatError(lineNumber, "no line may follow the end line");
        const line = decodeAt(lineNumber, text);
        if (header === null && line.type !== "header") {
            throw new TraceFormatError(lineNumber, "the first line must be the header");
        }
        const lastTick = ticks.at(-1);
        switch (line.type) {
            case "header":
                if (header !== null) throw new TraceFormatError(lineNumber, "a second header");
                header = line;
                break;
            case "tick": {
                const expected = lastTick === undefined ? (header?.firstTick ?? 0) : lastTick.t + 1;
                if (line.t !== expected) {
                    throw new TraceFormatError(
                        lineNumber,
                        `tick ${String(line.t)} where tick ${String(expected)} was expected`,
                    );
                }
                requireSortedIds(lineNumber, "u", line.u);
                requireKnownTypes(lineNumber, line, header?.unitTypes ?? new Map());
                requireSortedIds(lineNumber, "p", line.p);
                ticks.push(line);
                break;
            }
            case "debug":
                if (previousType !== "tick" || lastTick?.t !== line.t) {
                    throw new TraceFormatError(
                        lineNumber,
                        `debug line of tick ${String(line.t)} must follow the tick line of tick ${String(line.t)}`,
                    );
                }
                debug.set(line.t, line);
                break;
            case "end":
                if (lastTick?.t !== line.t) {
                    throw new TraceFormatError(
                        lineNumber,
                        `end line of tick ${String(line.t)} must follow tick ${String(line.t)}`,
                    );
                }
                end = line;
                break;
        }
        previousType = line.type;
    }

    if (header === null || ticks.length === 0) {
        throw new TraceFormatError(null, "the trace has no tick line");
    }
    return { header, ticks, debug, end };
}
