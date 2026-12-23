// Renderer, camera and controls (docs/visualizer.md §Caméra): OrbitControls, a top view button
// and following the selected unit.

import {
    Color,
    DirectionalLight,
    HemisphereLight,
    PerspectiveCamera,
    Raycaster,
    Scene,
    Vector2,
    Vector3,
    WebGLRenderer,
} from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { topViewDistance } from "../model/camera";
import type { Pose } from "../model/coords";
import type { ArenaDef } from "../trace/types";
import { floorTop } from "./arena";

/** A pointer that moved less than this between press and release clicked rather than dragged. */
const CLICK_TOLERANCE_PX = 4;
/** Room left around the arena in the top view. */
const TOP_VIEW_MARGIN = 1.05;

export class SceneView {
    readonly scene = new Scene();
    readonly camera = new PerspectiveCamera(50, 1, 0.1, 2000);
    private readonly renderer = new WebGLRenderer({ antialias: true });
    private readonly controls: OrbitControls;
    private readonly raycaster = new Raycaster();
    private readonly delta = new Vector3();
    private followed: Vector3 | null = null;

    constructor(private readonly container: HTMLElement) {
        this.renderer.setPixelRatio(window.devicePixelRatio);
        this.scene.background = new Color(0x1d2330);
        container.append(this.renderer.domElement);
        this.controls = new OrbitControls(this.camera, this.renderer.domElement);
        this.controls.enableDamping = true;
        this.scene.add(new HemisphereLight(0xffffff, 0x445533, 1.6));
        const sun = new DirectionalLight(0xffffff, 1.4);
        sun.position.set(0.4, 1, 0.3);
        this.scene.add(sun);
        new ResizeObserver(() => {
            this.resize();
        }).observe(container);
        this.resize();
    }

    private resize(): void {
        const { clientWidth: width, clientHeight: height } = this.container;
        if (width === 0 || height === 0) return;
        this.renderer.setSize(width, height);
        this.camera.aspect = width / height;
        this.camera.updateProjectionMatrix();
    }

    /** An oblique view of the whole arena. */
    overview(arena: ArenaDef): void {
        const { x, z } = arena.size;
        const top = floorTop(arena);
        this.controls.target.set(x / 2, top, z / 2);
        this.camera.position.set(x / 2, top + Math.max(x, z) * 0.7, z / 2 + Math.max(x, z) * 0.8);
        this.followed = null;
    }

    /** Looks straight down at the arena, +X to the right and +Z down the screen. */
    topView(arena: ArenaDef): void {
        const { x, z } = arena.size;
        const top = floorTop(arena);
        const distance = topViewDistance(x, z, this.camera.aspect, this.camera.fov);
        this.controls.target.set(x / 2, top, z / 2);
        // A tiny offset along +Z keeps OrbitControls' up vector defined and puts −Z at the top.
        this.camera.position.set(x / 2, top + distance * TOP_VIEW_MARGIN, z / 2 + 0.001);
        this.followed = null;
    }

    /** Keeps the camera at the same offset from `pose` while it moves; `undefined` stops. */
    follow(pose: Pose | undefined): void {
        if (pose === undefined) {
            this.followed = null;
            return;
        }
        if (this.followed !== null) {
            this.delta.set(pose.x, pose.y, pose.z).sub(this.followed);
            this.camera.position.add(this.delta);
            this.controls.target.add(this.delta);
        } else {
            this.controls.target.set(pose.x, pose.y, pose.z);
        }
        this.followed = new Vector3(pose.x, pose.y, pose.z);
    }

    render(): void {
        this.controls.update();
        this.renderer.render(this.scene, this.camera);
    }

    /** Calls `onClick` with a ray under the pointer when the user clicks (not drags) the scene. */
    onClick(onClick: (raycaster: Raycaster) => void): void {
        const canvas = this.renderer.domElement;
        let down: Vector2 | null = null;
        canvas.addEventListener("pointerdown", (event) => {
            down = new Vector2(event.clientX, event.clientY);
        });
        canvas.addEventListener("pointerup", (event) => {
            const start = down;
            down = null;
            const clicked =
                start !== null &&
                start.distanceTo(new Vector2(event.clientX, event.clientY)) <= CLICK_TOLERANCE_PX;
            if (!clicked) return;
            const rect = canvas.getBoundingClientRect();
            const pointer = new Vector2(
                ((event.clientX - rect.left) / rect.width) * 2 - 1,
                -((event.clientY - rect.top) / rect.height) * 2 + 1,
            );
            this.raycaster.setFromCamera(pointer, this.camera);
            onClick(this.raycaster);
        });
    }
}
