// Projectiles (docs/visualizer.md §Projectiles): spheres of PROJECTILE_RADIUS with a trail.

import {
    Group,
    InstancedMesh,
    LineBasicMaterial,
    MeshBasicMaterial,
    Object3D,
    SphereGeometry,
} from "three";
import { PROJECTILE_RADIUS, type DisplayProjectile } from "../model/projectiles";
import { SegmentBatch } from "./segments";

const PROJECTILE_COLOR = 0xffe08a;

export class ProjectilesRenderer {
    readonly group = new Group();
    private readonly spheres: InstancedMesh;
    private readonly trails = new SegmentBatch(
        new LineBasicMaterial({ color: PROJECTILE_COLOR, transparent: true, opacity: 0.7 }),
    );
    private readonly dummy = new Object3D();

    constructor(capacity: number) {
        this.spheres = new InstancedMesh(
            new SphereGeometry(PROJECTILE_RADIUS, 12, 8),
            new MeshBasicMaterial({ color: PROJECTILE_COLOR }),
            Math.max(capacity, 1),
        );
        this.spheres.count = 0;
        this.spheres.frustumCulled = false;
        this.group.add(this.spheres, this.trails.object);
    }

    update(projectiles: readonly DisplayProjectile[]): void {
        const segments: number[] = [];
        projectiles.forEach((projectile, i) => {
            const { x, y, z } = projectile.position;
            this.dummy.position.set(x, y, z);
            this.dummy.updateMatrix();
            this.spheres.setMatrixAt(i, this.dummy.matrix);
            for (let k = 1; k < projectile.trail.length; k++) {
                const a = projectile.trail[k - 1];
                const b = projectile.trail[k];
                if (a !== undefined && b !== undefined) segments.push(a.x, a.y, a.z, b.x, b.y, b.z);
            }
        });
        this.spheres.count = projectiles.length;
        this.spheres.instanceMatrix.needsUpdate = true;
        this.trails.set(segments);
    }
}
