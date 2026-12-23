// Timeline (docs/visualizer.md §Ligne de temps): play and pause, speed ×0.25 to ×8, ±1 tick
// (arrow keys), jump to a tick, `Died` markers on the bar.

import type { Death } from "../trace/index";
import { markerPercent } from "../model/labels";
import { SPEEDS, type Speed } from "../model/playback";
import { byId, create } from "./dom";

export interface TimelineActions {
    togglePlay(): void;
    step(delta: number): void;
    seek(tick: number): void;
    setSpeed(speed: Speed): void;
}

export interface TimelineState {
    readonly tick: number;
    readonly playing: boolean;
}

export class TimelineUi {
    private readonly play = byId("play", HTMLButtonElement);
    private readonly scrub = byId("scrub", HTMLInputElement);
    private readonly tickInput = byId("tick-input", HTMLInputElement);
    private readonly total = byId("tick-total", HTMLSpanElement);
    private readonly markers = byId("markers", HTMLDivElement);
    private readonly speed = byId("speed", HTMLSelectElement);

    constructor(actions: TimelineActions) {
        for (const speed of SPEEDS) {
            const option = create("option", `×${String(speed)}`);
            option.value = String(speed);
            option.selected = speed === 1;
            this.speed.append(option);
        }
        // Each button gives the focus back, so that Space and the arrows stay timeline keys.
        const onClick = (id: string, action: () => void): void => {
            const button = byId(id, HTMLButtonElement);
            button.addEventListener("click", () => {
                action();
                button.blur();
            });
        };
        onClick("play", () => {
            actions.togglePlay();
        });
        onClick("step-back", () => {
            actions.step(-1);
        });
        onClick("step-forward", () => {
            actions.step(1);
        });
        this.scrub.addEventListener("input", () => {
            actions.seek(Number(this.scrub.value));
        });
        this.tickInput.addEventListener("change", () => {
            actions.seek(Number(this.tickInput.value));
        });
        this.speed.addEventListener("change", () => {
            const speed = SPEEDS.find((s) => String(s) === this.speed.value);
            if (speed !== undefined) actions.setSpeed(speed);
        });
        document.addEventListener("keydown", (event) => {
            if (
                event.target instanceof HTMLInputElement ||
                event.target instanceof HTMLSelectElement
            )
                return;
            if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
                event.preventDefault();
                actions.step(event.key === "ArrowLeft" ? -1 : 1);
            } else if (event.key === " ") {
                event.preventDefault();
                actions.togglePlay();
            }
        });
    }

    /** Sets the range of a newly loaded trace and its `Died` markers. */
    reset(
        firstTick: number,
        lastTick: number,
        deaths: readonly Death[],
        onMarker: (tick: number) => void,
    ): void {
        for (const input of [this.scrub, this.tickInput]) {
            input.min = String(firstTick);
            input.max = String(lastTick);
        }
        this.total.textContent = `/ ${String(lastTick)}`;
        this.markers.replaceChildren();
        for (const death of deaths) {
            const marker = create("button", "", "marker");
            marker.style.left = `${String(markerPercent(death.t, firstTick, lastTick))}%`;
            marker.title = `Died #${String(death.unitId)} at tick ${String(death.t)}`;
            marker.addEventListener("click", () => {
                onMarker(death.t);
            });
            this.markers.append(marker);
        }
    }

    render(state: TimelineState): void {
        this.play.textContent = state.playing ? "Pause" : "Play";
        this.scrub.value = String(state.tick);
        if (document.activeElement !== this.tickInput) this.tickInput.value = String(state.tick);
    }
}
