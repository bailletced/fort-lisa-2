// The arrow: the one the archer nocks, and the projectile model, one bone flying towards +Z, centred on its pivot.
import { cube } from './rig.mjs';

/** Cubes of an arrow lying along Z; its nock is at `nock`, and `sign` is the way it points. */
export function arrowCubes([x, y, nock], sign, length = 14) {
  const along = (a, b) => [nock + sign * a, nock + sign * b].sort((p, q) => p - q);
  const part = (name, material, halfX, halfY, a, b, extra) => {
    const [z0, z1] = along(a, b);
    return cube(name, material, [x - halfX, y - halfY, z0], [x + halfX, y + halfY, z1], extra);
  };
  return [
    part('arrow_shaft', 'yew', 0.3, 0.3, 0, length - 1.8, { light: 0.1 }),
    part('arrow_head', 'steel', 0.7, 0.35, length - 2, length - 0.8, { light: 0.2 }),
    part('arrow_tip', 'steel', 0.3, 0.3, length - 0.8, length, { light: 0.3 }),
    part('arrow_vane', 'feather', 1, 0.12, 0.6, 3.4),
    part('arrow_cock_vane', 'feather', 0.12, 1, 0.6, 3.4),
  ];
}

export function arrow() {
  return {
    name: 'arrow',
    bones: [{ name: 'arrow', origin: [0, 0, 0], cubes: arrowCubes([0, 0, -7], 1) }],
    texture: { size: 64, density: 2 },
    animations: [],
  };
}
