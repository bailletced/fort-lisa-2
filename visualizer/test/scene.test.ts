// The scene objects built in Node: no WebGL here, but the instances, colours, segments and
// picking are plain data. Canvas text needs a document: a fake one draws nothing.

import {
    Box3,
    Color,
    InstancedMesh,
    Matrix4,
    PerspectiveCamera,
    Raycaster,
    Vector3,
    BufferGeometry,
    type Object3D,
} from "three";
import { beforeAll, describe, expect, it, vi } from "vitest";
import { LAYERS } from "../src/model/layers";
import { displayProjectiles } from "../src/model/projectiles";
import { DEAD_COLOR, displayUnits } from "../src/model/units";
import { UNIT_STATES } from "../src/trace/types";
import { buildArena } from "../src/scene/arena";
import { CollisionLayer, RangeLayer } from "../src/scene/layers/circles";
import { ScoresLayer } from "../src/scene/layers/scores";
import { SteeringLayer } from "../src/scene/layers/steering";
import { TargetingLayer } from "../src/scene/layers/targeting";
import { UnwalkableLayer } from "../src/scene/layers/unwalkable";
import { ProjectilesRenderer } from "../src/scene/projectiles";
import { UnitsRenderer } from "../src/scene/units";
import { minimalIndex } from "./support";

const index = minimalIndex();
const arena = index.header.arena;

/** Values of minimal.jsonl for the red footman at tick 1. */
const RED_X = 10.5;
const RED_Z = 20.5;
const FEET_Y = 65;
const HEIGHT = 1.8;
const RADIUS = 0.4;

beforeAll(() => {
    const context = {
        font: "",
        fillStyle: "",
        textBaseline: "",
        measureText: () => ({ width: 40 }),
        fillRect: () => undefined,
        fillText: () => undefined,
    };
    vi.stubGlobal("document", {
        createElement: () => ({ width: 0, height: 0, getContext: () => context }),
    });
});

type Instances = Pick<InstancedMesh, "count" | "getMatrixAt" | "getColorAt">;

function instancedChild(view: { group: { children: unknown[] } }, i: number): Instances {
    const child = view.group.children[i];
    if (!(child instanceof InstancedMesh)) throw new Error(`child ${String(i)} is not instanced`);
    return child;
}

function vertexCount(object: Object3D | undefined): number {
    const geometry: unknown = object && "geometry" in object ? object.geometry : undefined;
    if (!(geometry instanceof BufferGeometry)) throw new Error("not a line batch");
    return geometry.drawRange.count;
}

describe("UnitsRenderer", () => {
    const camera = new PerspectiveCamera();
    /** Children of the renderer's group, in the order it adds them. */
    const BODIES = 0;
    const ARROWS = 1;
    const BAR_FILLS = 3;
    const FIRST_LABEL = 4;

    function rendererAt(tick: number): UnitsRenderer {
        const renderer = new UnitsRenderer(2);
        renderer.update(displayUnits(index, tick, 0), camera, null);
        return renderer;
    }

    function matrixOf(mesh: Instances, i: number): { position: Vector3; scale: Vector3 } {
        const matrix = new Matrix4();
        mesh.getMatrixAt(i, matrix);
        return {
            position: new Vector3().setFromMatrixPosition(matrix),
            scale: new Vector3().setFromMatrixScale(matrix),
        };
    }

    it("draws one capsule per unit, 2r wide and 1.8 high, standing on its feet", () => {
        const bodies = instancedChild(rendererAt(1), BODIES);
        const { position, scale } = matrixOf(bodies, 0);

        expect(bodies.count).toBe(2);
        expect(position.x).toBeCloseTo(RED_X);
        expect(position.y).toBeCloseTo(FEET_Y + HEIGHT / 2);
        expect(position.z).toBeCloseTo(RED_Z);
        expect(scale.x).toBeCloseTo(2 * RADIUS);
        expect(scale.y).toBeCloseTo(HEIGHT / 2);
    });

    it("greys dead units", () => {
        const color = new Color();

        instancedChild(rendererAt(2), BODIES).getColorAt(1, color);

        expect(color.getHex()).toBe(new Color(DEAD_COLOR).getHex());
    });

    it("puts the arrow ahead of the unit, along +X at yaw 0", () => {
        const { position } = matrixOf(instancedChild(rendererAt(1), ARROWS), 0);

        expect(position.x).toBeGreaterThan(RED_X + RADIUS);
        expect(position.z).toBeCloseTo(RED_Z);
    });

    it("empties the hit-point bar of a dead unit", () => {
        const { scale } = matrixOf(instancedChild(rendererAt(2), BAR_FILLS), 1);

        expect(scale.x).toBeLessThan(0.01);
    });

    it("labels each unit with its state", () => {
        const renderer = rendererAt(2);
        const counts = UNIT_STATES.map((_, i) => instancedChild(renderer, FIRST_LABEL + i).count);

        expect(counts).toEqual(
            UNIT_STATES.map((state) => (state === "windup" || state === "dead" ? 1 : 0)),
        );
    });

    it("picks the unit under a ray", () => {
        const renderer = rendererAt(1);
        const down = new Vector3(0, -1, 0);

        expect(renderer.pick(new Raycaster(new Vector3(53.5, 100, RED_Z), down))).toBe(2);
        expect(renderer.pick(new Raycaster(new Vector3(30, 100, RED_Z), down))).toBeUndefined();
    });
});

describe("ProjectilesRenderer", () => {
    it("draws a sphere per projectile and a segment between consecutive trail points", () => {
        const renderer = new ProjectilesRenderer(1);
        const projectiles = displayProjectiles(index, 2, 0);

        renderer.update(projectiles);

        expect(instancedChild(renderer, 0).count).toBe(1);
        const points = projectiles[0]?.trail.length ?? 0;
        expect(vertexCount(renderer.group.children[1])).toBe(2 * (points - 1));
    });
});

describe("arena", () => {
    it("covers [0, sizeX) × [0, sizeZ), from the floor block to the top of the border", () => {
        const box = new Box3().setFromObject(buildArena(arena));

        expect(box.min.toArray()).toEqual([0, 64, 0]);
        expect(box.max.toArray()).toEqual([64, 67, 40]);
    });
});

describe("scene layers", () => {
    const layers = [
        new TargetingLayer(),
        new RangeLayer(),
        new CollisionLayer(),
        new UnwalkableLayer(arena),
        new SteeringLayer(),
        new ScoresLayer(),
    ];

    it("exist for every layer of the panel", () => {
        expect(layers.map((layer) => layer.id)).toEqual(LAYERS.map((layer) => layer.id));
    });

    it("draw the targeting lines of the frame", () => {
        const layer = new TargetingLayer();
        layer.update({ units: displayUnits(index, 1, 0), debug: undefined });
        const [approach, windup] = layer.object.children;

        expect(vertexCount(approach)).toBe(4);
        expect(vertexCount(windup)).toBe(0);
    });

    it("mark the ring of unwalkable cells", () => {
        expect(new UnwalkableLayer(arena).object.count).toBe(2 * 64 + 2 * 38);
    });

    it("write one score label per candidate of the debug line", () => {
        const layer = new ScoresLayer();
        layer.update({ units: displayUnits(index, 1, 0), debug: index.debugAt(1) });

        expect(layer.object.children.at(-1)?.children).toHaveLength(2);
    });
});
