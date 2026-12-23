// Cells of the arena as the J1 nav grid defines them (docs/engine.md §8, Grille): the outer ring
// is not walkable, the rest is. Drawn by the "unwalkable cells" layer; the trace does not carry
// the grid, and from J3 (relief) this must come from the trace instead.

import type { ArenaDef } from "../trace/types";

export interface Cell {
    readonly i: number;
    readonly j: number;
}

/** The ring `i ∈ {0, sizeX−1}` or `j ∈ {0, sizeZ−1}`, each cell once. */
export function unwalkableCells(arena: ArenaDef): Cell[] {
    const { x: sizeX, z: sizeZ } = arena.size;
    const cells: Cell[] = [];
    for (let i = 0; i < sizeX; i++) {
        for (let j = 0; j < sizeZ; j++) {
            if (i === 0 || j === 0 || i === sizeX - 1 || j === sizeZ - 1) cells.push({ i, j });
        }
    }
    return cells;
}
