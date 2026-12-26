// Paints the texture of a model: one opaque atlas with one region per distinct face, drawn from a material (colour
// ramp, grain, pattern) and an optional decal. Mirrored and repeated cubes share their regions.
import { deflateSync, crc32 } from 'node:zlib';
import { clamp, noise } from './math.mjs';

const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
const ramp = (...hexes) => hexes.map(rgb);

// Patterns return a brightness offset for the pixel (x, y) of a w×h face.
const weave = (x, y) => ((x + y) % 2 === 0 ? 0.05 : -0.05);
const folds = (x, y, w) => 0.06 * Math.sin((x / Math.max(w, 6)) * Math.PI * 3 + 0.9 * Math.sin(y * 0.35));
const rings = (x, y) => ((x + (y % 2)) % 2 === 0 ? 0.17 : -0.17);
const quilt = (x, y) => (x % 4 === 0 ? -0.24 : 0) + (x % 4 === 2 ? 0.1 : 0) + (y % 5 === 0 ? -0.1 : 0);
const grain = (x, y, w, h, key) => 0.16 * noise(`${key}|${w > h ? y : x}`) + (noise(`${key}k${x},${y}`) > 0.93 ? -0.2 : 0);
const strands = (x, y, w, h, key) => 0.2 * noise(`${key}|${x},${Math.floor((y + (x % 3)) / 3)}`);
const blotches = (x, y, w, h, key) => 0.13 * noise(`${key}|${Math.floor((x + (y % 2)) / 3)},${Math.floor(y / 3)}`);
const barbs = (x, y) => ((x + y) % 3 === 0 ? -0.16 : 0.05);

