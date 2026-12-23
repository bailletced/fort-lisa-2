// Targeting: dotted line to the target in `approach`, solid line in `windup`.

import { Group, LineBasicMaterial, LineDashedMaterial } from "three";
import { targetLinks } from "../../model/overlays";
import { SegmentBatch } from "../segments";
import type { LayerFrame, SceneLayer } from "./layer";

export class TargetingLayer implements SceneLayer {
    readonly id = "targeting";
    readonly object = new Group();
    private readonly approach = new SegmentBatch(
        new LineDashedMaterial({ color: 0xffffff, dashSize: 0.3, gapSize: 0.25 }),
        true,
    );
    private readonly windup = new SegmentBatch(new LineBasicMaterial({ color: 0xff8a3c }));

    constructor() {
        this.object.add(this.approach.object, this.windup.object);
    }

    update(frame: LayerFrame): void {
        const links = targetLinks(frame.units);
        this.approach.set(links.approach);
        this.windup.set(links.windup);
    }
}
