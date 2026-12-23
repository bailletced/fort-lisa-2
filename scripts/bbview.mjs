#!/usr/bin/env node
// bbview: drive the Blockbench desktop app through the Chrome DevTools Protocol (ADR 0021), so that an agent can
// open, script, render and save .bbmodel files and look at the result as PNG. Host-only (it drives a desktop app),
// no dependency: Node 22 ships fetch and WebSocket.
//
//   bbview start                                   launch Blockbench with the DevTools port (127.0.0.1 only)
//   bbview render <model> --out <png> [--angle <preset>] [--anim <name> --time <seconds>]
//   bbview frames <model> --anim <name> --out <dir> [--count 6] [--angle <preset>]
//   bbview eval <javascript>                       run code in Blockbench (its API: Cube, Group, Animation…)
//   bbview save <model>                            write the current project to a .bbmodel file
//
// Angle presets: initial, south, north, east, west, top, isometric_right, isometric_left, true_isometric_right…
import { spawn } from 'node:child_process';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { basename, join, resolve } from 'node:path';

const PORT = Number(process.env.BBVIEW_PORT ?? 9333);
const APP = process.env.BBVIEW_APP ?? '/Applications/Blockbench.app/Contents/MacOS/Blockbench';
const ENDPOINT = `http://127.0.0.1:${PORT}/json`;

async function pageTarget() {
  const targets = await (await fetch(ENDPOINT)).json();
  const page = targets.find((t) => t.type === 'page');
  if (!page) throw new Error('Blockbench has no page target');
  return page.webSocketDebuggerUrl;
}

async function isRunning() {
  try {
    await pageTarget();
    return true;
  } catch {
    return false;
  }
}

async function start() {
  if (await isRunning()) return;
  const child = spawn(APP, [`--remote-debugging-port=${PORT}`, '--remote-debugging-address=127.0.0.1'], {
    detached: true,
    stdio: 'ignore',
  });
  child.unref();
  for (let attempt = 0; attempt < 60; attempt += 1) {
    await new Promise((r) => setTimeout(r, 500));
    // The page exists before Blockbench's API does: wait for both.
    if ((await isRunning()) && (await evaluate('typeof Codecs !== "undefined" && typeof Preview.selected')) === 'object') {
      return;
    }
  }
  throw new Error(`Blockbench did not open its DevTools port ${PORT}`);
}

/** Evaluates an expression (awaited if it is a promise) in Blockbench and returns its JSON value. */
async function evaluate(expression) {
  const ws = new WebSocket(await pageTarget());
  await new Promise((r, reject) => {
    ws.onopen = r;
    ws.onerror = reject;
  });
  const reply = await new Promise((r) => {
    ws.onmessage = (event) => r(JSON.parse(event.data));
    ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression, awaitPromise: true, returnByValue: true } }));
  });
  ws.close();
  if (reply.result?.exceptionDetails) {
    throw new Error(reply.result.exceptionDetails.exception?.description ?? reply.result.exceptionDetails.text);
  }
  return reply.result?.result?.value;
}

function option(args, name, fallback) {
  const index = args.indexOf(`--${name}`);
  return index >= 0 ? args[index + 1] : fallback;
}

/** Closes every open project without prompting, then opens the model. */
async function open(modelPath) {
  const path = resolve(modelPath);
  const content = readFileSync(path, 'utf8');
  await evaluate(`(async () => {
    for (const project of ModelProject.all.slice()) await project.close(true);
    loadModelFile({ path: ${JSON.stringify(path)}, name: ${JSON.stringify(basename(path))}, content: ${JSON.stringify(content)} });
    Canvas.updateAll();
  })()`);
}

/** Poses the model at `time` seconds of `anim` (or the rest pose) and returns a PNG of the viewport. */
async function shoot({ angle, anim, time }) {
  const dataUrl = await evaluate(`(async () => {
    const preset = DefaultCameraPresets.find((p) => p.id === ${JSON.stringify(angle)});
    if (!preset) throw new Error('unknown angle ' + ${JSON.stringify(angle)});
    Preview.selected.loadAnglePreset(preset);
    // Presets frame about one block: back the camera off in proportion to the model's largest extent
    // (16 units = 1 block), so that large models (the troll) are not cut off.
    let extent = 16;
    for (const cube of Cube.all) {
      for (let axis = 0; axis < 3; axis += 1) extent = Math.max(extent, Math.abs(cube.from[axis]), Math.abs(cube.to[axis]));
    }
    const view = Preview.selected;
    if (view.camera.isOrthographicCamera) {
      // Orthographic presets frame by zoom; start from the preset's zoom, not the current one, which
      // loadAnglePreset does not reset for locked-angle presets (north, top…) and would shrink at every shot.
      view.camera.zoom = (preset.zoom ?? 0.5) * 16 / extent;
      view.camera.updateProjectionMatrix();
    } else {
      view.camera.position.sub(view.controls.target).multiplyScalar(extent / 16).add(view.controls.target);
    }
    view.controls.update();
    const name = ${JSON.stringify(anim ?? null)};
    if (name) {
      const animation = Animation.all.find((a) => a.name === name);
      if (!animation) throw new Error('unknown animation ' + name + '; known: ' + Animation.all.map((a) => a.name));
      animation.select();
      Timeline.setTime(${Number(time ?? 0)});
      Animator.preview();
    }
    return await new Promise((r) => Preview.selected.screenshot({ crop: true }, r));
  })()`);
  return Buffer.from(dataUrl.replace(/^data:image\/png;base64,/, ''), 'base64');
}

async function main([command, ...args]) {
  switch (command) {
    case 'start':
      await start();
      break;
    case 'render': {
      await start();
      await open(args[0]);
      const png = await shoot({ angle: option(args, 'angle', 'isometric_right'), anim: option(args, 'anim'), time: option(args, 'time') });
      writeFileSync(option(args, 'out', 'render.png'), png);
      break;
    }
    case 'frames': {
      await start();
      await open(args[0]);
      const anim = option(args, 'anim');
      const count = Number(option(args, 'count', 6));
      const out = option(args, 'out', 'frames');
      const length = await evaluate(`Animation.all.find((a) => a.name === ${JSON.stringify(anim)})?.length ?? 0`);
      mkdirSync(out, { recursive: true });
      for (let i = 0; i < count; i += 1) {
        const time = count === 1 ? 0 : (length * i) / (count - 1);
        writeFileSync(join(out, `${anim}-${i}.png`), await shoot({ angle: option(args, 'angle', 'isometric_right'), anim, time }));
      }
      console.log(`${count} frames of ${anim} (${length}s) in ${out}`);
      break;
    }
    case 'eval':
      await start();
      console.log(JSON.stringify(await evaluate(args.join(' ')), null, 2));
      break;
    case 'save': {
      const json = await evaluate('Codecs.project.compile({ raw: false })');
      writeFileSync(args[0], json);
      break;
    }
    default:
      console.error('usage: bbview start | render <model> --out <png> | frames <model> --anim <name> --out <dir> | eval <js> | save <model>');
      process.exit(2);
  }
}

main(process.argv.slice(2)).catch((error) => {
  console.error(`bbview: ${error.message}`);
  process.exit(1);
});
