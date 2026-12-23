// Loading (docs/visualizer.md §Chargement): drag and drop a `.jsonl` or `.jsonl.gz`, or pick
// it. A schema error is shown with its line number.

import { readTrace, TraceFormatError } from "../trace/parse";
import type { Trace } from "../trace/types";
import { byId } from "./dom";

export function describeError(fileName: string, error: unknown): string {
    if (error instanceof TraceFormatError) {
        return error.line === null
            ? `${fileName}: ${error.reason}`
            : `${fileName}, line ${String(error.line)}: ${error.reason}`;
    }
    return `${fileName}: ${error instanceof Error ? error.message : String(error)}`;
}

export class Loader {
    private readonly error = byId("error", HTMLDivElement);
    private readonly input = byId("file-input", HTMLInputElement);

    constructor(
        dropTarget: HTMLElement,
        private readonly onLoad: (trace: Trace, fileName: string) => void,
    ) {
        this.input.addEventListener("change", () => {
            const file = this.input.files?.[0];
            if (file !== undefined) void this.load(file);
            this.input.value = "";
        });
        dropTarget.addEventListener("dragover", (event) => {
            event.preventDefault();
            dropTarget.classList.add("dragging");
        });
        dropTarget.addEventListener("dragleave", () => {
            dropTarget.classList.remove("dragging");
        });
        dropTarget.addEventListener("drop", (event) => {
            event.preventDefault();
            dropTarget.classList.remove("dragging");
            const file = event.dataTransfer?.files[0];
            if (file !== undefined) void this.load(file);
        });
    }

    private async load(file: File): Promise<void> {
        try {
            const trace = await readTrace(new Uint8Array(await file.arrayBuffer()));
            this.error.hidden = true;
            this.onLoad(trace, file.name);
        } catch (error) {
            this.error.textContent = describeError(file.name, error);
            this.error.hidden = false;
        }
    }
}
