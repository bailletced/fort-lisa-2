// Cells no unit can stand on, whatever its type (docs/engine.md §8, Grille): the outer ring and the
// walls. Drawn by the "unwalkable cells" layer. Water and ladders depend on the unit: the arena shows
// them, this layer does not.

import type { ArenaDef, Terrain } from "../trace/types";

export interface Cell {
    readonly i: number;
    readonly j: number;
}

function terrainAt(arena: ArenaDef, i: number, j: number): Terrain {
    const zone = arena.terrain.findLast(
        ({ minX, maxX, minZ, maxZ }) => i >= minX && i <= maxX && j >= minZ && j <= maxZ,
    );
    return zone?.kind ?? "ground";
}

/** Each cell once. */
export function unwalkableCells(arena: ArenaDef): Cell[] {
    const { x: sizeX, z: sizeZ } = arena.size;
    const cells: Cell[] = [];
    for (let i = 0; i < sizeX; i++) {
        for (let j = 0; j < sizeZ; j++) {
            const ring = i === 0 || j === 0 || i === sizeX - 1 || j === sizeZ - 1;
            if (ring || terrainAt(arena, i, j) === "wall") cells.push({ i, j });
        }
    }
    return cells;
}
