// Engine frame to Three.js frame (docs/engine.md §1). Both are right-handed with y up and
// positions in blocks, so a position maps unchanged; the engine's yaw = atan2(dz, dx) turns
// counter-clockwise seen from below, hence the sign.

/** `mesh.rotation.y` that makes a mesh built along +X look at `yaw` (engine radians). */
export function rotationY(yaw: number): number {
    return -yaw;
}

/** A position in engine coordinates. */
export interface Point {
    readonly x: number;
    readonly y: number;
    readonly z: number;
}

/** Display pose of a unit: the position of its feet and where it looks. */
export interface Pose extends Point {
    readonly yaw: number;
}
