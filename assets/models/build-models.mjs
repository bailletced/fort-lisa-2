#!/usr/bin/env node
// Regenerates the unit models and the arrow in the real Blockbench, through scripts/bbview.mjs (ADR 0021, host only):
//
//   node assets/models/build-models.mjs [footman|archer|pikeman|troll|arrow …]     (default: all)
//
// Every model is described in generator/ as data (bones, cubes) and pose functions (clips), then built with
// Blockbench's own API and saved by Blockbench, so the .bbmodel is exactly what Blockbench (and WSEE) read. UUIDs are
// replaced by stable ones derived from the model name, so regenerating an unchanged model is a no-op diff.
//
// Conventions (Blockbench units: 16 px = 1 block, Y up, feet at y = 0):
// - a unit faces north (-Z) and its right side is +X; the arrow alone flies towards +Z;
// - rotation x > 0 swings a hanging limb forward and tilts an upright bone backward; y > 0 turns to the left;
//   z > 0 rolls towards the left (raises the right arm sideways);
// - clip lengths, impact ticks and walking speed come from data/units/*.yaml: an attack lasts windupTicks +
//   recoverTicks, since RECOVER keeps playing it (engine.md §5.6), and strikes (or releases) on a keyframe at exactly
//   windupTicks (CLAUDE.md rule 6); death lasts deathTicks and holds its last pose; hit is a 0.3 s flinch;
// - what WSEE imposes: no reserved bone name (ADR 0015); the same scale on the three axes of a bone, since its display
//   scales after rotating. Cubes turn about one axis at most: the order of several was never checked in a client;
// - cloth is left neutral (`cloth` material): it is what a team colour will tint.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { archer } from './generator/archer.mjs';
import { arrow } from './generator/arrow.mjs';
import { footman } from './generator/footman.mjs';
import { paintAtlas } from './generator/painter.mjs';
import { pikeman } from './generator/pikeman.mjs';
import { troll } from './generator/troll.mjs';
import { TICKS_PER_SECOND } from './generator/units.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));
const BBVIEW = join(HERE, '..', '..', 'scripts', 'bbview.mjs');
const MODELS = { footman, archer, pikeman, troll, arrow };

/** Runs inside Blockbench (serialised with toString): builds the project from the spec. */
async function buildInBlockbench(spec) {
  for (const project of ModelProject.all.slice()) await project.close(true);
  newProject(Formats.free);
  Project.name = spec.name;
  Project.box_uv = false;
  Project.texture_width = spec.textureSize;
  Project.texture_height = spec.textureSize;
  const texture = new Texture({ name: `${spec.name}.png` }).fromDataURL(spec.textureUrl).add(false);
  // The texture reads its size when its image loads. No timer: Blockbench throttles them when its window is hidden.
  await texture.img.decode();
  const groups = {};
  spec.bones.forEach((bone, index) => {
    const group = new Group({ name: bone.name, origin: bone.origin });
    if (bone.parent) group.addTo(groups[bone.parent]);
    group.init();
    groups[bone.name] = group;
    for (const c of bone.cubes) {
      const faces = {};
      for (const side of Object.keys(c.uv)) faces[side] = { uv: c.uv[side], texture: texture.uuid };
      // `color` is only the outliner marker; fixed per bone, otherwise Blockbench picks one at random.
      new Cube({ name: c.name, from: c.from, to: c.to, origin: c.origin ?? bone.origin, rotation: c.rotation ?? [0, 0, 0], color: index % 8, autouv: 0, faces })
        .addTo(group)
        .init();
    }
  });
  for (const clip of spec.animations) {
    const animation = new Animation({ name: clip.name, length: clip.length, loop: clip.loop, snapping: spec.ticksPerSecond }).add(false);
    for (const [boneName, channels] of Object.entries(clip.bones)) {
      const animator = animation.getBoneAnimator(groups[boneName]);
      for (const [channel, keys] of Object.entries(channels)) {
        for (const [time, x, y, z] of keys) {
          animator.addKeyframe({ channel, time, interpolation: 'linear', data_points: [{ x, y, z }] });
        }
      }
    }
  }
  Canvas.updateAll();
  return { bones: Group.all.length, cubes: Cube.all.length, clips: Animation.all.map((a) => `${a.name}:${a.length}`) };
}

/** Replaces Blockbench's random UUIDs, in order of first appearance, by ones derived from the model name. */
function stableUuids(json, name) {
  const map = new Map();
  return json.replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g, (uuid) => {
    if (!map.has(uuid)) {
      const h = createHash('sha256').update(`${name}#${map.size}`).digest('hex');
      map.set(uuid, `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20, 32)}`);
    }
    return map.get(uuid);
  });
}

/** What Blockbench would accept but WSEE would show wrong, or not at all. */
function checkForWsee({ name, bones, animations }) {
  const names = bones.map((bone) => bone.name);
  const reserved = names.filter((bone) => /hitbox|vfx|seat|^nametag$|^tag_name$/.test(bone));
  if (reserved.length > 0) throw new Error(`${name}: bone names reserved by WSEE: ${reserved}`);
  if (new Set(names).size !== names.length) throw new Error(`${name}: duplicate bone name`);
  for (const { cubes } of bones) {
    for (const { name: cubeName, rotation = [], from, to } of cubes) {
      if (rotation.filter((angle) => angle !== 0).length > 1) throw new Error(`${name}: ${cubeName} turns about several axes`);
      if (from.some((v, i) => v >= to[i])) throw new Error(`${name}: ${cubeName} is inside out`);
    }
  }
  for (const clip of animations) {
    for (const { scale = [] } of Object.values(clip.bones)) {
      if (scale.some(([, x, y, z]) => x !== y || y !== z)) throw new Error(`${name}: ${clip.name} scales unevenly`);
    }
  }
}

const wanted = process.argv.slice(2);
for (const name of wanted.length > 0 ? wanted : Object.keys(MODELS)) {
  const make = MODELS[name];
  if (!make) throw new Error(`unknown model ${name}; known: ${Object.keys(MODELS)}`);
  const { bones, animations, texture } = make();
  checkForWsee({ name, bones, animations });
  const { dataUrl, used } = paintAtlas(bones.flatMap((bone) => bone.cubes), texture);
  const spec = { name, bones, animations, textureSize: texture.size, textureUrl: dataUrl, ticksPerSecond: TICKS_PER_SECOND };
  const summary = execFileSync('node', [BBVIEW, 'eval', `(${buildInBlockbench.toString()})(${JSON.stringify(spec)})`], { encoding: 'utf8' });
  const out = join(HERE, `${name}.bbmodel`);
  execFileSync('node', [BBVIEW, 'save', out]);
  const model = JSON.parse(stableUuids(readFileSync(out, 'utf8'), name));
  writeFileSync(out, `${JSON.stringify(model)}\n`);
  console.log(`${name}: ${summary.replace(/\s+/g, ' ').trim()} texture ${Math.round(used * 100)} % used`);
}
