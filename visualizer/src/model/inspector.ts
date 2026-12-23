// What the inspector shows for the selected unit (docs/visualizer.md §Inspecteur): its whole
// tuple at the current tick, named by `header.schema`, and its decision if it decided now.

import type { DebugLine, Decision, UnitTuple } from "../trace/types";
import { TUPLE_SCHEMA } from "../trace/types";

export interface Field {
    readonly name: string;
    readonly value: string;
}

export function unitFields(unit: UnitTuple): Field[] {
    return TUPLE_SCHEMA.unit.map((name, i) => ({ name, value: String(unit[i] ?? "null") }));
}

export function decisionOf(debug: DebugLine | undefined, unitId: number): Decision | undefined {
    return debug?.decisions.find((decision) => decision[0] === unitId);
}
