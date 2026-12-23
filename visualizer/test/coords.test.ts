import { Object3D, Vector3 } from "three";
import { describe, expect, it } from "vitest";
import { rotationY } from "../src/model/coords";
import { interpolatePose, lerpAngle } from "../src/model/interpolate";

/** Where a mesh built along +X looks once turned to `yaw` with Three.js. */
function facing(yaw: number): Vector3 {
    const mesh = new Object3D();
    mesh.rotation.y = rotationY(yaw);
    return new Vector3(1, 0, 0).applyQuaternion(mesh.quaternion);
}

describe("engine frame in Three.js (engine.md §1)", () => {
    it.each([
        [0, 1, 0],
        [Math.PI / 2, 0, 1],
        [Math.PI, -1, 0],
        [-Math.PI / 2, 0, -1],
    ])("yaw %f looks towards (dx %f, dz %f), as atan2(dz, dx)", (yaw, dx, dz) => {
        const direction = facing(yaw);

        expect(direction.x).toBeCloseTo(dx);
        expect(direction.z).toBeCloseTo(dz);
        expect(Math.atan2(direction.z, direction.x)).toBeCloseTo(Math.atan2(dz, dx));
    });

    it("sets rotation.y = −yaw", () => {
        expect(rotationY(0.7)).toBe(-0.7);
    });
});

describe("display interpolation", () => {
    const from = { x: 0, y: 65, z: 0, yaw: 0 };

    it("shows the tick's own pose at fraction 0", () => {
        expect(interpolatePose(from, { x: 4, y: 66, z: 2, yaw: 1 }, 0)).toBe(from);
    });

    it("stays put when the thing is gone at the next tick", () => {
        expect(interpolatePose(from, undefined, 0.5)).toBe(from);
    });

    it("moves part of the way", () => {
        expect(interpolatePose(from, { x: 4, y: 66, z: 2, yaw: 1 }, 0.25)).toEqual({
            x: 1,
            y: 65.25,
            z: 0.5,
            yaw: 0.25,
        });
    });

    it("turns along the shorter arc across ±π", () => {
        expect(lerpAngle(3, -3, 0.5)).toBeCloseTo(Math.PI);
        expect(lerpAngle(-3, 3, 0.5)).toBeCloseTo(-Math.PI);
    });
});
