// Units as instanced primitives (ADR 0008, docs/visualizer.md §Unités): one capsule each, an
// orientation arrow, a hit-point bar and a state label facing the camera. A handful of draw
// calls whatever the number of units, for 200 units at 60 fps.

import {
    CapsuleGeometry,
    Color,
    ConeGeometry,
    DoubleSide,
    Group,
    InstancedMesh,
    Matrix4,
    Mesh,
    MeshBasicMaterial,
    MeshLambertMaterial,
    Object3D,
    PlaneGeometry,
    Quaternion,
    RingGeometry,
    Vector3,
    type Camera,
    type Raycaster,
} from "three";
import { rotationY } from "../model/coords";
import { bodyColor, hpFraction, STATE_LABELS, type DisplayUnit } from "../model/units";
import { UNIT_STATES, type UnitStateKind } from "../trace/types";
import { textTexture } from "./text";

const ARROW_LENGTH = 0.45;
const BAR_WIDTH = 1;
const BAR_HEIGHT = 0.12;
const LABEL_HEIGHT = 0.28;
/** Height of the arrow on the body, as a share of the body's height. */
const ARROW_HEIGHT_SHARE = 0.6;
/** Gap between the top of the body and the hit-point bar. */
const BAR_LIFT = 0.35;
/** Gap between the hit-point bar and the state label. */
const LABEL_LIFT = 0.3;
/** Smallest drawn share of an empty bar. */
const MIN_BAR_SHARE = 1e-4;
/** How far the bar fill sits in front of its background, to avoid z-fighting. */
const BAR_FILL_OFFSET = 0.01;
const SELECTION_LIFT = 0.03;
const SELECTION_MARGIN = 0.1;
const HP_COLOR = 0x46c84a;
const BAR_BACK_COLOR = 0x202020;
const SELECTION_COLOR = 0xffd84a;

function instanced(
    geometry: ConstructorParameters<typeof InstancedMesh>[0],
    material: ConstructorParameters<typeof InstancedMesh>[1],
    capacity: number,
): InstancedMesh {
    const mesh = new InstancedMesh(geometry, material, capacity);
    mesh.count = 0;
    // Instances move every frame: the bounding sphere would be stale.
    mesh.frustumCulled = false;
    return mesh;
}

export class UnitsRenderer {
    readonly group = new Group();
    private readonly bodies: InstancedMesh;
    private readonly arrows: InstancedMesh;
    private readonly barBacks: InstancedMesh;
    private readonly barFills: InstancedMesh;
    private readonly labels: ReadonlyMap<UnitStateKind, InstancedMesh>;
    private readonly selection: Mesh;
    /** Instance index of `bodies` → unit id, for picking. */
    private ids: number[] = [];

    private readonly dummy = new Object3D();
    private readonly matrix = new Matrix4();
    private readonly color = new Color();
    private readonly right = new Vector3();
    private readonly toward = new Vector3();
    private readonly scale = new Vector3();
    private readonly unitScale = new Vector3(1, 1, 1);
    private readonly facing = new Quaternion();
    private readonly labelCounts = new Map<UnitStateKind, number>();
    private readonly position = new Vector3();

    constructor(capacity: number) {
        // Built 1 wide and 2 high (radius 0.5, straight part 1), then scaled per unit to 2r × height.
        this.bodies = instanced(
            new CapsuleGeometry(0.5, 1, 4, 12),
            new MeshLambertMaterial(),
            capacity,
        );
        const arrow = new ConeGeometry(0.12, ARROW_LENGTH, 8);
        arrow.rotateZ(-Math.PI / 2); // along +X, the engine's yaw 0
        this.arrows = instanced(arrow, new MeshLambertMaterial({ color: 0xf2f2f2 }), capacity);
        const bar = new PlaneGeometry(BAR_WIDTH, BAR_HEIGHT);
        this.barBacks = instanced(bar, new MeshBasicMaterial({ color: BAR_BACK_COLOR }), capacity);
        this.barFills = instanced(
            bar.clone(),
            new MeshBasicMaterial({ color: HP_COLOR }),
            capacity,
        );
        const labels = new Map<UnitStateKind, InstancedMesh>();
        for (const state of UNIT_STATES) {
            const { texture, aspect } = textTexture(STATE_LABELS[state]);
            const material = new MeshBasicMaterial({ map: texture, transparent: true });
            const mesh = instanced(
                new PlaneGeometry(LABEL_HEIGHT * aspect, LABEL_HEIGHT),
                material,
                capacity,
            );
            labels.set(state, mesh);
        }
        this.labels = labels;
        this.selection = new Mesh(
            new RingGeometry(1, 1.15, 40),
            new MeshBasicMaterial({ color: SELECTION_COLOR, side: DoubleSide }),
        );
        this.selection.rotation.x = -Math.PI / 2;
        this.selection.visible = false;
        this.group.add(
            this.bodies,
            this.arrows,
            this.barBacks,
            this.barFills,
            ...labels.values(),
            this.selection,
        );
    }

