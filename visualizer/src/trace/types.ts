// Typed view of a trace, format 1 (docs/data-formats.md §Trace,
// battle/infra-trace/src/main/resources/trace-v1.schema.json). Read-only: the visualizer never
// changes what the engine wrote.

export const TEAMS = ["red", "blue"] as const;
export type Team = (typeof TEAMS)[number];

export const UNIT_STATES = [
    "idle",
    "moving",
    "windup",
    "recover",
    "knocked_back",
    "dead",
    "charging",
] as const;
export type UnitStateKind = (typeof UNIT_STATES)[number];

export const BEHAVIORS = ["engage", "flee", "avoid", "advance", "hold"] as const;
export type BehaviorKind = (typeof BEHAVIORS)[number];

export const PHASES = ["deploy", "battle", "ended"] as const;
type MatchPhase = (typeof PHASES)[number];

export const TAGS = ["infantry", "ranged", "large"] as const;
type UnitTag = (typeof TAGS)[number];

export const ABILITY_KINDS = [
    "melee_strike",
    "ranged_shot",
    "cleave_knockback",
    "charge",
    "terror_wave",
] as const;
type AbilityKind = (typeof ABILITY_KINDS)[number];

export const DAMAGE_TYPES = ["hack", "pierce", "crush"] as const;
type DamageType = (typeof DAMAGE_TYPES)[number];

export const HAND_ACTIONS = [
    "choose_gift",
    "set_light",
    "take_shard",
    "take_weapon",
    "take_light",
    "raise_ruin",
    "drop_light",
] as const;
type HandAction = (typeof HAND_ACTIONS)[number];

export const AFFLICTIONS = ["marked", "slowed"] as const;
type Affliction = (typeof AFFLICTIONS)[number];

export const END_REASONS = ["elimination", "timeout", "objective"] as const;
type EndReason = (typeof END_REASONS)[number];

/** `header.schema`, which a reader must find exactly (docs/data-formats.md §Ligne header). */
export const TUPLE_SCHEMA = {
    unit: [
        "id",
        "team",
        "type",
        "x",
        "y",
        "z",
        "yaw",
        "state",
        "hp",
        "targetId",
        "animation",
        "animationStartTick",
        "behavior",
    ],
    projectile: ["id", "ownerId", "targetId", "x", "y", "z"],
} as const;

export type UnitTuple = readonly [
    id: number,
    team: Team,
    type: string,
    x: number,
    y: number,
    z: number,
    yaw: number,
    state: UnitStateKind,
    hp: number,
    targetId: number | null,
    animation: string,
    animationStartTick: number,
    behavior: BehaviorKind,
];

export type ProjectileTuple = readonly [
    id: number,
    ownerId: number,
    targetId: number,
    x: number,
    y: number,
    z: number,
];

export type TraceEvent =
    | readonly ["BattleStarted"]
    | readonly ["UnitSpawned", unitId: number]
    | readonly ["StateChanged", unitId: number, from: UnitStateKind, to: UnitStateKind]
    | readonly ["AttackStarted", unitId: number, targetId: number | null, abilityId: string]
    | readonly ["ProjectileLaunched", projectileId: number, ownerId: number, targetId: number]
    | readonly ["ProjectileExpired", projectileId: number]
    | readonly [
          "Damaged",
          sourceId: number,
          targetId: number,
          amount: number,
          type: DamageType,
          hpAfter: number,
      ]
    | readonly [
          "KnockedBack",
          unitId: number,
          sourceId: number,
          dirX: number,
          dirZ: number,
          distance: number,
          ticks: number,
      ]
    | readonly ["Frightened", unitId: number, sourceId: number, ticks: number]
    | readonly ["Interacted", unitId: number, action: HandAction, subject: string | null]
    | readonly [
          "Afflicted",
          unitId: number,
          sourceId: number,
          affliction: Affliction,
          ticks: number,
      ]
    | readonly ["Died", unitId: number, killerId: number | null]
    | readonly ["Removed", unitId: number]
    | readonly ["MatchEnded", winner: Team | null, reason: EndReason];