/** noise: grain amplitude; gradient: how much a vertical face darkens downwards; bevel: lit top and dark bottom edge. */
const MATERIALS = {
  steel: { ramp: ramp('#262b33', '#47505b', '#717c88', '#9ea9b3', '#ccd4da', '#f4f7f8'), noise: 0.05, gradient: 0.3, bevel: 0.2 },
  darkSteel: { ramp: ramp('#1b1e24', '#30363e', '#4a525c', '#68727d', '#8b959f', '#b4bcc3'), noise: 0.07, gradient: 0.25, bevel: 0.18 },
  mail: { ramp: ramp('#1f2329', '#363c45', '#535b65', '#747d87', '#98a1aa', '#bcc4ca'), noise: 0.05, gradient: 0.15, pattern: rings },
  brass: { ramp: ramp('#4a3010', '#7a5419', '#a87a27', '#cfa03c', '#ebc667', '#fbeaa8'), noise: 0.05, gradient: 0.25, bevel: 0.18 },
  cloth: { ramp: ramp('#847e72', '#a49d8f', '#c2bbac', '#dad4c6', '#ebe6db', '#f8f5ee'), noise: 0.04, gradient: 0.15, pattern: folds },
  azure: { ramp: ramp('#0d1f4a', '#173470', '#234c9a', '#3567c0', '#5a8bdc', '#93b8f2'), noise: 0.04, gradient: 0.15, pattern: folds },
  crimson: { ramp: ramp('#33090b', '#561013', '#7f1a1c', '#a52a28', '#c64a42', '#e2847a'), noise: 0.04, gradient: 0.15, pattern: folds },
  gambeson: { ramp: ramp('#4a3a22', '#6d5733', '#8f7547', '#ae9260', '#c8b07f', '#e0cda3'), noise: 0.06, gradient: 0.2, pattern: quilt },
  wool: { ramp: ramp('#1c2a1b', '#2b3f28', '#3d5736', '#527047', '#6d8a5c', '#8ea67a'), noise: 0.05, gradient: 0.2, pattern: (x, y, w) => folds(x, y, w) + weave(x, y) * 0.6 },
  linen: { ramp: ramp('#3e2f22', '#58452f', '#745d40', '#8f7552', '#a88f69', '#c1aa86'), noise: 0.04, gradient: 0.25, pattern: (x, y, w) => folds(x, y, w) + weave(x, y) * 0.5 },
  hose: { ramp: ramp('#1e1a18', '#302a26', '#453c35', '#5b5046', '#73665a', '#8d8072'), noise: 0.05, gradient: 0.25, pattern: folds },
  leather: { ramp: ramp('#2b190d', '#452a15', '#633e20', '#83552e', '#a27042', '#c0905f'), noise: 0.09, gradient: 0.2, bevel: 0.1 },
  darkLeather: { ramp: ramp('#170f0a', '#291b11', '#3e2a1b', '#543a26', '#6e4f36', '#8a694b'), noise: 0.08, gradient: 0.2, bevel: 0.1 },
  wood: { ramp: ramp('#33200f', '#50341a', '#704b27', '#906537', '#b0834d', '#cda56f'), noise: 0.05, gradient: 0.1, pattern: grain },
  yew: { ramp: ramp('#4a2510', '#74401b', '#9d5e29', '#c2803c', '#dea45c', '#f1c98a'), noise: 0.04, gradient: 0.05, pattern: grain },
  skin: { ramp: ramp('#6b3f2a', '#925b3e', '#b97c58', '#d59c76', '#e6b793', '#f3d1b4'), noise: 0.04, gradient: 0.2 },
  hair: { ramp: ramp('#1d120b', '#322014', '#4a301e', '#63432b', '#7d583a', '#99714e'), noise: 0.04, gradient: 0.15, pattern: strands },
  feather: { ramp: ramp('#8b2a22', '#a83a2e', '#c34e3d', '#d96a55', '#ea8d78', '#f6b5a4'), noise: 0.04, gradient: 0, pattern: barbs },
  harpyPlume: { ramp: ramp('#2a1a12', '#4a2e1d', '#6f472b', '#96653d', '#bd8a57', '#dfb884'), noise: 0.05, gradient: 0.1, pattern: barbs },
  crowPlume: { ramp: ramp('#07080c', '#10131b', '#1b202c', '#2a3142', '#3f4a62', '#5d6b88'), noise: 0.05, gradient: 0.1, pattern: barbs },
  string: { ramp: ramp('#b9b19c', '#cfc8b4', '#e2dcca', '#efeadb', '#f8f5ea', '#ffffff'), noise: 0.02, gradient: 0 },
  bone: { ramp: ramp('#6f6046', '#94835f', '#b7a67f', '#d3c5a1', '#e8ddc1', '#f7f1df'), noise: 0.05, gradient: 0.35 },
  trollSkin: { ramp: ramp('#26301f', '#3b4a2e', '#546740', '#708555', '#8fa26e', '#b0be8e'), noise: 0.06, gradient: 0.25, pattern: blotches },
  trollBelly: { ramp: ramp('#4a4a2f', '#69683f', '#878554', '#a5a16c', '#bfba87', '#d8d3a8'), noise: 0.06, gradient: 0.3, pattern: blotches },
  fur: { ramp: ramp('#1f1610', '#35271b', '#4e3a28', '#6a5138', '#876b4c', '#a58a68'), noise: 0.06, gradient: 0.25, pattern: strands },
  dark: { ramp: ramp('#0b0a0a', '#100e0e', '#161313', '#1d1919', '#262020', '#302828'), noise: 0.04, gradient: 0 },
  horseCoat: { ramp: ramp('#08090c', '#101218', '#1a1d25', '#262a34', '#353a46', '#4a505e'), noise: 0.05, gradient: 0.25, pattern: (x, y, w, h, key) => 0.6 * strands(x, y, w, h, key) },
  mane: { ramp: ramp('#050507', '#0c0d11', '#15171d', '#20232b', '#2f333d', '#444956'), noise: 0.05, gradient: 0.2, pattern: strands },
  shroud: { ramp: ramp('#070709', '#0f0f13', '#19191f', '#24242c', '#32323c', '#454551'), noise: 0.05, gradient: 0.3, pattern: (x, y, w) => 1.6 * folds(x, y, w) },
  blackIron: { ramp: ramp('#0d0f13', '#1b1f26', '#2c323b', '#434b56', '#626c78', '#8d98a4'), noise: 0.08, gradient: 0.25, bevel: 0.25 },
  paleSteel: { ramp: ramp('#2c3a42', '#50666f', '#7d989f', '#a9c3c6', '#d2e4e3', '#f4fffc'), noise: 0.05, gradient: 0.1, bevel: 0.2 },
  glint: { ramp: ramp('#3fb3b8', '#6fd6d4', '#9beee6', '#c4fbf2', '#e4fffa', '#ffffff'), noise: 0.02, gradient: 0 },
  gloom: { ramp: ramp('#0a0b10', '#151720', '#222633', '#333949', '#4a5265', '#6a7389'), noise: 0.09, gradient: 0.25, pattern: strands },
  flame: { ramp: ramp('#e8862a', '#f5a63c', '#fcc458', '#ffdf80', '#fff1b4', '#fffbe6'), noise: 0.05, gradient: -0.6 },
  dread: { ramp: ramp('#07060b', '#120f1c', '#211b33', '#372e55', '#5a4f86', '#8f86bd'), noise: 0.12, gradient: -0.5, pattern: strands },
  mouth: { ramp: ramp('#1d0808', '#300f0e', '#481917', '#612522', '#7c3732', '#964e47'), noise: 0.05, gradient: 0.2 },
};

