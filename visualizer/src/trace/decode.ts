// Checks one parsed JSON line against trace-v1.schema.json and returns it typed.
//
// Why hand-written and not ajv at runtime: docs/tooling.md allows ajv for the visualizer's tests
// only. The tests compare this decoder with ajv on the fixtures and on broken lines, so both stay
// in step with the normative schema.

import {
    ABILITY_KINDS,
    AFFLICTIONS,
    BEHAVIORS,
    DAMAGE_TYPES,
    END_REASONS,
    EVENT_NAMES,
    HAND_ACTIONS,
    PHASES,
    TAGS,
    TEAMS,
    TERRAINS,
    TUPLE_SCHEMA,
    UNIT_STATES,
    type AbilityInfo,
    type ArenaDef,
    type Candidate,
    type DebugLine,
    type Decision,
    type EndLine,
    type EventName,
    type HeaderLine,
    type ProjectileTuple,
    type Steering,
    type TeamStats,
    type TerrainZone,
    type TickLine,
    type TraceEvent,
    type TraceLine,
    type UnitTuple,
    type UnitTypeInfo,
    type Utility,
    type Zone,
} from "./types";

/** A value that breaks the schema, at `path` inside the line (`u[1][7]`, `arena.size.x`). */
export class SchemaError extends Error {
    constructor(
        readonly path: string,
        readonly reason: string,
    ) {
        super(`${path === "" ? "line" : path} ${reason}`);
        this.name = "SchemaError";
    }
}

type Fields = Readonly<Record<string, unknown>>;

function fail(path: string, reason: string): never {
    throw new SchemaError(path, reason);
}

function describe(value: unknown): string {
    if (value === null) return "null";
    if (Array.isArray(value)) return "an array";
    return `a ${typeof value}`;
}

function at(path: string, key: string): string {
    return path === "" ? key : `${path}.${key}`;
}

function item(path: string, index: number): string {
    return `${path}[${String(index)}]`;
}

/** An object with exactly these keys (every key of the schema is required, none is extra). */
function record(value: unknown, path: string, keys: readonly string[]): Fields {
    if (typeof value !== "object" || value === null || Array.isArray(value)) {
        fail(path, `must be an object, not ${describe(value)}`);
    }
    const fields = value as Fields;
    for (const key of keys) {
        if (!Object.hasOwn(fields, key)) fail(path, `misses the key "${key}"`);
    }
    for (const key of Object.keys(fields)) {
        if (!keys.includes(key)) fail(path, `has an unknown key "${key}"`);
    }
    return fields;
}

function num(value: unknown, path: string): number {
    if (typeof value !== "number") fail(path, `must be a number, not ${describe(value)}`);
    return value;
}

function int(value: unknown, path: string, minimum?: number): number {
    if (typeof value !== "number" || !Number.isInteger(value)) {
        fail(path, `must be an integer, not ${describe(value)}`);
    }
    if (minimum !== undefined && value < minimum) {
        fail(path, `must be at least ${String(minimum)}, not ${String(value)}`);
    }
    return value;
}

function str(value: unknown, path: string): string {
    if (typeof value !== "string") fail(path, `must be a string, not ${describe(value)}`);
    return value;
}

function matching(value: unknown, path: string, pattern: RegExp, what: string): string {
    const text = str(value, path);
    if (!pattern.test(text)) fail(path, `must be ${what}, not "${text}"`);
    return text;
}

function oneOf<T extends string>(value: unknown, path: string, allowed: readonly T[]): T {
    const found = allowed.find((candidate) => candidate === value);
    if (found === undefined) {
        fail(path, `must be one of ${allowed.join(", ")}, not ${JSON.stringify(value)}`);
    }
    return found;
}

function nullable<T>(value: unknown, read: (v: unknown) => T): T | null {
    return value === null ? null : read(value);
}

