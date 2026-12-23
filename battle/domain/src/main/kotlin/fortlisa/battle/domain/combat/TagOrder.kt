package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.UnitTag

/** Declaration order of UnitTag: §7 multiplies bonuses and §5.2 sums preferences in this order (engine.md §7). */
val tagOrder: List<UnitTag> = UnitTag.entries
