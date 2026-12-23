import { describe, expect, it } from "vitest";
import { Playback, SPEEDS, TICK_MS } from "../src/model/playback";

describe("Playback", () => {
    it("starts paused at the first tick", () => {
        const playback = new Playback(5, 100);

        expect(playback.tick).toBe(5);
        expect(playback.playing).toBe(false);
        expect(playback.advance(1000)).toBe(false);
    });

    it("plays 20 ticks per second at ×1", () => {
        const playback = new Playback(0, 100);
        playback.play();

        for (let frame = 0; frame < 4; frame++) playback.advance(250);

        expect(playback.tick).toBe(20);
    });

    it("offers speeds from ×0.25 to ×8", () => {
        expect(SPEEDS).toEqual([0.25, 0.5, 1, 2, 4, 8]);
    });

    it("scales the time with the speed", () => {
        const slow = new Playback(0, 100);
        const fast = new Playback(0, 100);
        slow.setSpeed(0.25);
        fast.setSpeed(8);
        slow.play();
        fast.play();

        slow.advance(200);
        fast.advance(200);

        expect(slow.tick).toBe(1);
        expect(fast.tick).toBe(32);
        expect(fast.speed).toBe(8);
    });

    it("reports the fraction between two ticks for the display interpolation", () => {
        const playback = new Playback(0, 100);
        playback.play();

        playback.advance(TICK_MS * 1.5);

        expect(playback.tick).toBe(1);
        expect(playback.fraction).toBeCloseTo(0.5);
    });

    it("does not fast-forward after a long frame (hidden tab)", () => {
        const playback = new Playback(0, 1000);
        playback.play();

        playback.advance(60_000);

        expect(playback.tick).toBe(5);
    });

    it("stops at the last tick", () => {
        const playback = new Playback(0, 3);
        playback.play();

        playback.advance(250);

        expect(playback.tick).toBe(3);
        expect(playback.playing).toBe(false);
        expect(playback.fraction).toBe(0);
    });

    it("plays again from the start once at the last tick", () => {
        const playback = new Playback(0, 3);
        playback.seek(3);

        playback.togglePlay();

        expect(playback.tick).toBe(0);
        expect(playback.playing).toBe(true);
    });

    it("pauses when toggled while playing", () => {
        const playback = new Playback(0, 3);
        playback.play();

        playback.togglePlay();

        expect(playback.playing).toBe(false);
    });

    it("steps one tick and pauses (arrow keys)", () => {
        const playback = new Playback(0, 10);
        playback.play();

        playback.step(1);
        expect(playback.tick).toBe(1);
        expect(playback.playing).toBe(false);
        playback.step(-1);
        playback.step(-1);
        expect(playback.tick).toBe(0);
    });

    it("jumps to a tick, clamped to the trace", () => {
        const playback = new Playback(10, 20);

        playback.seek(15);
        expect(playback.tick).toBe(15);
        playback.seek(99);
        expect(playback.tick).toBe(20);
        playback.seek(-1);
        expect(playback.tick).toBe(10);
    });
});