export type EventName = TraceEvent[0];

export const EVENT_NAMES: readonly EventName[] = [
    "BattleStarted",
    "UnitSpawned",
    "StateChanged",
    "AttackStarted",
    "ProjectileLaunched",
    "ProjectileExpired",
    "Damaged",
    "KnockedBack",
    "Frightened",
    "Interacted",
    "Afflicted",
    "Died",
    "Removed",
    "MatchEnded",
];

export interface Zone {
    readonly minX: number;
    readonly maxX: number;
    readonly minZ: number;
    readonly maxZ: number;
}

export const TERRAINS = ["ground", "wall", "water", "ladder", "tower"] as const;
export type Terrain = (typeof TERRAINS)[number];

export interface TerrainZone extends Zone {
    readonly type: Terrain;
    /** Of a wall, in blocks; absent: as high as the border. */
    readonly height?: number;
}

export interface ArenaDef {
    readonly id: string;
    readonly size: { readonly x: number; readonly z: number };
    readonly floorY: number;
    readonly floorBlock: string;
    readonly border: { readonly block: string; readonly height: number };
    readonly deployZones: { readonly red: Zone; readonly blue: Zone };
    /** Where two zones overlap, the last one counts. */
    readonly terrain: readonly TerrainZone[];
}

export interface AbilityInfo {
    readonly id: string;
    readonly kind: AbilityKind;
    readonly range: number;
}

export interface UnitTypeInfo {
    readonly radius: number;
    readonly maxHp: number;
    readonly tags: readonly UnitTag[];
    readonly preferredRange: number | null;
    readonly abilities: readonly AbilityInfo[];
}

export interface HeaderLine {
    readonly type: "header";
    readonly format: 1;
    readonly engineVersion: string;
    readonly seed: number;
    readonly firstTick: number;
    readonly scenario: { readonly id: string; readonly sha256: string };
    readonly arena: ArenaDef;
    /** A `Map`, not an object, so that a unit type named like an `Object` member stays data. */
    readonly unitTypes: ReadonlyMap<string, UnitTypeInfo>;
    readonly schema: typeof TUPLE_SCHEMA;
}

export interface TickLine {
    readonly type: "tick";
    readonly t: number;
    readonly phase: MatchPhase;
    readonly h: string;
    readonly u: readonly UnitTuple[];
    readonly p: readonly ProjectileTuple[];
    readonly e: readonly TraceEvent[];
}

export type Candidate = readonly [candidateId: number, score: number];
export type Utility = readonly [abilityId: string, utility: number];

export type Decision = readonly [
    unitId: number,
    chosenTargetId: number | null,
    candidates: readonly Candidate[],
    chosenAbilityId: string | null,
    utilities: readonly Utility[],
];

export type Steering = readonly [
    unitId: number,
    desiredX: number,
    desiredZ: number,
    separationX: number,
    separationZ: number,
];

export interface DebugLine {
    readonly type: "debug";
    readonly t: number;
    readonly decisions: readonly Decision[];
    readonly steering: readonly Steering[];
}

export interface TeamStats {
    readonly survivors: number;
    readonly damageDealt: number;
    readonly kills: number;
}

export interface EndLine {
    readonly type: "end";
    readonly t: number;
    readonly winner: Team | null;
    readonly reason: EndReason;
    readonly stats: { readonly red: TeamStats; readonly blue: TeamStats };
}

export type TraceLine = HeaderLine | TickLine | DebugLine | EndLine;

/** A whole trace, its lines checked one by one and in order. */
export interface Trace {
    readonly header: HeaderLine;
    /** One per tick, from `header.firstTick`, without gap. */
    readonly ticks: readonly TickLine[];
    /** Debug lines by tick; empty when the trace was written without `--debug`. */
    readonly debug: ReadonlyMap<number, DebugLine>;
    /** `null` when the recording was stopped before the end (`stopTrace`). */
    readonly end: EndLine | null;
    /** What is readable but suspect, such as a seed that JavaScript numbers cannot hold exactly. */
    readonly warnings: readonly string[];
}
