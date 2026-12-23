// Inspector (docs/visualizer.md §Inspecteur): the whole tuple of the selected unit at the
// current tick and its `StateChanged` events; its decision when the trace has a debug line.

import type { StateChange } from "../trace/index";
import type { Decision } from "../trace/types";
import type { Field } from "../model/inspector";
import { byId, create } from "./dom";

export interface InspectedUnit {
    readonly id: number;
    /** `null` when the unit is not in the current tick (not spawned yet, or removed). */
    readonly fields: readonly Field[] | null;
    readonly stateChanges: readonly StateChange[];
    readonly decision: Decision | undefined;
    readonly tick: number;
}

export class InspectorUi {
    private readonly body = byId("inspector-body", HTMLDivElement);

    constructor(private readonly onJump: (tick: number) => void) {}

    render(unit: InspectedUnit | null): void {
        if (unit === null) {
            this.body.replaceChildren(create("p", "Click a unit.", "hint"));
            return;
        }
        const parts: HTMLElement[] = [create("h3", `Unit #${String(unit.id)}`)];
        if (unit.fields === null) {
            parts.push(create("p", `Not in tick ${String(unit.tick)}.`, "hint"));
        } else {
            const table = create("table");
            for (const field of unit.fields) {
                const row = create("tr");
                row.append(create("th", field.name), create("td", field.value));
                table.append(row);
            }
            parts.push(table);
        }
        if (unit.decision !== undefined) parts.push(...this.decision(unit.decision));
        parts.push(create("h4", "StateChanged"));
        const list = create("ol", "", "changes");
        for (const change of unit.stateChanges) {
            const item = create("li", `t${String(change.t)}: ${change.from} → ${change.to}`);
            if (change.t <= unit.tick) item.classList.add("past");
            item.addEventListener("click", () => {
                this.onJump(change.t);
            });
            list.append(item);
        }
        parts.push(list);
        this.body.replaceChildren(...parts);
    }

    private decision([, target, candidates, ability, utilities]: Decision): HTMLElement[] {
        const lines = [
            `target: ${target === null ? "none" : `#${String(target)}`}`,
            ...candidates.map(([id, score]) => `  candidate #${String(id)}: ${String(score)}`),
            `ability: ${ability ?? "none"}`,
            ...utilities.map(([id, utility]) => `  ${id}: ${String(utility)}`),
        ];
        return [create("h4", "Decision (this tick)"), create("pre", lines.join("\n"))];
    }
}
