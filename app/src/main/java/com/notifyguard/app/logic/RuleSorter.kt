package com.notifyguard.app.logic

import java.text.Collator

object RuleSorter {
    data class Sorted<T>(val configured: List<T>, val unconfigured: List<T>)

    /** Kuralı olanlar üstte (A→Z), kuralsız PASS_THROUGH olanlar altta (A→Z). */
    fun <T> sort(items: List<T>, label: (T) -> String, rule: (T) -> AppRule?, now: Long): Sorted<T> {
        val collator = Collator.getInstance(TR).apply { strength = Collator.PRIMARY }
        val cmp = Comparator<T> { a, b -> collator.compare(label(a), label(b)) }
        val (active, rest) = items.partition { rule(it)?.hasActiveRule(now) == true }
        return Sorted(active.sortedWith(cmp), rest.sortedWith(cmp))
    }
}
