#!/usr/bin/env node
// Regenerates the weapons a player holds (docs/data-formats.md §Armes tenues), from assets/models/generator/held.mjs:
//
//   node assets/held/build-held.mjs
//
// They are item models of the resource pack, not .bbmodel files: no unit wears them, and a client plays no clip on an
// item. HeldWeaponPack turns them, at server start, into one item model per tick of each clip.
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { heldClips, heldWeapons } from '../models/generator/held.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));

function write(path, content) {
  const file = join(HERE, path);
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, Buffer.isBuffer(content) ? content : `${JSON.stringify(content)}\n`);
}

for (const { name, image, used, animation, model, wakes } of heldWeapons()) {
  write(`models/${name}.json`, model);
  for (const [wake, wakeModel] of Object.entries(wakes)) write(`models/${name}_${wake}.json`, wakeModel);
  write(`textures/${name}.png`, image);
  if (animation) write(`textures/${name}.png.mcmeta`, animation);
  console.log(`${name}: ${model.elements.length} cubes, texture ${Math.round(used * 100)} % used`);
}
write('clips.json', heldClips());
