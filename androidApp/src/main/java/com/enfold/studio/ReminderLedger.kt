package com.enfold.studio

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

internal data class Reminder(val captureId: String, val dueAt: Long)

internal class ReminderLedger(
    private val persist: (String) -> Unit,
    initial: String = "",
    private val capacity: Int = 2048,
) {
    private val rows = linkedMapOf<String, Reminder>()
    var enabled = false
        private set

    init {
        val lines = initial.lineSequence().iterator()
        if (lines.hasNext()) enabled = when (lines.next()) {
            "enabled" -> true
            "disabled", "" -> false
            else -> throw IllegalArgumentException("Invalid reminder ledger")
        }
        while (lines.hasNext()) {
            val line = lines.next()
            if (line.isEmpty()) continue
            val fields = line.split('\t')
            require(fields.size == 2 && validId(fields[0]))
            require(rows.put(fields[0], Reminder(fields[0], fields[1].toLong())) == null)
        }
    }

    @Synchronized fun get(id: String): Reminder? = rows[id]

    @Synchronized fun setEnabled(value: Boolean) {
        if (enabled == value) return
        save(rows, value)
        enabled = value
    }

    @Synchronized fun put(reminder: Reminder): Boolean {
        require(validId(reminder.captureId))
        if (rows[reminder.captureId] == reminder) return true
        if (rows.size >= capacity && reminder.captureId !in rows) return false
        val next = rows + (reminder.captureId to reminder)
        save(next, enabled)
        rows[reminder.captureId] = reminder
        return true
    }

    @Synchronized fun cancel(ids: Set<String>) {
        if (ids.none(rows::containsKey)) return
        val next = rows - ids
        save(next, enabled)
        rows.keys.removeAll(ids)
    }

    @Synchronized fun earliest(): Long? = rows.values.minOfOrNull(Reminder::dueAt)

    @Synchronized fun due(now: Long, limit: Int): List<Reminder> = rows.values
        .filter { it.dueAt <= now }.sortedBy(Reminder::dueAt).take(limit)

    private fun save(snapshot: Map<String, Reminder>, active: Boolean) = persist(buildString {
        appendLine(if (active) "enabled" else "disabled")
        for (reminder in snapshot.values) appendLine("${reminder.captureId}\t${reminder.dueAt}")
    })

    private fun validId(id: String): Boolean = id.length in 1..128 && id.none { it.isISOControl() }
}

internal object ReminderRequest {
    private val dateTime = Regex("([0-9]{4}-[0-9]{2}-[0-9]{2})[ T]([0-9]{2}:[0-9]{2})")
    private val relativeEn = Regex("remind me in ([0-9]{1,5})\\s*(minute|hour|day)s?", RegexOption.IGNORE_CASE)
    private val relativeZh = Regex("(?:提醒我\\s*)?([0-9]{1,5})\\s*(分鐘|小時|天)\\s*後(?:\\s*提醒我)?")
    private val relativeJa = Regex("([0-9]{1,5})\\s*(分|時間|日)\\s*後に\\s*(?:リマインド|通知)してください")
    private val relativeKo = Regex("([0-9]{1,5})\\s*(분|시간|일)\\s*후에\\s*알려\\s*주세요")
    private val tomorrow = Regex("明天\\s*(早上|上午|下午|晚上)\\s*([0-9]{1,2})\\s*點(?:(半)|\\s*([0-9]{1,2})\\s*分)?")

    fun parse(command: String, clock: Clock): Long? {
        if (command.length > MAX_COMMAND_LENGTH || command.any { it.isISOControl() }) return null
        val text = command.trim().replace('：', ':').removeSuffix("。").removeSuffix(".")
        val absolute = text.replaceFirst(Regex("^remind me at\\s+", RegexOption.IGNORE_CASE), "")
            .removePrefix("提醒我").removeSuffix("提醒我").trim()
        val local = dateTime.matchEntire(absolute)?.let {
            runCatching { LocalDateTime.parse("${it.groupValues[1]}T${it.groupValues[2]}") }.getOrNull()
        } ?: tomorrow.matchEntire(absolute)?.let {
            val hour = it.groupValues[2].toInt()
            val minute = if (it.groupValues[3] == "半") 30 else it.groupValues[4].toIntOrNull() ?: 0
            if (hour !in 1..12 || minute !in 0..59) return null
            val pm = it.groupValues[1] == "下午" || it.groupValues[1] == "晚上"
            LocalDate.now(clock).plusDays(1).atTime(hour % 12 + if (pm) 12 else 0, minute)
        }
        val now = clock.millis()
        val end = now + MAX_DELAY_MS
        if (local != null) {
            // Neither a repeated nor a nonexistent local time is guessed during a clock change.
            val offsets = clock.zone.rules.getValidOffsets(local)
            val offset: ZoneOffset = offsets.singleOrNull() ?: return null
            val date = local.toInstant(offset).toEpochMilli()
            return date.takeIf { it > now && it <= end }
        }
        val relative = relativeEn.matchEntire(text) ?: relativeZh.matchEntire(text) ?:
            relativeJa.matchEntire(text) ?: relativeKo.matchEntire(text) ?: return null
        val duration = when (relative.groupValues[2].lowercase(java.util.Locale.ROOT)) {
            "minute", "分鐘", "分", "분" -> 60_000L
            "hour", "小時", "時間", "시간" -> 3_600_000L
            else -> 86_400_000L
        }
        val delay = relative.groupValues[1].toLong() * duration
        return (now + delay).takeIf { delay in 1..MAX_DELAY_MS }
    }

    const val MAX_COMMAND_LENGTH = 150
    const val MAX_DELAY_MS = 366L * 86_400_000L
}