function list(value: unknown, path: string, maxItems?: number): readonly unknown[] {
    if (!Array.isArray(value)) fail(path, `must be an array, not ${describe(value)}`);
    const items = value as readonly unknown[];
    if (maxItems !== undefined && items.length > maxItems) {
        fail(path, `must have at most ${String(maxItems)} items, not ${String(items.length)}`);
    }
    return items;
}

/** A tuple: `prefixItems` with `items: false` and `minItems` = its length, so an exact length. */
function tuple(value: unknown, path: string, length: number): readonly unknown[] {
    const items = list(value, path);
    if (items.length !== length) {
        fail(path, `must have exactly ${String(length)} items, not ${String(items.length)}`);
    }
    return items;
}

function sameJson(a: unknown, b: unknown): boolean {
    if (Array.isArray(a) && Array.isArray(b)) {
        return a.length === b.length && a.every((value, i) => sameJson(value, b[i]));
    }
    if (typeof a === "object" && a !== null && typeof b === "object" && b !== null) {
        if (Array.isArray(a) || Array.isArray(b)) return false;
        const keysA = Object.keys(a);
        const fieldsB = b as Fields;
        return (
            keysA.length === Object.keys(b).length &&
            keysA.every(
                (key) => Object.hasOwn(b, key) && sameJson((a as Fields)[key], fieldsB[key]),
            )
        );
    }
    return a === b;
}

const ZONE_KEYS = ["minX", "maxX", "minZ", "maxZ"];

function zone(value: unknown, path: string): Zone {
    return cells(record(value, path, ZONE_KEYS), path);
}

function hasKey(value: unknown, key: string): boolean {
    return typeof value === "object" && value !== null && key in value;
}

function terrainZone(value: unknown, path: string): TerrainZone {
    const hasHeight = hasKey(value, "height");
    const f = record(value, path, ["type", ...ZONE_KEYS, ...(hasHeight ? ["height"] : [])]);
    return {
        type: oneOf(f["type"], at(path, "type"), TERRAINS),
        ...cells(f, path),
        ...(hasHeight ? { height: int(f["height"], at(path, "height")) } : {}),
    };
}

function cells(f: Fields, path: string): Zone {
    return {
        minX: int(f["minX"], at(path, "minX")),
        maxX: int(f["maxX"], at(path, "maxX")),
        minZ: int(f["minZ"], at(path, "minZ")),
        maxZ: int(f["maxZ"], at(path, "maxZ")),
    };
}

function arena(value: unknown, path: string): ArenaDef {
    const f = record(value, path, [
        "id",
        "size",
        "floorY",
        "floorBlock",
        "border",
        "deployZones",
        "terrain",
    ]);
    const sizePath = at(path, "size");
    const size = record(f["size"], sizePath, ["x", "z"]);
    const borderPath = at(path, "border");
    const border = record(f["border"], borderPath, ["block", "height"]);
    const zonesPath = at(path, "deployZones");
    const zones = record(f["deployZones"], zonesPath, ["red", "blue"]);
    return {
        id: str(f["id"], at(path, "id")),
        size: {
            x: int(size["x"], at(sizePath, "x")),
            z: int(size["z"], at(sizePath, "z")),
        },
        floorY: int(f["floorY"], at(path, "floorY")),
        floorBlock: str(f["floorBlock"], at(path, "floorBlock")),
        border: {
            block: str(border["block"], at(borderPath, "block")),
            height: int(border["height"], at(borderPath, "height")),
        },
        deployZones: {
            red: zone(zones["red"], at(zonesPath, "red")),
            blue: zone(zones["blue"], at(zonesPath, "blue")),
        },
        terrain: list(f["terrain"], at(path, "terrain")).map((value, i) =>
            terrainZone(value, item(at(path, "terrain"), i)),
        ),
    };
}

function ability(value: unknown, path: string): AbilityInfo {
    const f = record(value, path, ["id", "kind", "range"]);
    return {
        id: str(f["id"], at(path, "id")),
        kind: oneOf(f["kind"], at(path, "kind"), ABILITY_KINDS),
        range: num(f["range"], at(path, "range")),
    };
}

