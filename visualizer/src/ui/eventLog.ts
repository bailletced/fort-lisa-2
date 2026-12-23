// Event log (docs/visualizer.md §Journal): events of the current and previous ticks,
// filterable by unit and by type; a click on an event jumps to its tick.

import type { TimedEvent } from "../trace/index";
import { EVENT_NAMES, type EventName } from "../trace/types";
import { formatEvent, type EventFilter } from "../model/events";
import { byId, create } from "./dom";

export class EventLogUi {
    private readonly unit = byId("log-unit", HTMLInputElement);
    private readonly type = byId("log-type", HTMLSelectElement);
    private readonly list = byId("log-list", HTMLOListElement);

    constructor(
        onFilter: () => void,
        private readonly onJump: (tick: number) => void,
    ) {
        this.type.append(create("option", "all types"));
        this.type.options[0]?.setAttribute("value", "");
        for (const name of EVENT_NAMES) this.type.append(create("option", name));
        this.unit.addEventListener("input", onFilter);
        this.type.addEventListener("change", onFilter);
    }

    get filter(): EventFilter {
        const unitId = Number.parseInt(this.unit.value, 10);
        const type: EventName | undefined = EVENT_NAMES.find((name) => name === this.type.value);
        return { unitId: Number.isNaN(unitId) ? null : unitId, type: type ?? null };
    }

    render(entries: readonly TimedEvent[], tick: number): void {
        this.list.replaceChildren(
            ...entries.map((entry) => {
                const item = create("li", "", entry.t === tick ? "current" : "");
                item.append(
                    create("span", `t${String(entry.t)}`, "tick"),
                    create("span", formatEvent(entry.event)),
                );
                item.addEventListener("click", () => {
                    this.onJump(entry.t);
                });
                return item;
            }),
        );
    }
}
