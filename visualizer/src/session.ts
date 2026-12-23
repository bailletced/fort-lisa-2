// One loaded trace: its index, its playback, its scene objects and what the panels show.
// Loading another file disposes this one and starts a new session.

import { Group, type Raycaster } from "three";
import { logEntries } from "./model/events";
import { decisionOf, unitFields } from "./model/inspector";
import { LayerState } from "./model/layers";
import { Playback, type Speed } from "./model/playback";
import { displayProjectiles } from "./model/projectiles";
import { displayUnits, type DisplayUnit } from "./model/units";
import { buildArena } from "./scene/arena";
import { disposeTree } from "./scene/dispose";
import { CollisionLayer, RangeLayer } from "./scene/layers/circles";
import type { SceneLayer } from "./scene/layers/layer";
import { ScoresLayer } from "./scene/layers/scores";
import { SteeringLayer } from "./scene/layers/steering";
import { TargetingLayer } from "./scene/layers/targeting";
import { UnwalkableLayer } from "./scene/layers/unwalkable";
import { ProjectilesView } from "./scene/projectiles";
import { UnitsView } from "./scene/units";
import type { SceneView } from "./scene/view";
import { TraceIndex } from "./trace/index";
import type { Trace } from "./trace/types";
import type { EventLogUi } from "./ui/eventLog";
import type { InspectorUi } from "./ui/inspector";
import type { LayersPanel } from "./ui/layersPanel";
import type { TimelineUi } from "./ui/timeline";

/** Events listed in the log: enough to scroll back a few seconds of a 100v100 battle. */
const LOG_LIMIT = 300;
/** While playing, the inspector and the log are rebuilt at most this often (the hash every tick). */
const PANEL_REFRESH_MS = 100;

export interface Panels {
    readonly timeline: TimelineUi;
    readonly inspector: InspectorUi;
    readonly log: EventLogUi;
    readonly layers: LayersPanel;
    readonly hash: HTMLElement;
    readonly info: HTMLElement;
}

export class Session {
    private readonly index: TraceIndex;
    private readonly playback: Playback;
    private readonly layers: LayerState;
    private readonly root = new Group();
    private readonly unitsView: UnitsView;
    private readonly projectilesView: ProjectilesView;
    private readonly sceneLayers: readonly SceneLayer[];
    private selected: number | null = null;
    private following = false;
    private units: readonly DisplayUnit[] = [];
    private lastPanelRefresh = -Infinity;

    constructor(
        trace: Trace,
        fileName: string,
        private readonly view: SceneView,
        private readonly panels: Panels,
    ) {
        this.index = new TraceIndex(trace);
        this.playback = new Playback(this.index.firstTick, this.index.lastTick);
        this.layers = new LayerState(this.index.hasDebug);
        // A reduce, not Math.max(...): a long trace has more ticks than a call has arguments.
        const most = (count: (line: Trace["ticks"][number]) => number): number =>
            trace.ticks.reduce((max, line) => Math.max(max, count(line)), 1);
        this.unitsView = new UnitsView(most((line) => line.u.length));
        this.projectilesView = new ProjectilesView(most((line) => line.p.length));
        const arena = trace.header.arena;
        this.sceneLayers = [
            new TargetingLayer(),
            new RangeLayer(),
            new CollisionLayer(),
            new UnwalkableLayer(arena),
            new SteeringLayer(),
            new ScoresLayer(),
        ];
        this.root.add(buildArena(arena), this.unitsView.group, this.projectilesView.group);
        for (const layer of this.sceneLayers) this.root.add(layer.object);
        view.scene.add(this.root);
        view.overview(arena);

        const { header } = trace;
        const debug = this.index.hasDebug ? "debug" : "no debug lines";
        panels.info.textContent = `${fileName} · ${header.scenario.id} · seed ${String(header.seed)} · engine ${header.engineVersion} · ${debug}`;
        panels.timeline.reset(
            this.index.firstTick,
            this.index.lastTick,
            this.index.deaths,
            (tick) => {
                this.seek(tick);
            },
        );
        panels.layers.render(this.layers, () => {
            this.draw();
        });
        this.draw();
        this.refreshPanels();
    }

    /** Called every animation frame with the time since the previous one. */
    frame(frameMs: number): void {
        const changed = this.playback.advance(frameMs);
        this.draw();
        if (changed) this.refreshPanels();
    }

    togglePlay(): void {
        this.playback.togglePlay();
        this.refreshPanels();
    }

    step(delta: number): void {
        this.playback.step(delta);
        this.draw();
        this.refreshPanels();
    }

    seek(tick: number): void {
        this.playback.seek(tick);
        this.draw();
        this.refreshPanels();
    }

    setSpeed(speed: Speed): void {
        this.playback.setSpeed(speed);
    }

    select(id: number | undefined): void {
        this.selected = id ?? null;
        if (id === undefined) this.view.follow(undefined);
        this.draw();
        this.refreshInspector();
    }

    /** The unit under the ray, if any. */
    pick(raycaster: Raycaster): number | undefined {
        return this.unitsView.pick(raycaster);
    }

    setFollowing(following: boolean): void {
        this.following = following;
        if (!following) this.view.follow(undefined);
    }

    topView(): void {
        this.view.topView(this.index.header.arena);
    }

    refreshLog(): void {
        const tick = this.playback.tick;
        this.panels.log.render(
            logEntries(this.index.events, tick, this.panels.log.filter, LOG_LIMIT),
            tick,
        );
    }

    dispose(): void {
        disposeTree(this.root);
    }

    private draw(): void {
        const { tick, fraction } = this.playback;
        this.units = displayUnits(this.index, tick, fraction);
        this.unitsView.update(this.units, this.view.camera, this.selected);
        this.projectilesView.update(displayProjectiles(this.index, tick, fraction));
        const frame = { units: this.units, debug: this.index.debugAt(tick) };
        for (const layer of this.sceneLayers) {
            layer.object.visible = this.layers.isOn(layer.id);
            if (layer.object.visible) layer.update(frame);
        }
        if (this.following && this.selected !== null) {
            this.view.follow(this.units.find((unit) => unit.id === this.selected)?.pose);
        }
    }

    private refreshPanels(tickChanged = true): void {
        const tick = this.playback.tick;
        this.panels.timeline.render({ tick, playing: this.playback.playing });
        if (tickChanged) {
            const line = this.index.tick(tick);
            this.panels.hash.textContent = `t ${String(tick)} · ${line.phase} · h ${line.h}`;
        }
        const now = performance.now();
        if (this.playback.playing && now - this.lastPanelRefresh < PANEL_REFRESH_MS) return;
        this.lastPanelRefresh = now;
        this.refreshInspector();
        this.refreshLog();
    }

    private refreshInspector(): void {
        const id = this.selected;
        if (id === null) {
            this.panels.inspector.render(null);
            return;
        }
        const tick = this.playback.tick;
        const unit = this.index.unitAt(tick, id);
        this.panels.inspector.render({
            id,
            tick,
            fields: unit === undefined ? null : unitFields(unit),
            stateChanges: this.index.stateChanges(id),
            decision: decisionOf(this.index.debugAt(tick), id),
        });
    }
}
