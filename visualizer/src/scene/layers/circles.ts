// Ability range (radius r + range of each ability) and collision radius (r) of living units.

import { LineBasicMaterial } from "three";
import { collisionCircles, rangeCircles } from "../../model/overlays";
import { SegmentBatch } from "../segments";
import type { LayerFrame, SceneLayer } from "./layer";

export class RangeLayer implements SceneLayer {
    readonly id = "range";
    private readonly circles = new SegmentBatch(new LineBasicMaterial({ color: 0x8ad8ff }));
    readonly object = this.circles.object;

    update(frame: LayerFrame): void {
        this.circles.set(rangeCircles(frame.units));
    }
}

export class CollisionLayer implements SceneLayer {
    readonly id = "collision";
    private readonly circles = new SegmentBatch(new LineBasicMaterial({ color: 0xffff66 }));
    readonly object = this.circles.object;

    update(frame: LayerFrame): void {
        this.circles.set(collisionCircles(frame.units));
    }
}
