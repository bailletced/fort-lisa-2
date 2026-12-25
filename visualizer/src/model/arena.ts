// Cells no walking unit can stand on (docs/engine.md §8, Grille): the outer ring, the walls and the
// towers. Drawn by the "unwalkable cells" layer. Water, ladders and the top of the walls depend on
// the unit: the arena shows them, this layer does not.

import type { ArenaDef, Terrain, TerrainZone } from "../trace/types";

export interface Cell {
    readonly i: number;
    readonly j: number;
}

/** How much a tower exceeds the highest wall, in blocks (docs/engine.md §8, Vol): a copy of `Tuning.TOWER_RISE`. */
const TOWER_RISE = 8;

function zoneAt(arena: ArenaDef, { i, j }: Cell): TerrainZone | undefined {
    return arena.terrain.findLast(
        ({ minX, maxX, minZ, maxZ }) => i >= minX && i <= maxX && j >= minZ && j <= maxZ,
    );
}

function terrainAt(arena: ArenaDef, i: number, j: number): Terrain {
    return zoneAt(arena, { i, j })?.type ?? "ground";
}

/** The cells inside the ring made of `type`: a later zone may cover a part of a wall, such as a gate. */
export function cellsOf(arena: ArenaDef, type: "wall" | "tower"): Cell[] {
    return unwalkableCells(arena).filter(
        ({ i, j }) => !isRing(arena, i, j) && terrainAt(arena, i, j) === type,
    );
}

/** Each ladder with a cell of wall that it leans on: to its west, its east, its north, then its south. */
export function laddersOf(arena: ArenaDef): { cell: Cell; wall: Cell }[] {
    const ladders: { cell: Cell; wall: Cell }[] = [];
    for (let i = 1; i < arena.size.x - 1; i++) {
        for (let j = 1; j < arena.size.z - 1; j++) {
            if (terrainAt(arena, i, j) !== "ladder") continue;
            const beside = [
                { i: i - 1, j },
                { i: i + 1, j },
                { i, j: j - 1 },
                { i, j: j + 1 },
            ];
            const wall = beside.find((cell) => terrainAt(arena, cell.i, cell.j) === "wall");
            if (wall !== undefined) ladders.push({ cell: { i, j }, wall });
        }
    }
    return ladders;
}

/** How high an unwalkable cell is drawn, in blocks. */
export function heightAt(arena: ArenaDef, cell: Cell): number {
    if (isRing(arena, cell.i, cell.j)) return arena.border.height;
    const zone = zoneAt(arena, cell);
    if (zone?.type !== "tower") return zone?.height ?? arena.border.height;
    const walls = arena.terrain.map(({ height }) => height ?? 0);
    return Math.max(arena.border.height, ...walls) + TOWER_RISE;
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
