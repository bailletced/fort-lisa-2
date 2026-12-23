// Entry point: wires the loader, the scene and the panels to the current session.

import "./style.css";
import { SceneView } from "./scene/view";
import { Session } from "./session";
import { byId } from "./ui/dom";
import { EventLogUi } from "./ui/eventLog";
import { InspectorUi } from "./ui/inspector";
import { LayersPanel } from "./ui/layersPanel";
import { Loader } from "./ui/loader";
import { TimelineUi } from "./ui/timeline";

const viewport = byId("viewport", HTMLElement);
const view = new SceneView(viewport);
let session: Session | null = null;

const panels = {
    timeline: new TimelineUi({
        togglePlay: () => session?.togglePlay(),
        step: (delta) => session?.step(delta),
        seek: (tick) => session?.seek(tick),
        setSpeed: (speed) => session?.setSpeed(speed),
    }),
    inspector: new InspectorUi((tick) => session?.seek(tick)),
    log: new EventLogUi(
        () => session?.refreshLog(),
        (tick) => session?.seek(tick),
    ),
    layers: new LayersPanel(),
    hash: byId("hash", HTMLSpanElement),
    info: byId("trace-info", HTMLSpanElement),
};

const follow = byId("follow", HTMLInputElement);
follow.addEventListener("change", () => session?.setFollowing(follow.checked));
byId("top-view", HTMLButtonElement).addEventListener("click", () => session?.topView());
view.onClick((raycaster) => {
    if (session === null) return;
    session.select(session.pick(raycaster));
});

new Loader(document.body, (trace, fileName) => {
    session?.dispose();
    session = new Session(trace, fileName, view, panels);
    session.setFollowing(follow.checked);
    byId("drop-hint", HTMLDivElement).hidden = true;
});

let previous = performance.now();
function animate(now: number): void {
    session?.frame(now - previous);
    previous = now;
    view.render();
    requestAnimationFrame(animate);
}
requestAnimationFrame(animate);
