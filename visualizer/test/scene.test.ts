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
import { DEAD_COLOR, displayUnits, TEAM_COLORS } from "../src/model/units";
import { buildArena } from "../src/scene/arena";
import { CollisionLayer, RangeLayer } from "../src/scene/layers/circles";
import { ScoresLayer } from "../src/scene/layers/scores";
import { SteeringLayer } from "../src/scene/layers/steering";
import { TargetingLayer } from "../src/scene/layers/targeting";
import { UnwalkableLayer } from "../src/scene/layers/unwalkable";
import { ProjectilesView } from "../src/scene/projectiles";
import { UnitsView } from "../src/scene/units";
import { minimalIndex } from "./support";

const index = minimalIndex();
const arena = index.header.arena;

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

describe("UnitsView", () => {
    const camera = new PerspectiveCamera();

    function viewAt(tick: number): UnitsView {
        const view = new UnitsView(2);
        view.update(displayUnits(index, tick, 0), camera, null);
        return view;
    }

    it("draws one capsule per unit, 2r wide and 1.8 high, standing on its feet", () => {
        const bodies = instancedChild(viewAt(1), 0);
        const matrix = new Matrix4();
        bodies.getMatrixAt(0, matrix);
        const position = new Vector3().setFromMatrixPosition(matrix);
        const scale = new Vector3().setFromMatrixScale(matrix);

        expect(bodies.count).toBe(2);
        expect(position.x).toBeCloseTo(10.5);
        expect(position.y).toBeCloseTo(65 + 1.8 / 2);
        expect(position.z).toBeCloseTo(20.5);
        expect(scale.x).toBeCloseTo(0.8);
        expect(scale.y).toBeCloseTo(0.9);
    });

    it("colours red and blue, and dead units grey", () => {
        const bodies = instancedChild(viewAt(2), 0);
        const color = new Color();

        bodies.getColorAt(0, color);
        expect(color.getHex()).toBe(new Color(TEAM_COLORS.red).getHex());
        bodies.getColorAt(1, color);
        expect(color.getHex()).toBe(new Color(DEAD_COLOR).getHex());
    });

    it("picks the unit under a ray", () => {
        const view = viewAt(1);
        const down = new Vector3(0, -1, 0);

        expect(view.pick(new Raycaster(new Vector3(53.5, 100, 20.5), down))).toBe(2);
        expect(view.pick(new Raycaster(new Vector3(30, 100, 20.5), down))).toBeUndefined();
    });
});

describe("ProjectilesView", () => {
    it("draws a sphere per projectile and its trail", () => {
        const view = new ProjectilesView(1);
        view.update(displayProjectiles(index, 2, 0));

        expect(instancedChild(view, 0).count).toBe(1);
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
