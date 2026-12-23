// Text drawn on a canvas, for the state labels and the score labels.

import { CanvasTexture, SRGBColorSpace } from "three";

export interface TextTexture {
    readonly texture: CanvasTexture;
    /** Width over height of the drawn text. */
    readonly aspect: number;
}

const FONT_PX = 40;

export function textTexture(text: string, color = "#ffffff"): TextTexture {
    const canvas = document.createElement("canvas");
    const context = canvas.getContext("2d");
    if (context === null) throw new Error("no 2D canvas context");
    const font = `bold ${String(FONT_PX)}px system-ui, sans-serif`;
    context.font = font;
    const width = Math.ceil(context.measureText(text).width) + 16;
    canvas.width = width;
    canvas.height = FONT_PX + 16;
    context.font = font;
    context.fillStyle = "rgba(0, 0, 0, 0.55)";
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.fillStyle = color;
    context.textBaseline = "middle";
    context.fillText(text, 8, canvas.height / 2);
    const texture = new CanvasTexture(canvas);
    texture.colorSpace = SRGBColorSpace;
    return { texture, aspect: canvas.width / canvas.height };
}
