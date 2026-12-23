// A batch of line segments rewritten every frame, for the trails and the debug layers.
// Engine coordinates map unchanged to Three.js ones (docs/engine.md §1).

import {
    BufferAttribute,
    BufferGeometry,
    DynamicDrawUsage,
    LineSegments,
    type LineBasicMaterial,
    type LineDashedMaterial,
} from "three";

export class SegmentBatch {
    readonly object: LineSegments<BufferGeometry, LineBasicMaterial | LineDashedMaterial>;
    private positions = new Float32Array(0);

    constructor(
        material: LineBasicMaterial | LineDashedMaterial,
        private readonly dashed = false,
    ) {
        this.object = new LineSegments(new BufferGeometry(), material);
        this.object.frustumCulled = false;
        // Starts with room for one segment, so that the geometry always has positions.
        this.set([0, 0, 0, 0, 0, 0]);
        this.set([]);
    }

    /** Replaces the segments: [ax, ay, az, bx, by, bz, …]. */
    set(segments: readonly number[]): void {
        const geometry = this.object.geometry;
        if (segments.length > this.positions.length) {
            this.positions = new Float32Array(Math.max(segments.length, this.positions.length * 2));
            const attribute = new BufferAttribute(this.positions, 3);
            attribute.setUsage(DynamicDrawUsage);
            geometry.setAttribute("position", attribute);
        }
        this.positions.set(segments);
        const attribute = geometry.getAttribute("position") as BufferAttribute | undefined;
        if (attribute !== undefined) attribute.needsUpdate = true;
        geometry.setDrawRange(0, segments.length / 3);
        if (this.dashed && segments.length > 0) this.object.computeLineDistances();
    }
}
