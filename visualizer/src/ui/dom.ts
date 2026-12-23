// Small DOM helpers: the panels are static markup in index.html, filled by code.

/** The element with this id, checked to be of the expected class. */
export function byId<T extends HTMLElement>(id: string, type: new () => T): T {
    const element = document.getElementById(id);
    if (!(element instanceof type)) throw new Error(`#${id} is missing or not a ${type.name}`);
    return element;
}

/** Creates an element with its text and class. */
export function create<K extends keyof HTMLElementTagNameMap>(
    tag: K,
    text = "",
    className = "",
): HTMLElementTagNameMap[K] {
    const element = document.createElement(tag);
    element.textContent = text;
    if (className !== "") element.className = className;
    return element;
}