const FACE_LIGHT = { north: 0.03, south: -0.03, east: 0, west: 0, up: 0.14, down: -0.24 };
/** The size in units of a face seen from outside: [width, height]. */
const FACE_SIZE = {
  north: ([x, y]) => [x, y], south: ([x, y]) => [x, y], east: ([, y, z]) => [z, y], west: ([, y, z]) => [z, y],
  up: ([x, , z]) => [x, z], down: ([x, , z]) => [x, z],
};

function colour(material, value) {
  const { ramp: stops } = material;
  // Quantised to a few tones per stop: reads as pixel art, and compresses well.
  const position = Math.round(clamp(value, 0, 1) * (stops.length - 1) * 3) / 3;
  const i = Math.min(Math.floor(position), stops.length - 2);
  return stops[i].map((c, k) => Math.round(c + (stops[i + 1][k] - c) * (position - i)));
}

function paintFace(cube, face, w, h, key) {
  const material = MATERIALS[cube.material];
  if (!material) throw new Error(`unknown material ${cube.material}`);
  const vertical = face !== 'up' && face !== 'down';
  const pixels = [];
  for (let y = 0; y < h; y += 1) {
    for (let x = 0; x < w; x += 1) {
      let v = 0.55 + FACE_LIGHT[face] + (cube.light ?? 0) + material.noise * noise(`${key}|${x},${y}`);
      if (vertical) v += material.gradient * (0.5 - (y + 0.5) / h);
      v += material.pattern?.(x, y, w, h, key) ?? 0;
      if (material.bevel && w > 2 && h > 2) {
        if (y === 0) v += material.bevel;
        else if (y === h - 1) v -= material.bevel;
        if (x === 0 || x === w - 1) v -= material.bevel * 0.4;
      }
      pixels.push(colour(material, v));
    }
  }
  const set = (x, y, materialName, value) => {
    if (x >= 0 && y >= 0 && x < w && y < h) pixels[y * w + x] = colour(MATERIALS[materialName], value);
  };
  cube.decal?.({ face, w, h, set });
  return pixels;
}

/** Decal from text: one letter per pixel, looked up in `legend` ([material, brightness]); a dot keeps the material. */
export const drawing = (rows, legend) => ({ set }) => {
  rows.forEach((row, y) => [...row].forEach((letter, x) => letter !== '.' && set(x, y, ...legend[letter])));
};

