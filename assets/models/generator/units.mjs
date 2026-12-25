// The numbers a model must respect, read from data/units/*.yaml: clip lengths, impact ticks and walking speed.
import { readFileSync } from 'node:fs';

export const TICKS_PER_SECOND = 20;
export const seconds = (ticks) => Math.round((ticks / TICKS_PER_SECOND) * 100) / 100;

/**
 * Reads the few scalar keys the clips depend on; `ability` is needed for a unit that has several. Relies on the layout
 * of data/units: one `  - { id: …,` per ability.
 */
export function unitNumbers(id, ability) {
  let yaml = readFileSync(new URL(`../../../data/units/${id}.yaml`, import.meta.url), 'utf8');
  if (ability) {
    const [unit, ...abilities] = yaml.split(/^ {2}- /m);
    const own = abilities.find((text) => text.includes(`id: ${ability},`));
    if (!own) throw new Error(`${id}.yaml: no ability ${ability}`);
    yaml = unit + own;
  }
  // A key of the unit starts its line; the same name inside an ability is another number (a projectile's `speed`).
  const OF_UNIT = '^';
  const OF_CHARGE = 'charge: \\{[^}]*\\b';
  const number = (key, { prefix = '\\b', fallback } = {}) => {
    const found = [...yaml.matchAll(new RegExp(`${prefix}${key}:\\s*([\\d.]+)`, 'gm'))];
    if (found.length > 1) throw new Error(`${id}.yaml: ${key} appears ${found.length} times`);
    if (found.length === 0 && fallback === undefined) throw new Error(`${id}.yaml: no ${key}`);
    return found.length === 0 ? fallback : Number(found[0][1]);
  };
  return {
    windupTicks: number('windupTicks'),
    attackTicks: number('windupTicks') + number('recoverTicks'),
    deathTicks: number('deathTicks', { prefix: OF_UNIT, fallback: 30 }), // default of docs/data-formats.md §Unité
    /** Blockbench units (1/16 block) per second. */
    speed: number('speed', { prefix: OF_UNIT }) * 16,
    /** 0 for an ability that is not a charge. */
    chargeSpeed: number('speed', { prefix: OF_CHARGE, fallback: 0 }) * 16,
    /** Blocks. */
    range: number('range'),
    radius: number('radius', { prefix: OF_UNIT }),
    /** Blocks; 0 for a unit that walks. */
    altitude: number('altitude', { prefix: OF_UNIT, fallback: 0 }),
  };
}
