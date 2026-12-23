// A debug layer of the scene (docs/visualizer.md §Calques), shown or hidden by the layer panel.

import type { Object3D } from "three";
import type { DisplayUnit } from "../../model/units";
import type { LayerId } from "../../model/layers";
import type { DebugLine } from "../../trace/types";

/** What a layer draws from: the units of this frame and the debug line of the current tick. */
export interface LayerFrame {
    readonly units: readonly DisplayUnit[];
    readonly debug: DebugLine | undefined;
}

export interface SceneLayer {
    readonly id: LayerId;
    readonly object: Object3D;
    update(frame: LayerFrame): void;
}
