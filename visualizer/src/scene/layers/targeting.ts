// Targeting: dotted line to the target of a unit moving to it, solid line in `windup`.

import { Group, LineBasicMaterial, LineDashedMaterial } from "three";
import { targetLinks } from "../../model/overlays";
import { SegmentBatch } from "../segments";
import type { LayerFrame, SceneLayer } from "./layer";

export class TargetingLayer implements SceneLayer {
    readonly id = "targeting";
    readonly object = new Group();
    private readonly moving = new SegmentBatch(
        new LineDashedMaterial({ color: 0xffffff, dashSize: 0.3, gapSize: 0.25 }),
        true,
    );
    private readonly windup = new SegmentBatch(new LineBasicMaterial({ color: 0xff8a3c }));

    constructor() {
        this.object.add(this.moving.object, this.windup.object);
    }

    update(frame: LayerFrame): void {
        const links = targetLinks(frame.units);
        this.moving.set(links.moving);
        this.windup.set(links.windup);
    }
}
