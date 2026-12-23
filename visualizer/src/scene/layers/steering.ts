// Steering of the `debug` line: desired velocity (green) and separation (magenta), scaled by
// STEERING_SCALE.

import { Group, LineBasicMaterial } from "three";
import { steeringVectors } from "../../model/overlays";
import { SegmentBatch } from "../segments";
import type { LayerFrame, SceneLayer } from "./layer";

export class SteeringLayer implements SceneLayer {
    readonly id = "steering";
    readonly object = new Group();
    private readonly desired = new SegmentBatch(new LineBasicMaterial({ color: 0x4cff6a }));
    private readonly separation = new SegmentBatch(new LineBasicMaterial({ color: 0xff4cf0 }));

    constructor() {
        this.object.add(this.desired.object, this.separation.object);
    }

    update(frame: LayerFrame): void {
        const vectors = steeringVectors(frame.debug, frame.units);
        this.desired.set(vectors.desired);
        this.separation.set(vectors.separation);
    }
}
