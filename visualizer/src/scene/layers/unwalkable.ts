// Unwalkable cells of the J1 grid (the outer ring), as red squares on top of the border.

import { InstancedMesh, MeshBasicMaterial, Object3D, PlaneGeometry } from "three";
import { unwalkableCells } from "../../model/arena";
import type { ArenaDef } from "../../trace/types";
import type { SceneLayer } from "./layer";

export class UnwalkableLayer implements SceneLayer {
    readonly id = "unwalkable";
    readonly object: InstancedMesh;

    constructor(arena: ArenaDef) {
        const cells = unwalkableCells(arena);
        const square = new PlaneGeometry(0.9, 0.9);
        square.rotateX(-Math.PI / 2);
        this.object = new InstancedMesh(
            square,
            new MeshBasicMaterial({ color: 0xff3030, transparent: true, opacity: 0.6 }),
            Math.max(cells.length, 1),
        );
        const y = arena.floorY + 1 + arena.border.height + 0.02;
        const dummy = new Object3D();
        cells.forEach(({ i, j }, k) => {
            dummy.position.set(i + 0.5, y, j + 0.5);
            dummy.updateMatrix();
            this.object.setMatrixAt(k, dummy.matrix);
        });
        this.object.count = cells.length;
    }

    update(): void {
        // Static: the J1 grid does not change during a battle.
    }
}
