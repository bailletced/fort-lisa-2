// Layer panel: one checkbox per layer; a layer the trace cannot feed (steering and scores
// without `debug` lines) is greyed out.

import { LAYERS, type LayerState } from "../model/layers";
import { byId, create } from "./dom";

export class LayersPanel {
    private readonly list = byId("layer-list", HTMLDivElement);

    render(layers: LayerState, onChange: () => void): void {
        this.list.replaceChildren(
            ...LAYERS.map((layer) => {
                const label = create("label");
                const box = create("input");
                box.type = "checkbox";
                box.checked = layers.isOn(layer.id);
                box.disabled = !layers.available(layer.id);
                if (box.disabled) {
                    label.classList.add("disabled");
                    label.title = "Needs debug lines: record the trace with --debug";
                }
                box.addEventListener("change", () => {
                    layers.set(layer.id, box.checked);
                    onChange();
                });
                label.append(box, ` ${layer.label}`);
                return label;
            }),
        );
    }
}
