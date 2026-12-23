// Playback state of the timeline: current tick, play/pause, speed (docs/visualizer.md
// §Fonctionnalités: ×0.25 to ×8, ±1 tick, jump to a tick). No DOM, no clock: the caller feeds
// the elapsed time, which keeps it testable.

/** Engine rate: 20 ticks per second (docs/engine.md §2). */
export const TICK_MS = 50;

export const SPEEDS = [0.25, 0.5, 1, 2, 4, 8] as const;
export type Speed = (typeof SPEEDS)[number];

/** A frame longer than this (a hidden tab) does not fast-forward the battle. */
const MAX_FRAME_MS = 250;

export class Playback {
    private current: number;
    private elapsedMs = 0;
    private speedValue: Speed = 1;
    private playingValue = false;

    constructor(
        readonly firstTick: number,
        readonly lastTick: number,
    ) {
        this.current = firstTick;
    }

    get tick(): number {
        return this.current;
    }

    get playing(): boolean {
        return this.playingValue;
    }

    get speed(): Speed {
        return this.speedValue;
    }

    /** How far the display is between `tick` and `tick + 1`, in [0, 1). */
    get fraction(): number {
        return this.elapsedMs / TICK_MS;
    }

    /** Advances by a frame of `frameMs` milliseconds; returns whether the tick changed. */
    advance(frameMs: number): boolean {
        if (!this.playingValue) return false;
        const before = this.current;
        this.elapsedMs += Math.min(Math.max(frameMs, 0), MAX_FRAME_MS) * this.speedValue;
        while (this.elapsedMs >= TICK_MS && this.current < this.lastTick) {
            this.elapsedMs -= TICK_MS;
            this.current += 1;
        }
        if (this.current >= this.lastTick) this.pause();
        return this.current !== before;
    }

    play(): void {
        if (this.current >= this.lastTick) this.current = this.firstTick;
        this.playingValue = true;
    }

    pause(): void {
        this.playingValue = false;
        this.elapsedMs = 0;
    }

    togglePlay(): void {
        if (this.playingValue) this.pause();
        else this.play();
    }

    /** Jumps to a tick (clamped to the trace) and pauses. */
    seek(tick: number): void {
        this.pause();
        this.current = Math.min(this.lastTick, Math.max(this.firstTick, Math.round(tick)));
    }

    /** Moves by `delta` ticks (the arrow keys) and pauses. */
    step(delta: number): void {
        this.seek(this.current + delta);
    }

    setSpeed(speed: Speed): void {
        this.speedValue = speed;
    }
}