function unitType(value: unknown, path: string): UnitTypeInfo {
    const f = record(value, path, ["radius", "maxHp", "tags", "preferredRange", "abilities"]);
    const tagsPath = at(path, "tags");
    const tags = list(f["tags"], tagsPath).map((tag, i) => oneOf(tag, item(tagsPath, i), TAGS));
    if (new Set(tags).size !== tags.length) fail(tagsPath, "must not repeat a tag");
    const abilitiesPath = at(path, "abilities");
    const abilities = list(f["abilities"], abilitiesPath);
    if (abilities.length === 0) fail(abilitiesPath, "must have at least 1 item");
    const rangePath = at(path, "preferredRange");
    return {
        radius: num(f["radius"], at(path, "radius")),
        maxHp: num(f["maxHp"], at(path, "maxHp")),
        tags,
        preferredRange: nullable(f["preferredRange"], (v) => num(v, rangePath)),
        abilities: abilities.map((a, i) => ability(a, item(abilitiesPath, i))),
    };
}

function header(f: Fields): HeaderLine {
    const scenario = record(f["scenario"], "scenario", ["id", "sha256"]);
    const typesValue = f["unitTypes"];
    if (typeof typesValue !== "object" || typesValue === null || Array.isArray(typesValue)) {
        fail("unitTypes", `must be an object, not ${describe(typesValue)}`);
    }
    const unitTypes = new Map<string, UnitTypeInfo>();
    for (const [id, info] of Object.entries(typesValue)) {
        unitTypes.set(id, unitType(info, at("unitTypes", id)));
    }
    if (!sameJson(f["schema"], TUPLE_SCHEMA)) {
        fail("schema", `must be exactly ${JSON.stringify(TUPLE_SCHEMA)}`);
    }
    if (f["format"] !== 1) fail("format", "must be 1");
    return {
        type: "header",
        format: 1,
        engineVersion: str(f["engineVersion"], "engineVersion"),
        seed: int(f["seed"], "seed"),
        firstTick: int(f["firstTick"], "firstTick", 0),
        scenario: {
            id: str(scenario["id"], "scenario.id"),
            sha256: matching(
                scenario["sha256"],
                "scenario.sha256",
                /^[0-9a-f]{64}$/,
                "64 hexadecimal digits",
            ),
        },
        arena: arena(f["arena"], "arena"),
        unitTypes,
        schema: TUPLE_SCHEMA,
    };
}

const id = (value: unknown, path: string): number => int(value, path, 1);

const isId = (value: unknown): boolean => Number.isInteger(value) && (value as number) >= 1;
const isNumber = (value: unknown): boolean => typeof value === "number";
const isOneOf = (value: unknown, allowed: readonly string[]): boolean =>
    allowed.includes(value as string);

/**
 * Whether {@link unit} would accept `v`. A trace holds one tuple per unit per tick: checking it without building the path
 * of each of its values, needed only by an error message, makes the reading of a long trace much shorter.
 */
function isUnit(v: unknown): v is UnitTuple {
    return (
        Array.isArray(v) &&
        v.length === 13 &&
        isId(v[0]) &&
        isOneOf(v[1], TEAMS) &&
        typeof v[2] === "string" &&
        isNumber(v[3]) &&
        isNumber(v[4]) &&
        isNumber(v[5]) &&
        isNumber(v[6]) &&
        isOneOf(v[7], UNIT_STATES) &&
        isNumber(v[8]) &&
        (v[9] === null || Number.isInteger(v[9])) &&
        typeof v[10] === "string" &&
        Number.isInteger(v[11]) &&
        isOneOf(v[12], BEHAVIORS)
    );
}