    update(units: readonly DisplayUnit[], camera: Camera, selectedId: number | null): void {
        this.facing.copy(camera.quaternion);
        this.right.set(1, 0, 0).applyQuaternion(this.facing);
        this.toward.set(0, 0, 1).applyQuaternion(this.facing);
        this.labelCounts.clear();
        this.ids = units.map((unit) => unit.id);
        this.selection.visible = false;

        units.forEach((unit, i) => {
            this.placeBody(unit, i);
            this.placeArrow(unit, i);
            this.placeBar(unit, i);
            this.placeLabel(unit);
            if (unit.id === selectedId) this.placeSelection(unit);
        });

        for (const mesh of [this.bodies, this.arrows, this.barBacks, this.barFills]) {
            mesh.count = units.length;
            mesh.instanceMatrix.needsUpdate = true;
        }
        if (this.bodies.instanceColor !== null) this.bodies.instanceColor.needsUpdate = true;
        for (const [state, mesh] of this.labels) {
            mesh.count = this.labelCounts.get(state) ?? 0;
            mesh.instanceMatrix.needsUpdate = true;
        }
    }

    /** The id of the unit under the ray, if any. */
    pick(raycaster: Raycaster): number | undefined {
        // The instances moved since the last pick: the cached bounding sphere would miss them.
        this.bodies.computeBoundingSphere();
        const [hit] = raycaster.intersectObject(this.bodies, false);
        return hit?.instanceId === undefined ? undefined : this.ids[hit.instanceId];
    }

    private placeBody(unit: DisplayUnit, i: number): void {
        const { x, y, z, yaw } = unit.pose;
        const radius = unit.info.radius;
        this.dummy.position.set(x, y + unit.height / 2, z);
        this.dummy.rotation.set(0, rotationY(yaw), 0);
        this.dummy.scale.set(2 * radius, unit.height / 2, 2 * radius);
        this.dummy.updateMatrix();
        this.bodies.setMatrixAt(i, this.dummy.matrix);
        this.bodies.setColorAt(i, this.color.setHex(bodyColor(unit)));
    }

    /** Must follow `placeBody`: the arrow keeps the body's rotation, only its place and scale change. */
    private placeArrow(unit: DisplayUnit, i: number): void {
        const { x, y, z, yaw } = unit.pose;
        const reach = unit.info.radius + ARROW_LENGTH / 2;
        this.dummy.position.set(
            x + Math.cos(yaw) * reach,
            y + unit.height * ARROW_HEIGHT_SHARE,
            z + Math.sin(yaw) * reach,
        );
        this.dummy.scale.set(1, 1, 1);
        this.dummy.updateMatrix();
        this.arrows.setMatrixAt(i, this.dummy.matrix);
    }

    private placeBar(unit: DisplayUnit, i: number): void {
        const { x, y, z } = unit.pose;
        this.position.set(x, y + unit.height + BAR_LIFT, z);
        this.unitScale.set(1, 1, 1);
        this.barBacks.setMatrixAt(
            i,
            this.matrix.compose(this.position, this.facing, this.unitScale),
        );
        // A zero scale makes a singular matrix; an empty bar is drawn as a sliver instead.
        const share = Math.max(hpFraction(unit.hp, unit.info.maxHp), MIN_BAR_SHARE);
        // Shifted left so that it empties from the right, and a hair towards the camera.
        this.position
            .addScaledVector(this.right, ((share - 1) * BAR_WIDTH) / 2)
            .addScaledVector(this.toward, BAR_FILL_OFFSET);
        this.barFills.setMatrixAt(
            i,
            this.matrix.compose(this.position, this.facing, this.scale.set(share, 1, 1)),
        );
    }

    private placeLabel(unit: DisplayUnit): void {
        const label = this.labels.get(unit.state);
        if (label === undefined) return;
        const slot = this.labelCounts.get(unit.state) ?? 0;
        const { x, y, z } = unit.pose;
        this.position.set(x, y + unit.height + BAR_LIFT + LABEL_LIFT, z);
        this.unitScale.set(1, 1, 1);
        label.setMatrixAt(slot, this.matrix.compose(this.position, this.facing, this.unitScale));
        this.labelCounts.set(unit.state, slot + 1);
    }

    private placeSelection(unit: DisplayUnit): void {
        const { x, y, z } = unit.pose;
        this.selection.visible = true;
        this.selection.position.set(x, y + SELECTION_LIFT, z);
        this.selection.scale.setScalar(unit.info.radius + SELECTION_MARGIN);
    }
}
