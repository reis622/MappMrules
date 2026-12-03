package com.notifyguard.app.logic

import com.notifyguard.app.R
import com.notifyguard.app.Tx

import java.text.Collator

/** Uygulama grubu (Sosyal Medya, Banka & Finans, Alışveriş ...). Üye sırası eklenme sırasıdır. */
data class AppGroup(
    val id: Long,
    val name: String,
    val members: List<String>,
    val sortOrder: Int = 0,
) {
    val size: Int get() = members.size
}

/** Grup klasöründeki üç büyük kural düğmesinin durumu. */
data class GroupRuleState(
    val allMuted: Boolean,
    val allNetBlocked: Boolean,
    val allFrozen: Boolean,
    val mutedCount: Int,
    val snoozedCount: Int,
    val netBlockedCount: Int,
    val frozenCount: Int,
)

object GroupLogic {
    const val MAX_NAME = 32

    sealed class NameCheck {
        data class Ok(val name: String) : NameCheck()
        data class Error(val message: String) : NameCheck()
    }

    /** Ad doğrulama: boş olamaz, en fazla 32 karakter, aynı adla (büyük/küçük harf ve Türkçe karakter duyarsız) ikinci grup olmaz. */
    fun validateName(raw: String, existing: List<AppGroup>, editingId: Long? = null): NameCheck {
        val name = raw.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) return NameCheck.Error(Tx.t(R.string.group_name_empty))
        if (name.length > MAX_NAME) return NameCheck.Error(Tx.t(R.string.group_name_too_long, MAX_NAME))
        val collator = Collator.getInstance(TR).apply { strength = Collator.SECONDARY }
        if (existing.any { it.id != editingId && collator.compare(it.name.trim(), name) == 0 })
            return NameCheck.Error(Tx.t(R.string.group_name_exists))
        return NameCheck.Ok(name)
    }

    fun ruleState(members: List<String>, rules: Map<String, AppRule>, now: Long): GroupRuleState {
        val rs = members.map { rules[it] ?: AppRule(it) }
        val muted = rs.count { it.permanentMute }
        val net = rs.count { it.internetBlocked }
        val frozen = rs.count { it.freezeMode != FreezeMode.NONE }
        val nonEmpty = rs.isNotEmpty()
        return GroupRuleState(
            allMuted = nonEmpty && muted == rs.size,
            allNetBlocked = nonEmpty && net == rs.size,
            allFrozen = nonEmpty && frozen == rs.size,
            mutedCount = muted,
            snoozedCount = rs.count { it.isSnoozed(now) },
            netBlockedCount = net,
            frozenCount = frozen,
        )
    }

    /** Grup kartındaki kısa özet: "Normal", "2 sessizde", "Donduruldu", "Süreli sessiz" ... */
    fun summary(group: AppGroup, rules: Map<String, AppRule>, now: Long): String {
        if (group.members.isEmpty()) return Tx.t(R.string.group_empty)
        val s = ruleState(group.members, rules, now)
        val n = group.members.size
        val parts = buildList {
            when {
                s.frozenCount == n -> add(Tx.t(R.string.group_all_frozen))
                s.frozenCount > 0 -> add(Tx.t(R.string.group_n_frozen, s.frozenCount))
            }
            when {
                s.mutedCount == n -> add(Tx.t(R.string.group_all_muted))
                s.mutedCount > 0 -> add(Tx.t(R.string.group_n_muted, s.mutedCount))
            }
            when {
                s.snoozedCount == n -> add(Tx.t(R.string.reason_snooze))
                s.snoozedCount > 0 -> add(Tx.t(R.string.group_n_snoozed, s.snoozedCount))
            }
            when {
                s.netBlockedCount == n -> add(Tx.t(R.string.group_all_offline))
                s.netBlockedCount > 0 -> add(Tx.t(R.string.group_n_offline, s.netBlockedCount))
            }
        }
        return if (parts.isEmpty()) Tx.t(R.string.normal) else parts.joinToString(" · ")
    }

    /** İkon önizlemesi: en fazla [max] ikon + kalan sayısı (+N). */
    fun preview(members: List<String>, max: Int): Pair<List<String>, Int> {
        if (max <= 0) return emptyList<String>() to members.size
        return if (members.size <= max) members to 0
        else members.take(max) to members.size - max
    }

    /** Bir uygulamanın bulunduğu grupların adları (detay başlığı). */
    fun groupsOf(pkg: String, groups: List<AppGroup>): List<AppGroup> = groups.filter { pkg in it.members }

    fun membershipLine(pkg: String, groups: List<AppGroup>): String? {
        val names = groupsOf(pkg, groups).map { it.name }
        return when (names.size) {
            0 -> null
            1 -> Tx.t(R.string.in_one_group, names[0])
            else -> Tx.t(R.string.in_n_groups, names.size)
        }
    }
}

/** Çoklu seçim durumu: saf ve değişmez, böylece test edilebilir. */
data class Selection(val active: Boolean = false, val selected: Set<String> = emptySet()) {
    val count: Int get() = selected.size

