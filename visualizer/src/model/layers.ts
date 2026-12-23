// Debug layers of the scene (docs/visualizer.md §Calques). Steering and scores come from the
// `debug` lines: without them the layer is greyed and stays off.

export const LAYERS = [
    { id: "targeting", label: "Targeting", needsDebug: false },
    { id: "range", label: "Ability range", needsDebug: false },
    { id: "collision", label: "Collision radius", needsDebug: false },
    { id: "unwalkable", label: "Unwalkable cells", needsDebug: false },
    { id: "steering", label: "Steering", needsDebug: true },
    { id: "scores", label: "Target scores", needsDebug: true },
] as const;

export type LayerId = (typeof LAYERS)[number]["id"];

export class LayerState {
    private readonly on = new Set<LayerId>(["targeting"]);

    constructor(private readonly hasDebug: boolean) {}

    /** Whether the trace has what the layer draws. */
    available(id: LayerId): boolean {
        const layer = LAYERS.find((candidate) => candidate.id === id);
        return layer !== undefined && (!layer.needsDebug || this.hasDebug);
    }

    isOn(id: LayerId): boolean {
        return this.available(id) && this.on.has(id);
    }

    /** Switches a layer on or off; an unavailable layer stays off. */
    set(id: LayerId, on: boolean): void {
        if (on && this.available(id)) this.on.add(id);
        else this.on.delete(id);
    }
}
