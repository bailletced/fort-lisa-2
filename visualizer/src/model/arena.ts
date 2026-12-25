// Cells no walking unit can stand on (docs/engine.md §8, Grille): the outer ring, the walls and the
// towers. Drawn by the "unwalkable cells" layer. Water and ladders depend on the unit, and flying units
// cross the walls: the arena shows them, this layer does not.

import type { ArenaDef, Terrain } from "../trace/types";

export interface Cell {
    readonly i: number;
    readonly j: number;
}

/** How much a tower exceeds the border, in blocks (docs/engine.md §8, Vol). */
const TOWER_RISE = 8;

function terrainAt(arena: ArenaDef, i: number, j: number): Terrain {
    const zone = arena.terrain.findLast(
        ({ minX, maxX, minZ, maxZ }) => i >= minX && i <= maxX && j >= minZ && j <= maxZ,
    );
    return zone?.type ?? "ground";
}

/** The cells inside the ring made of `type`: a later zone may cover a part of a wall, such as a ladder. */
export function cellsOf(arena: ArenaDef, type: "wall" | "tower"): Cell[] {
    return unwalkableCells(arena).filter(
        ({ i, j }) => !isRing(arena, i, j) && terrainAt(arena, i, j) === type,
    );
}

/** In blocks, above the floor. */
export function blockHeight(arena: ArenaDef, type: "wall" | "tower"): number {
    return arena.border.height + (type === "tower" ? TOWER_RISE : 0);
}

/** Of the blocks of an unwalkable cell. */
export function heightAt(arena: ArenaDef, { i, j }: Cell): number {
    const isTower = !isRing(arena, i, j) && terrainAt(arena, i, j) === "tower";
    return blockHeight(arena, isTower ? "tower" : "wall");
}

function isRing(arena: ArenaDef, i: number, j: number): boolean {
    return i === 0 || j === 0 || i === arena.size.x - 1 || j === arena.size.z - 1;
}

/** Each cell once. */
export function unwalkableCells(arena: ArenaDef): Cell[] {
    const { x: sizeX, z: sizeZ } = arena.size;
    const cells: Cell[] = [];
    for (let i = 0; i < sizeX; i++) {
        for (let j = 0; j < sizeZ; j++) {
            const isBlocked = ["wall", "tower"].includes(terrainAt(arena, i, j));
            if (isRing(arena, i, j) || isBlocked) cells.push({ i, j });
        }
    }
    return cells;
}
