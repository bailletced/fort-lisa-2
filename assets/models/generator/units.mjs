// The numbers a model must respect, read from data/units/*.yaml: clip lengths, impact ticks and walking speed.
import { readFileSync } from 'node:fs';

export const TICKS_PER_SECOND = 20;
export const seconds = (ticks) => Math.round((ticks / TICKS_PER_SECOND) * 100) / 100;

/** Reads the few scalar keys the clips depend on; each unit has one ability in J1. */
export function unitNumbers(id) {
  const yaml = readFileSync(new URL(`../../../data/units/${id}.yaml`, import.meta.url), 'utf8');
  const number = (key, { ofUnit = false, fallback } = {}) => {
    // A key of the unit starts its line; the same name inside an ability is another number (a projectile's `speed`).
    const found = [...yaml.matchAll(new RegExp(`${ofUnit ? '^' : '\\b'}${key}:\\s*([\\d.]+)`, 'gm'))];
    if (found.length > 1) throw new Error(`${id}.yaml: ${key} appears ${found.length} times`);
    if (found.length === 0 && fallback === undefined) throw new Error(`${id}.yaml: no ${key}`);
    return found.length === 0 ? fallback : Number(found[0][1]);
  };
  return {
    windupTicks: number('windupTicks'),
    attackTicks: number('windupTicks') + number('recoverTicks'),
    deathTicks: number('deathTicks', { ofUnit: true, fallback: 30 }), // default of docs/data-formats.md §Unité
    /** Blockbench units (1/16 block) per second. */
    speed: number('speed', { ofUnit: true }) * 16,
  };
}
