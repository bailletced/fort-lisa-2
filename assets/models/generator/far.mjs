// The far version of a unit model: what the server shows of the units that are not among the nearest ones (ADR 0026). A
// client pays for each displayed bone and each face at every frame, so it keeps a few bones and their large cubes. The
// skeleton and the clips are those of the full model: a kept bone moves exactly as there, and a limb no longer bends.

const LIMBS = ['hips', 'upper_arm_right', 'upper_arm_left', 'thigh_right', 'thigh_left'];
const FLYING = ['body', 'head', 'wing_right', 'wing_left', 'wing_tip_right', 'wing_tip_left'];

/**
 * By unit, the bones `kept`: the others hand their cubes over to the nearest kept bone above them, but the `dropped`
 * ones, which lose them.
 */
const FAR = {
  // Straight, the arm behind the shield would stick out of it.
  footman: { kept: [...LIMBS, 'sword', 'shield'], dropped: ['forearm_left', 'hand_left'] },
  archer: { kept: [...LIMBS, 'bow'], dropped: ['arrow_nocked', 'bowstring', 'bowstring_lower'] },
  pikeman: { kept: [...LIMBS, 'pike'], dropped: [] },
  troll: { kept: [...LIMBS, 'club'], dropped: [] },
  harpy: { kept: FLYING, dropped: ['talon_right', 'talon_left'] },
  crow: { kept: FLYING, dropped: ['talon_right', 'talon_left'] },
};

// The same units in the colours of a side.
Object.assign(FAR, { guard: FAR.footman, warden: FAR.archer, marauder: FAR.pikeman });

/** Px²: a cube whose largest face is smaller is left out, unless it is one of the LARGEST of its bone. */
const SMALLEST_FACE = 24;
const LARGEST = 3;

const largestFace = ({ from, to }) => {
  const [a, b] = [0, 1, 2].map((axis) => to[axis] - from[axis]).sort((x, y) => y - x);
  return a * b;
};

/** `null` for a model without a far version. `farAnimations`: for a unit whose clips would go too far from its feet. */
export function farVersion(name, { bones, animations, farAnimations = animations, texture }) {
  if (!FAR[name]) return null;
  const { kept, dropped } = FAR[name];
  const byName = Object.fromEntries(bones.map((bone) => [bone.name, bone]));
  const unknown = [...kept, ...dropped].filter((bone) => !byName[bone]);
  if (unknown.length > 0) throw new Error(`${name}: no bone ${unknown}`);
  const cubesOf = Object.fromEntries(kept.map((bone) => [bone, []]));
  for (const bone of bones) {
    if (dropped.includes(bone.name) || bone.cubes.length === 0) continue;
    let keeper = bone.name;
    while (!kept.includes(keeper)) keeper = byName[keeper].parent;
    cubesOf[keeper].push(...bone.cubes.map((c) => ({ ...c, origin: c.origin ?? bone.origin })));
  }
  const skeleton = new Set();
  for (let bone of kept) for (; bone; bone = byName[bone].parent) skeleton.add(bone);
  return {
    bones: bones.filter((bone) => skeleton.has(bone.name)).map((bone) => ({ ...bone, cubes: large(cubesOf[bone.name] ?? []) })),
    animations: farAnimations.map((clip) => ({
      ...clip,
      bones: Object.fromEntries(Object.entries(clip.bones).filter(([bone]) => skeleton.has(bone))),
    })),
    texture,
  };
}

function large(cubes) {
  const byFace = cubes.toSorted((a, b) => largestFace(b) - largestFace(a));
  return cubes.filter((c) => largestFace(c) >= SMALLEST_FACE || byFace.indexOf(c) < LARGEST);
}