/** Decal: a rivet near each corner of the vertical faces. */
export const rivets = ({ face, w, h, set }) => {
  if (face === 'up' || face === 'down' || w < 5 || h < 4) return;
  for (const [x, y] of [[1, 1], [w - 2, 1], [1, h - 2], [w - 2, h - 2]]) set(x, y, 'steel', 1);
};

/** Places the regions (sets `x`, `y`), tallest first, each where it sticks out the least; returns the height used, 0..1. */
function pack(regions, size) {
  const skyline = new Array(size).fill(0);
  for (const region of regions.sort((a, b) => b.h - a.h || b.w - a.w || (a.key < b.key ? -1 : 1))) {
    const { w, h } = region;
    let [x, y] = [0, Infinity];
    for (let left = 0; left + w <= size; left += 1) {
      const top = Math.max(...skyline.slice(left, left + w));
      if (top < y) [x, y] = [left, top];
    }
    if (y + h > size) throw new Error(`the faces do not fit a ${size}×${size} texture: lower the density`);
    skyline.fill(y + h, x, x + w);
    Object.assign(region, { x, y });
  }
  return Math.max(...skyline) / size;
}

/** Paints all the cubes; returns the PNG as a data URL and sets `cube.uv` (per face, in pixels). */
export function paintAtlas(cubes, { size, density }) {
  const regions = new Map();
  const regionsOf = new Map();
  for (const cube of cubes) {
    const dimensions = cube.to.map((v, i) => v - cube.from[i]);
    const faces = {};
    for (const [face, faceSize] of Object.entries(FACE_SIZE)) {
      const [w, h] = faceSize(dimensions).map((v) => Math.max(1, Math.round(v * density)));
      // Same name, material and size: same picture (left and right limbs, both faces of a plate).
      const side = cube.decal ? face : { south: 'north', west: 'east' }[face] ?? face;
      const key = [cube.name, cube.material, cube.light ?? 0, side, w, h].join('/');
      if (!regions.has(key)) regions.set(key, { key, w, h, pixels: paintFace(cube, side, w, h, key) });
      faces[face] = regions.get(key);
    }
    regionsOf.set(cube, faces);
  }
  const used = pack([...regions.values()], size);
  const atlas = new Uint8Array(size * size * 3).fill(96);
  for (const { x, y, w, pixels } of regions.values()) {
    pixels.forEach((c, i) => atlas.set(c, ((y + Math.floor(i / w)) * size + x + (i % w)) * 3));
  }
  // A hair inside the region, so that a face never samples its neighbour.
  const inset = 0.02;
  for (const cube of cubes) {
    cube.uv = {};
    for (const [face, r] of Object.entries(regionsOf.get(cube))) cube.uv[face] = [r.x + inset, r.y + inset, r.x + r.w - inset, r.y + r.h - inset];
  }
  return { dataUrl: `data:image/png;base64,${png(atlas, size).toString('base64')}`, used };
}

function png(pixels, size) {
  const chunk = (type, data) => {
    const body = Buffer.concat([Buffer.from(type, 'latin1'), data]);
    const [head, tail] = [Buffer.alloc(4), Buffer.alloc(4)];
    head.writeUInt32BE(data.length);
    tail.writeUInt32BE(crc32(body));
    return Buffer.concat([head, body, tail]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header.set([8, 2, 0, 0, 0], 8); // 8 bits per channel, RGB
  const rows = [];
  for (let y = 0; y < size; y += 1) rows.push(Buffer.from([0]), Buffer.from(pixels.subarray(y * size * 3, (y + 1) * size * 3)));
  const signature = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  return Buffer.concat([signature, chunk('IHDR', header), chunk('IDAT', deflateSync(Buffer.concat(rows), { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}