    fun start(first: String? = null) = Selection(true, if (first != null) setOf(first) else emptySet())
    fun toggle(pkg: String) = copy(active = true, selected = if (pkg in selected) selected - pkg else selected + pkg)
    fun allSelected(visible: Collection<String>) = visible.isNotEmpty() && selected.containsAll(visible)

    /** "Tümünü Seç" ⇄ "Seçimi Temizle": görünenlerin hepsi seçiliyse temizler, değilse hepsini seçer. */
    fun toggleAll(visible: Collection<String>) =
        if (allSelected(visible)) copy(selected = selected - visible.toSet()) else copy(selected = selected + visible)

    /** Liste değiştiğinde artık görünmeyen / kaldırılmış paketleri seçimden düşürür. */
    fun retain(existing: Collection<String>) = copy(selected = selected.intersect(existing.toSet()))
    fun exit() = Selection()
}

data class UninstallCandidate(val pkg: String, val label: String, val isSystem: Boolean)

/** Kaldırma planı: sessiz (Shizuku), sistem ekranı sırası veya güvenlik için atlananlar. */
data class UninstallPlan(
    val silent: List<UninstallCandidate>,
    val systemDialog: List<UninstallCandidate>,
    val skipped: List<UninstallCandidate>,
) {
    val actionable: Int get() = silent.size + systemDialog.size
    val isEmpty: Boolean get() = actionable == 0
}

object UninstallPlanner {
    /** Asla kaldırılmayacak paketler: MappMrules'un kendisi ve Shizuku (yetkiyi o sağlar). */
    fun protectedPackages(selfPkg: String) = setOf(selfPkg, "moe.shizuku.privileged.api")

    fun plan(candidates: List<UninstallCandidate>, shizukuReady: Boolean, selfPkg: String): UninstallPlan {
        val protectedSet = protectedPackages(selfPkg)
        val (skip, ok) = candidates.distinctBy { it.pkg }.partition { it.isSystem || it.pkg in protectedSet }
        return if (shizukuReady) UninstallPlan(ok, emptyList(), skip) else UninstallPlan(emptyList(), ok, skip)
    }

    /** Onay diyaloğundaki açıklama. */
    fun confirmText(plan: UninstallPlan): String = buildString {
        val names = (plan.silent + plan.systemDialog).map { it.label }
        append(
            when {
                names.isEmpty() -> Tx.t(R.string.uninst_none)
                names.size <= 4 -> Tx.t(R.string.uninst_will, names.joinToString(", "))
                else -> Tx.p(R.plurals.uninst_will_more, names.size - 3, names.take(3).joinToString(", "), names.size - 3)
            },
        )
        if (plan.silent.isNotEmpty()) append(Tx.t(R.string.uninst_silent_note))
        if (plan.systemDialog.isNotEmpty()) append(Tx.t(R.string.uninst_dialog_note))
        if (plan.skipped.isNotEmpty()) {
            append("\n\n")
            append(
                if (plan.skipped.size == 1) Tx.t(R.string.uninst_skipped_one, plan.skipped[0].label)
                else Tx.p(R.plurals.uninst_skipped_many, plan.skipped.size, plan.skipped.size),
            )
        }
    }

    /** Sonuç özeti: "3 uygulama kaldırıldı", "2 kaldırıldı, 1 kaldırılamadı: X" ... */
    fun summary(removed: List<String>, failed: List<String>, skipped: Int = 0): String {
        val parts = mutableListOf<String>()
        if (removed.isNotEmpty()) parts += if (failed.isEmpty() && skipped == 0) Tx.p(R.plurals.uninst_sum_removed_all, removed.size, removed.size) else Tx.p(R.plurals.uninst_sum_removed, removed.size, removed.size)
        if (failed.isNotEmpty()) parts += Tx.p(R.plurals.uninst_sum_failed, failed.size, failed.size) + if (failed.size <= 2) " (${failed.joinToString(", ")})" else ""
        if (skipped > 0) parts += Tx.p(R.plurals.uninst_sum_skipped, skipped, skipped)
        return if (parts.isEmpty()) Tx.t(R.string.uninst_sum_none) else parts.joinToString(", ")
    }
}

/** Ana ekran widget'ında hangi ikonların gösterileceği (en fazla [slots] kutu; taşarsa son kutu +N olur). */
object WidgetSlots {
    data class Layout(val icons: List<String>, val overflow: Int) {
        val rows: Int get() = if (icons.size + (if (overflow > 0) 1 else 0) > 4) 2 else 1
    }

    fun compute(members: List<String>, slots: Int = 8): Layout =
        if (members.size <= slots) Layout(members, 0)
        else Layout(members.take(slots - 1), members.size - (slots - 1))
}

/** Liste sıralaması için: grup üyelerini Türkçe alfabeye göre (kurallı olanlar üstte) sıralar. */
object GroupSorter {
    fun sortedNames(groups: List<AppGroup>): List<AppGroup> {
        val c = Collator.getInstance(TR).apply { strength = Collator.PRIMARY }
        return groups.sortedWith { a, b -> if (a.sortOrder != b.sortOrder) a.sortOrder - b.sortOrder else c.compare(a.name, b.name) }
    }
}
