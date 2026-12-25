// The arena rebuilt from `header.arena` (docs/visualizer.md §Arène): the floor blocks at
// y = floorY, the border on the outer ring from floorY + 1, the deploy zones and the cell grid.

import {
    BoxGeometry,
    Group,
    InstancedMesh,
    LineBasicMaterial,
    Matrix4,
    Mesh,
    MeshBasicMaterial,
    MeshLambertMaterial,
    PlaneGeometry,
} from "three";
import type { ArenaDef, Terrain, TerrainZone, Zone } from "../trace/types";
import { cellsOf, heightAt } from "../model/arena";
import { TEAM_COLORS } from "../model/units";
import { SegmentBatch } from "./segments";

const FLOOR_COLOR = 0x5b8c3a;
const BORDER_COLOR = 0x8a8a8a;
const GRID_COLOR = 0x47702c;
const TERRAIN_COLORS: Record<Terrain, number> = {
    ground: FLOOR_COLOR,
    wall: BORDER_COLOR,
    water: 0x2f6fb5,
    ladder: 0xb5803a,
    tower: 0x55555f,
};

function box(
    minX: number,
    maxX: number,
    minY: number,
    maxY: number,
    minZ: number,
    maxZ: number,
    color: number,
): Mesh {
    const mesh = new Mesh(
        new BoxGeometry(maxX - minX, maxY - minY, maxZ - minZ),
        new MeshLambertMaterial({ color }),
    );
    mesh.position.set((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
    return mesh;
}

function zonePlane(zone: Zone, top: number, color: number): Mesh {
    // Bounds are inclusive cells: the zone covers [minX, maxX + 1) × [minZ, maxZ + 1).
    const width = zone.maxX + 1 - zone.minX;
    const depth = zone.maxZ + 1 - zone.minZ;
    const plane = new Mesh(
        new PlaneGeometry(width, depth),
        new MeshBasicMaterial({ color, transparent: true, opacity: 0.18, depthWrite: false }),
    );
    plane.rotation.x = -Math.PI / 2;
    plane.position.set(zone.minX + width / 2, top + 0.01, zone.minZ + depth / 2);
    return plane;
}

/**
 * Lies on the floor, a hair above the previous zone, which it covers. A ladder is flat too: a unit crosses it at floor
 * level (docs/engine.md §8).
 */
function flatTerrain(zone: TerrainZone, index: number, top: number): Mesh {
    const height = 0.02 + index * 0.001;
    const color = TERRAIN_COLORS[zone.type];
    return box(zone.minX, zone.maxX + 1, top, top + height, zone.minZ, zone.maxZ + 1, color);
}

/** One box per cell: a wall is as high as the border, a tower higher. */
function blocks(arena: ArenaDef, type: "wall" | "tower", top: number): InstancedMesh {
    const cells = cellsOf(arena, type);
    const height = cells[0] === undefined ? 1 : heightAt(arena, cells[0]);
    const mesh = new InstancedMesh(
        new BoxGeometry(1, height, 1),
        new MeshLambertMaterial({ color: TERRAIN_COLORS[type] }),
        cells.length,
    );
    const at = new Matrix4();
    cells.forEach(({ i, j }, index) => {
        mesh.setMatrixAt(index, at.makeTranslation(i + 0.5, top + height / 2, j + 0.5));
    });
    return mesh;
}

/** Top of the floor blocks, where the feet of the units are. */
export function floorTop(arena: ArenaDef): number {
    return arena.floorY + 1;
}

export function buildArena(arena: ArenaDef): Group {
    const group = new Group();
    const { x: sizeX, z: sizeZ } = arena.size;
    const top = floorTop(arena);
    group.add(box(0, sizeX, arena.floorY, top, 0, sizeZ, FLOOR_COLOR));

    const borderTop = top + arena.border.height;
    group.add(box(0, sizeX, top, borderTop, 0, 1, BORDER_COLOR));
    group.add(box(0, sizeX, top, borderTop, sizeZ - 1, sizeZ, BORDER_COLOR));
    group.add(box(0, 1, top, borderTop, 1, sizeZ - 1, BORDER_COLOR));
    group.add(box(sizeX - 1, sizeX, top, borderTop, 1, sizeZ - 1, BORDER_COLOR));

    group.add(zonePlane(arena.deployZones.red, top, TEAM_COLORS.red));
    group.add(zonePlane(arena.deployZones.blue, top, TEAM_COLORS.blue));

    arena.terrain.forEach((zone, index) => {
        if (zone.type !== "wall" && zone.type !== "tower") group.add(flatTerrain(zone, index, top));
    });
    group.add(blocks(arena, "wall", top), blocks(arena, "tower", top));

    const grid = new SegmentBatch(new LineBasicMaterial({ color: GRID_COLOR }));
    const lines: number[] = [];
    const y = top + 0.005;
    for (let x = 1; x < sizeX; x++) lines.push(x, y, 1, x, y, sizeZ - 1);
    for (let z = 1; z < sizeZ; z++) lines.push(1, y, z, sizeX - 1, y, z);
    grid.set(lines);
    group.add(grid.object);
    return group;
}
