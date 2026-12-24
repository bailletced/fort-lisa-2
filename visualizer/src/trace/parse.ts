// Reads a trace file: JSON Lines, gzip or not (docs/data-formats.md §Trace). Every line is
// checked against the schema and the line order; the first fault stops the reading and names
// its line, so that a human can open the file at that line.

import { decodeLine, SchemaError } from "./decode";
import type { DebugLine, EndLine, HeaderLine, TickLine, Trace, TraceLine } from "./types";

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
    return parseLines(decodedLines(raw));
}

const NEWLINE = 0x0a;

/**
 * The lines of a UTF-8 file, decoded one at a time: a long battle holds more characters than one JavaScript string may
 * (2^29 in V8).
 */
function* decodedLines(raw: Uint8Array): Generator<string> {
    const decoder = new TextDecoder("utf-8", { fatal: true });
    for (let from = 0; from < raw.length;) {
        const newline = raw.indexOf(NEWLINE, from);
        const to = newline === -1 ? raw.length : newline;
        let line: string;
        try {
            line = decoder.decode(raw.subarray(from, to));
        } catch {
            throw new TraceFormatError(null, "the file is not UTF-8 text");
        }
        yield line;
        from = to + 1;
    }
}

function decodeAt(lineNumber: number, text: string): TraceLine {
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

/** Ticks follow each other without gap, from `header.firstTick`. */
function requireNextTick(lineNumber: number, line: TickLine, expected: number): void {
    if (line.t !== expected) {
        throw new TraceFormatError(
            lineNumber,
            `tick ${String(line.t)} where tick ${String(expected)} was expected`,
        );
    }
}

/** A debug line comes right after the tick line of the same tick. */
function requireDebugAfterItsTick(
    lineNumber: number,
    line: DebugLine,
    previous: TraceLine | undefined,
): void {
    if (previous?.type !== "tick" || previous.t !== line.t) {
        throw new TraceFormatError(
            lineNumber,
            `debug line of tick ${String(line.t)} must follow the tick line of tick ${String(line.t)}`,
        );
    }
}

/** The end line closes the last tick written. */
function requireEndOfLastTick(
    lineNumber: number,
    line: EndLine,
    lastTick: number | undefined,
): void {
    if (lastTick !== line.t) {
        throw new TraceFormatError(
            lineNumber,
            `end line of tick ${String(line.t)} must follow tick ${String(line.t)}`,
        );
    }
}

/** Accumulates the lines of a trace while checking their order. */
class TraceBuilder {
    private header: HeaderLine | null = null;
    private readonly ticks: TickLine[] = [];
    private readonly debug = new Map<number, DebugLine>();
    private end: EndLine | null = null;
    private previous: TraceLine | undefined;

    add(lineNumber: number, line: TraceLine): void {
        if (this.end !== null) {
            throw new TraceFormatError(lineNumber, "no line may follow the end line");
        }
        if (line.type === "header") {
            if (this.header !== null) throw new TraceFormatError(lineNumber, "a second header");
            this.header = line;
        } else if (this.header === null) {
            throw new TraceFormatError(lineNumber, "the first line must be the header");
        } else {
            this.addBody(lineNumber, line, this.header);
        }
        this.previous = line;
    }

    private addBody(
        lineNumber: number,
        line: TickLine | DebugLine | EndLine,
        header: HeaderLine,
    ): void {
        const lastTick = this.ticks.at(-1)?.t;
        switch (line.type) {
            case "tick":
                requireNextTick(
                    lineNumber,
                    line,
                    lastTick === undefined ? header.firstTick : lastTick + 1,
                );
                requireSortedIds(lineNumber, "u", line.u);
                requireSortedIds(lineNumber, "p", line.p);
                requireKnownTypes(lineNumber, line, header.unitTypes);
                this.ticks.push(line);
                break;
            case "debug":
                requireDebugAfterItsTick(lineNumber, line, this.previous);
                this.debug.set(line.t, line);
                break;
            case "end":
                requireEndOfLastTick(lineNumber, line, lastTick);
                this.end = line;
                break;
        }
    }

    build(): Trace {
        if (this.header === null || this.ticks.length === 0) {
            throw new TraceFormatError(null, "no tick recorded: the trace has no tick line");
        }
        const warnings = Number.isSafeInteger(this.header.seed)
            ? []
            : [
                  `unsafe seed: ${String(this.header.seed)} is beyond 2^53 and was rounded on reading`,
              ];
        return {
            header: this.header,
            ticks: this.ticks,
            debug: this.debug,
            end: this.end,
            warnings,
        };
    }
}

/** Parses the text of a trace: header, then each tick and its optional debug line, then end. */
export function parseTrace(text: string): Trace {
    const lines = text.split("\n");
    if (lines.at(-1) === "") lines.pop();
    return parseLines(lines);
}

function parseLines(lines: Iterable<string>): Trace {
    const builder = new TraceBuilder();
    let lineNumber = 0;
    for (const line of lines) {
        lineNumber += 1;
        if (line.trim() === "") throw new TraceFormatError(lineNumber, "empty line");
        builder.add(lineNumber, decodeAt(lineNumber, line));
    }
    if (lineNumber === 0) throw new TraceFormatError(null, "the file is empty");
    return builder.build();
}
