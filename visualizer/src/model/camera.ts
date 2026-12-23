// Camera framing for the top view (docs/visualizer.md §Fonctionnalités, Caméra).

/**
 * Height above the floor at which a camera looking straight down shows the whole arena, with
 * X across the screen and Z along it. `fovDegrees` is vertical, as in Three.js, so Z is bound
 * by the field of view and X by the field of view times the aspect ratio.
 */
export function topViewDistance(
    sizeX: number,
    sizeZ: number,
    aspect: number,
    fovDegrees: number,
): number {
    const halfHeight = Math.tan((fovDegrees * Math.PI) / 360);
    return Math.max(sizeZ, sizeX / aspect) / (2 * halfHeight);
}
