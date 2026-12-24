// Small vector, rotation and easing helpers. A rotation is a row-major 3×3 matrix (array of 9); Euler angles are the
// degrees Blockbench and WSEE use, applied X, then Y, then Z (matrix Rz·Ry·Rx).
const DEG = Math.PI / 180;

export const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
export const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
export const scale = (a, s) => [a[0] * s, a[1] * s, a[2] * s];
export const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
export const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
export const length = (a) => Math.sqrt(dot(a, a));
export const normalize = (a) => scale(a, 1 / (length(a) || 1));
export const clamp = (v, lo, hi) => Math.max(lo, Math.min(hi, v));

export const IDENTITY = [1, 0, 0, 0, 1, 0, 0, 0, 1];

export function multiply(a, b) {
  const m = [];
  for (let r = 0; r < 3; r += 1) {
    for (let c = 0; c < 3; c += 1) m.push(a[r * 3] * b[c] + a[r * 3 + 1] * b[c + 3] + a[r * 3 + 2] * b[c + 6]);
  }
  return m;
}
export const transpose = (m) => [m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]];
export const rotate = (m, v) => [
  m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
  m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
  m[6] * v[0] + m[7] * v[1] + m[8] * v[2],
];
/** The rotation whose local X, Y and Z axes are the given vectors. */
export const fromAxes = (x, y, z) => [x[0], y[0], z[0], x[1], y[1], z[1], x[2], y[2], z[2]];

export function fromEuler([x, y, z]) {
  const [cx, sx, cy, sy, cz, sz] = [x, y, z].flatMap((v) => [Math.cos(v * DEG), Math.sin(v * DEG)]);
  return [
    cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx,
    sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx,
    -sy, cy * sx, cy * cx,
  ];
}

/** Euler angles of `m`: of the equivalent triplets, the closest to `near`, so that a sampled clip never jumps. */
export function toEuler(m, near = [0, 0, 0]) {
  const y = Math.asin(clamp(-m[6], -1, 1)) / DEG;
  const x = Math.atan2(m[7], m[8]) / DEG;
  const z = Math.atan2(m[3], m[0]) / DEG;
  const unwrap = (angles) => angles.map((v, i) => v + 360 * Math.round((near[i] - v) / 360));
  const distance = (angles) => angles.reduce((sum, v, i) => sum + Math.abs(v - near[i]), 0);
  const [a, b] = [unwrap([x, y, z]), unwrap([x + 180, 180 - y, z + 180])];
  return distance(a) <= distance(b) ? a : b;
}

/** The orientation of a held object: its local -Z along `direction`, its local +Y as close as possible to `up`. */
export function aim(direction, up) {
  const z = normalize(scale(direction, -1));
  const x = normalize(cross(up, z));
  return fromAxes(x, cross(z, x), z);
}

const EASINGS = {
  linear: (t) => t,
  in: (t) => t * t,
  out: (t) => 1 - (1 - t) * (1 - t),
  inOut: (t) => t * t * (3 - 2 * t),
};
const mix = (a, b, t) => (Array.isArray(a) ? a.map((v, i) => mix(v, b[i], t)) : a + (b - a) * t);

/** A value (number or nested arrays) keyed over time: `[[time, value, easing towards this key = inOut], …]`.
 * Throws on unordered times: a phase that no longer fits a retuned windup would otherwise give a silently broken clip. */
export function track(keys) {
  if (keys.some(([t], i) => i > 0 && t <= keys[i - 1][0])) throw new Error(`keys out of order: ${keys.map(([t]) => t)}`);
  return (time) => valueAt(keys, time);
}

function valueAt(keys, time) {
  const next = keys.findIndex(([t]) => t >= time - 1e-9);
  if (next === 0) return keys[0][1];
  if (next < 0) return keys[keys.length - 1][1];
  const [t0, from] = keys[next - 1];
  const [t1, to, easing = 'inOut'] = keys[next];
  return mix(from, to, EASINGS[easing](clamp((time - t0) / (t1 - t0), 0, 1)));
}

/** Deterministic noise in [-1, 1] for a text key. */
export function noise(key) {
  let h = 2166136261;
  for (let i = 0; i < key.length; i += 1) h = Math.imul(h ^ key.charCodeAt(i), 16777619);
  h = Math.imul(h ^ (h >>> 15), 2246822507);
  h = Math.imul(h ^ (h >>> 13), 3266489909);
  return ((h ^ (h >>> 16)) >>> 0) / 2147483648 - 1;
}
