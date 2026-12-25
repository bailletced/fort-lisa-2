// Cells no walking unit can stand on, as red squares on top of their blocks.

import { InstancedMesh, MeshBasicMaterial, Object3D, PlaneGeometry } from "three";
import { heightAt, unwalkableCells } from "../../model/arena";
import type { ArenaDef } from "../../trace/types";
import { floorTop } from "../arena";
import type { SceneLayer } from "./layer";

/** The squares float a little above the blocks so that they are not hidden by them. */
const LIFT = 0.02;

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
        const dummy = new Object3D();
        cells.forEach((cell, k) => {
            const y = floorTop(arena) + heightAt(arena, cell) + LIFT;
            dummy.position.set(cell.i + 0.5, y, cell.j + 0.5);
            dummy.updateMatrix();
            this.object.setMatrixAt(k, dummy.matrix);
        });
        this.object.count = cells.length;
    }

    update(): void {
        // Static: the arena does not change during a battle.
    }
}