function unit(value: unknown, path: string): UnitTuple {
    const v = tuple(value, path, 13);
    return [
        id(v[0], item(path, 0)),
        oneOf(v[1], item(path, 1), TEAMS),
        str(v[2], item(path, 2)),
        num(v[3], item(path, 3)),
        num(v[4], item(path, 4)),
        num(v[5], item(path, 5)),
        num(v[6], item(path, 6)),
        oneOf(v[7], item(path, 7), UNIT_STATES),
        num(v[8], item(path, 8)),
        nullable(v[9], (target) => int(target, item(path, 9))),
        str(v[10], item(path, 10)),
        int(v[11], item(path, 11)),
        oneOf(v[12], item(path, 12), BEHAVIORS),
    ];
}

function projectile(value: unknown, path: string): ProjectileTuple {
    const v = tuple(value, path, 6);
    return [
        id(v[0], item(path, 0)),
        id(v[1], item(path, 1)),
        id(v[2], item(path, 2)),
        num(v[3], item(path, 3)),
        num(v[4], item(path, 4)),
        num(v[5], item(path, 5)),
    ];
}

const EVENT_ARITY: Readonly<Record<EventName, number>> = {
    BattleStarted: 1,
    UnitSpawned: 2,
    StateChanged: 4,
    AttackStarted: 4,
    ProjectileLaunched: 4,
    ProjectileExpired: 2,
    Damaged: 6,
    KnockedBack: 7,
    Frightened: 4,
    Interacted: 4,
    Afflicted: 5,
    Died: 3,
    Removed: 2,
    MatchEnded: 3,
};

function event(value: unknown, path: string): TraceEvent {
    const name = oneOf(list(value, path)[0], item(path, 0), EVENT_NAMES);
    const v = tuple(value, path, EVENT_ARITY[name]);
    const p = (i: number): string => item(path, i);
    switch (name) {
        case "BattleStarted":
            return [name];
        case "UnitSpawned":
        case "ProjectileExpired":
        case "Removed":
            return [name, id(v[1], p(1))];
        case "StateChanged":
            return [
                name,
                id(v[1], p(1)),
                oneOf(v[2], p(2), UNIT_STATES),
                oneOf(v[3], p(3), UNIT_STATES),
            ];
        case "AttackStarted":
            return [
                name,
                id(v[1], p(1)),
                nullable(v[2], (target) => id(target, p(2))),
                str(v[3], p(3)),
            ];
        case "ProjectileLaunched":
            return [name, id(v[1], p(1)), id(v[2], p(2)), id(v[3], p(3))];
        case "Damaged":
            return [
                name,
                id(v[1], p(1)),
                id(v[2], p(2)),
                num(v[3], p(3)),
                oneOf(v[4], p(4), DAMAGE_TYPES),
                num(v[5], p(5)),
            ];
        case "KnockedBack":
            return [
                name,
                id(v[1], p(1)),
                id(v[2], p(2)),
                num(v[3], p(3)),
                num(v[4], p(4)),
                num(v[5], p(5)),
                int(v[6], p(6)),
            ];
        case "Frightened":
            return [name, id(v[1], p(1)), id(v[2], p(2)), int(v[3], p(3))];
        case "Interacted":
            return [
                name,
                id(v[1], p(1)),
                oneOf(v[2], p(2), HAND_ACTIONS),
                nullable(v[3], (subject) => str(subject, p(3))),
            ];
        case "Afflicted":
            return [
                name,
                id(v[1], p(1)),
                id(v[2], p(2)),
                oneOf(v[3], p(3), AFFLICTIONS),
                id(v[4], p(4)),
            ];
        case "Died":
            return [name, id(v[1], p(1)), nullable(v[2], (killer) => int(killer, p(2)))];
        case "MatchEnded":
            return [
                name,
                nullable(v[1], (winner) => oneOf(winner, p(1), TEAMS)),
                oneOf(v[2], p(2), END_REASONS),
            ];
    }
}

function tick(f: Fields): TickLine {
    return {
        type: "tick",
        t: int(f["t"], "t", 0),
        phase: oneOf(f["phase"], "phase", PHASES),
        h: matching(f["h"], "h", /^[0-9a-f]{16}$/, "16 hexadecimal digits"),
        u: list(f["u"], "u").map((v, i) => (isUnit(v) ? v : unit(v, item("u", i)))),
        p: list(f["p"], "p").map((v, i) => projectile(v, item("p", i))),
        e: list(f["e"], "e").map((v, i) => event(v, item("e", i))),
    };
}

