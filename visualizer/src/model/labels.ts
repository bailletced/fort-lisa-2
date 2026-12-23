// Texts and numbers the panels show, kept out of the DOM code so that they can be tested.

import type { HeaderLine, TickLine } from "../trace/types";

/** The always-visible line of the current tick: number, phase and state hash `h`. */
export function hashLabel(line: TickLine): string {
    return `t ${String(line.t)} · ${line.phase} · h ${line.h}`;
}

/** The toolbar summary of a loaded trace, warnings included. */
export function traceSummary(
    fileName: string,
    header: HeaderLine,
    hasDebug: boolean,
    warnings: readonly string[],
): string {
    return [
        fileName,
        header.scenario.id,
        `seed ${String(header.seed)}`,
        `engine ${header.engineVersion}`,
        hasDebug ? "debug" : "no debug lines",
        ...warnings.map((warning) => `⚠ ${warning}`),
    ].join(" · ");
}

/** Where a tick sits on the timeline bar, in percent of its width. */
export function markerPercent(tick: number, firstTick: number, lastTick: number): number {
    return ((tick - firstTick) / Math.max(lastTick - firstTick, 1)) * 100;
}

/** The unit filter of the event log: a unit id, or `null` (no filter) for anything else. */
export function parseUnitFilter(text: string): number | null {
    const trimmed = text.trim();
    return /^\d+$/.test(trimmed) ? Number(trimmed) : null;
}
