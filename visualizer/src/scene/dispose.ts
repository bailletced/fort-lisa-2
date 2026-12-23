// Frees the GPU resources of a subtree when a new trace replaces the current one.

import { BufferGeometry, Material, Texture, type Object3D } from "three";

function disposeMaterial(material: { dispose(): void }): void {
    for (const value of Object.values(material) as unknown[]) {
        if (value instanceof Texture) value.dispose();
    }
    material.dispose();
}

export function disposeTree(root: Object3D): void {
    root.traverse((node) => {
        const { geometry, material } = node as { geometry?: unknown; material?: unknown };
        if (geometry instanceof BufferGeometry) geometry.dispose();
        const materials: unknown[] = Array.isArray(material) ? material : [material];
        for (const m of materials) if (m instanceof Material) disposeMaterial(m);
    });
    root.removeFromParent();
}
