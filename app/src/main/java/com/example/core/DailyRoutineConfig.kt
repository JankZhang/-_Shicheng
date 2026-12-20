package com.example.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Fixed daily meal & sleep routine slots rendered softly on the Calendar Day View timeline
 * and respected by Timeboxing auto-scheduling, while intentionally excluded from Agenda lists.
 */
enum class RoutineSlotKind(
    val id: String,
    val label: String,
    val defaultStartMin: Int,
    val defaultEndMin: Int,
    val colorArgb: Long
) {
    BREAKFAST("breakfast", "早餐", 7 * 60 + 30, 8 * 60, 0xFFF59E0B),
    LUNCH("lunch", "午餐", 12 * 60, 13 * 60, 0xFFEA580C),
    DINNER("dinner", "晚餐", 18 * 60, 19 * 60, 0xFFEC4899),
    SLEEP("sleep", "睡觉", 23 * 60, 7 * 60, 0xFF6366F1);

    companion object {
        fun fromId(id: String): RoutineSlotKind? = entries.firstOrNull { it.id == id }
    }
}

data class DailyRoutineSlot(
    val kind: RoutineSlotKind,
    val enabled: Boolean = false,
    val startMinute: Int = kind.defaultStartMin,
    val endMinute: Int = kind.defaultEndMin
) {
    val isCrossMidnight: Boolean
        get() = endMinute < startMinute

    fun formattedRange(): String {
        val s = formatMinute(startMinute)
        val e = formatMinute(endMinute)
        return if (isCrossMidnight) "$s – 次日 $e" else "$s – $e"
    }

    companion object {
        fun formatMinute(totalMin: Int): String {
            val safe = ((totalMin % 1440) + 1440) % 1440
            val h = safe / 60
            val m = safe % 60
            return "%02d:%02d".format(h, m)
        }
    }
}

data class RoutineDaySegment(
    val kind: RoutineSlotKind,
    val startMinute: Int,
    val endMinute: Int,
    val label: String,
    val isCrossMidnightPart: Boolean = false,
    val fullRangeText: String = ""
)

data class DailyRoutineConfig(
    val slots: List<DailyRoutineSlot> = defaultSlots()
) {
    fun slotOf(kind: RoutineSlotKind): DailyRoutineSlot =
        slots.firstOrNull { it.kind == kind } ?: DailyRoutineSlot(kind)

    fun withUpdated(updated: DailyRoutineSlot): DailyRoutineConfig {
        val next = RoutineSlotKind.entries.map { k ->
            if (k == updated.kind) updated else slotOf(k)
        }
        return DailyRoutineConfig(next)
    }

    fun enabledCount(): Int = slots.count { it.enabled }

    companion object {
        fun defaultSlots(): List<DailyRoutineSlot> =
            RoutineSlotKind.entries.map { DailyRoutineSlot(kind = it, enabled = false) }

        fun parse(json: String?): DailyRoutineConfig {
            if (json.isNullOrBlank()) return DailyRoutineConfig(defaultSlots())
            return runCatching {
                val arr = JSONArray(json)
                val byKind = LinkedHashMap<RoutineSlotKind, DailyRoutineSlot>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val kind = RoutineSlotKind.fromId(obj.optString("id")) ?: continue
                    val enabled = obj.optBoolean("enabled", false)
                    val startMin = obj.optInt("startMinute", kind.defaultStartMin).coerceIn(0, 1439)
                    val rawEndMin = obj.optInt("endMinute", kind.defaultEndMin).coerceIn(0, 1439)
                    val endMin = if (rawEndMin == startMin) (startMin + 30) % 1440 else rawEndMin
                    byKind[kind] = DailyRoutineSlot(
                        kind = kind,
                        enabled = enabled,
                        startMinute = startMin,
                        endMinute = endMin
                    )
                }
                val merged = RoutineSlotKind.entries.map { k ->
                    byKind[k] ?: DailyRoutineSlot(kind = k, enabled = false)
                }
                DailyRoutineConfig(merged)
            }.getOrElse { DailyRoutineConfig(defaultSlots()) }
        }

        fun serialize(config: DailyRoutineConfig): String {
            val arr = JSONArray()
            RoutineSlotKind.entries.forEach { k ->
                val slot = config.slotOf(k)
                arr.put(
                    JSONObject().apply {
                        put("id", slot.kind.id)
                        put("enabled", slot.enabled)
                        put("startMinute", slot.startMinute.coerceIn(0, 1439))
                        put("endMinute", slot.endMinute.coerceIn(0, 1439))
                    }
                )
            }
            return arr.toString()
        }

        /**
         * Expands enabled daily routine slots into non-empty minute segments within [0, 1440]
         * for rendering on a single calendar day. Cross-midnight ranges (e.g. 23:00–07:00)
         * cleanly split into [0, 420] (morning continuation) and [1380, 1440] (night start).
         */
        fun expandSegmentsForDay(config: DailyRoutineConfig): List<RoutineDaySegment> {
            val result = mutableListOf<RoutineDaySegment>()
            config.slots.filter { it.enabled }.forEach { slot ->
                val rangeText = slot.formattedRange()
                if (slot.startMinute == slot.endMinute) return@forEach
                if (slot.endMinute > slot.startMinute) {
                    result += RoutineDaySegment(
                        kind = slot.kind,
                        startMinute = slot.startMinute.coerceIn(0, 1439),
                        endMinute = slot.endMinute.coerceIn(1, 1440),
                        label = slot.kind.label,
                        isCrossMidnightPart = false,
                        fullRangeText = rangeText
                    )
                } else {
                    // Cross-midnight (e.g. 23:00 -> 07:00): morning tail + night start
                    if (slot.endMinute > 0) {
                        result += RoutineDaySegment(
                            kind = slot.kind,
                            startMinute = 0,
                            endMinute = slot.endMinute.coerceIn(1, 1440),
                            label = "${slot.kind.label}（续昨日）",
                            isCrossMidnightPart = true,
                            fullRangeText = rangeText
                        )
                    }
                    if (slot.startMinute < 1440) {
                        result += RoutineDaySegment(
                            kind = slot.kind,
                            startMinute = slot.startMinute.coerceIn(0, 1439),
                            endMinute = 1440,
                            label = "${slot.kind.label}（跨天）",
                            isCrossMidnightPart = true,
                            fullRangeText = rangeText
                        )
                    }
                }
            }
            return result.sortedBy { it.startMinute }
        }
    }
}
