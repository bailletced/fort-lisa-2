// Target scores of the `debug` line: lines from each deciding unit to its best candidates
// (chosen one in orange), and each score written above the candidate.

import { Group, LineBasicMaterial, Sprite, SpriteMaterial } from "three";
import { targetScores } from "../../model/overlays";
import type { DebugLine } from "../../trace/types";
import { disposeTree } from "../dispose";
import { SegmentBatch } from "../segments";
import { textTexture } from "../text";
import type { LayerFrame, SceneLayer } from "./layer";

const LABEL_HEIGHT = 0.35;

export class ScoresLayer implements SceneLayer {
    readonly id = "scores";
    readonly object = new Group();
    private readonly chosen = new SegmentBatch(new LineBasicMaterial({ color: 0xff9a3c }));
    private readonly others = new SegmentBatch(new LineBasicMaterial({ color: 0x9a9aff }));
    private labels = new Group();
    private labelled: DebugLine | undefined;

    constructor() {
        this.object.add(this.chosen.object, this.others.object, this.labels);
    }

    update(frame: LayerFrame): void {
        const scores = targetScores(frame.debug, frame.units);
        this.chosen.set(scores.chosen);
        this.others.set(scores.others);
        // Labels are textures: rebuilt only when the debug line changes, moved otherwise.
        if (frame.debug !== this.labelled) {
            disposeTree(this.labels);
            this.labels = new Group();
            for (const label of scores.labels) {
                const { texture, aspect } = textTexture(label.text, "#ffd27a");
                const sprite = new Sprite(new SpriteMaterial({ map: texture, depthTest: false }));
                sprite.scale.set(LABEL_HEIGHT * aspect, LABEL_HEIGHT, 1);
                this.labels.add(sprite);
            }
            this.object.add(this.labels);
            this.labelled = frame.debug;
        }
        scores.labels.forEach((label, i) =>
            this.labels.children[i]?.position.set(label.x, label.y, label.z),
        );
    }
}