function candidate(value: unknown, path: string): Candidate {
    const v = tuple(value, path, 2);
    return [id(v[0], item(path, 0)), num(v[1], item(path, 1))];
}

function utility(value: unknown, path: string): Utility {
    const v = tuple(value, path, 2);
    return [str(v[0], item(path, 0)), num(v[1], item(path, 1))];
}

function decision(value: unknown, path: string): Decision {
    const v = tuple(value, path, 5);
    const candidatesPath = item(path, 2);
    const utilitiesPath = item(path, 4);
    return [
        id(v[0], item(path, 0)),
        nullable(v[1], (target) => int(target, item(path, 1))),
        list(v[2], candidatesPath, 3).map((c, i) => candidate(c, item(candidatesPath, i))),
        nullable(v[3], (ability) => str(ability, item(path, 3))),
        list(v[4], utilitiesPath).map((u, i) => utility(u, item(utilitiesPath, i))),
    ];
}

function steering(value: unknown, path: string): Steering {
    const v = tuple(value, path, 5);
    return [
        id(v[0], item(path, 0)),
        num(v[1], item(path, 1)),
        num(v[2], item(path, 2)),
        num(v[3], item(path, 3)),
        num(v[4], item(path, 4)),
    ];
}

function debug(f: Fields): DebugLine {
    return {
        type: "debug",
        t: int(f["t"], "t", 0),
        decisions: list(f["decisions"], "decisions").map((v, i) =>
            decision(v, item("decisions", i)),
        ),
        steering: list(f["steering"], "steering").map((v, i) => steering(v, item("steering", i))),
    };
}

function teamStats(value: unknown, path: string): TeamStats {
    const f = record(value, path, ["survivors", "damageDealt", "kills"]);
    const damagePath = at(path, "damageDealt");
    const damageDealt = num(f["damageDealt"], damagePath);
    if (damageDealt < 0) fail(damagePath, `must be at least 0, not ${String(damageDealt)}`);
    return {
        survivors: int(f["survivors"], at(path, "survivors"), 0),
        damageDealt,
        kills: int(f["kills"], at(path, "kills"), 0),
    };
}

function end(f: Fields): EndLine {
    const stats = record(f["stats"], "stats", ["red", "blue"]);
    return {
        type: "end",
        t: int(f["t"], "t", 0),
        winner: nullable(f["winner"], (winner) => oneOf(winner, "winner", TEAMS)),
        reason: oneOf(f["reason"], "reason", END_REASONS),
        stats: {
            red: teamStats(stats["red"], "stats.red"),
            blue: teamStats(stats["blue"], "stats.blue"),
        },
    };
}

const LINE_KEYS = {
    header: [
        "type",
        "format",
        "engineVersion",
        "seed",
        "firstTick",
        "scenario",
        "arena",
        "unitTypes",
        "schema",
    ],
    tick: ["type", "t", "phase", "h", "u", "p", "e"],
    debug: ["type", "t", "decisions", "steering"],
    end: ["type", "t", "winner", "reason", "stats"],
} as const;

const LINE_TYPES = Object.keys(LINE_KEYS) as readonly (keyof typeof LINE_KEYS)[];

/** Decodes one line of a trace, or throws a {@link SchemaError} naming the faulty value. */
export function decodeLine(value: unknown): TraceLine {
    if (typeof value !== "object" || value === null || Array.isArray(value)) {
        fail("", `must be an object, not ${describe(value)}`);
    }
    const type = oneOf((value as Fields)["type"], "type", LINE_TYPES);
    const fields = record(value, "", LINE_KEYS[type]);
    switch (type) {
        case "header":
            return header(fields);
        case "tick":
            return tick(fields);
        case "debug":
            return debug(fields);
        case "end":
            return end(fields);
    }
}
