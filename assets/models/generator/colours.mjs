// The colours of a side: a model is shown as it is, never tinted, so a unit that must be told from the enemy's at a
// glance has a model of its own, the same as another but for its cloth.

export const inColours = (make, dye) => () => {
  const model = make();
  const dyed = (part) => (part.material === 'cloth' ? { ...part, material: dye } : part);
  return { ...model, bones: model.bones.map((bone) => ({ ...bone, cubes: bone.cubes.map(dyed) })) };
};

/** The same body with empty hands: bones named in `held` lose their cubes, and stay for the clips. */
export const unarmed = (make, held) => () => {
  const model = make();
  return { ...model, bones: model.bones.map((bone) => (held.includes(bone.name) ? { ...bone, cubes: [] } : bone)) };
};
