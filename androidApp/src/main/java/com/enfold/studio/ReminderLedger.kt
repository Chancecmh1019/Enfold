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

internal sealed interface CaptureReminderInstruction {
    data object None : CaptureReminderInstruction
    data object Unclear : CaptureReminderInstruction
    data class At(val dueAt: Long) : CaptureReminderInstruction
}

internal object ReminderRequest {
    private val dateTime = Regex("([0-9]{4}-[0-9]{2}-[0-9]{2})[ T]([0-9]{2}:[0-9]{2})")
    private val relativeEn = Regex("remind me in ([0-9]{1,5})\\s*(minute|hour|day)s?", RegexOption.IGNORE_CASE)
    private val relativeZh = Regex("(?:提醒我\\s*)?([0-9]{1,5})\\s*(分鐘|小時|天)\\s*後(?:\\s*提醒我)?")
    private val relativeJa = Regex("([0-9]{1,5})\\s*(分|時間|日)\\s*後に\\s*(?:リマインド|通知)してください")
    private val relativeKo = Regex("([0-9]{1,5})\\s*(분|시간|일)\\s*후에\\s*알려\\s*주세요")
    private val namedDay = Regex(
        "(今天|明天|後天|大後天)\\s*(?:(凌晨|早上|上午|中午|下午|晚上)\\s*)?" +
            "([0-9]{1,2})(?:\\s*:\\s*([0-9]{2})|\\s*點(?:(半)|\\s*([0-9]{1,2})\\s*分)?)",
    )
    private val explicitEn = Regex("^(?:please\\s+)?remind me\\b", RegexOption.IGNORE_CASE)
    private val explicitZh = Regex("^(?:請\\s*)?提醒我")
    private val zhOrder = Regex("^(?:請\\s*)?(?:今天|明天|後天|大後天|凌晨|早上|上午|中午|下午|晚上|[0-9]{4}-|[0-9]+\\s*(?:分鐘|小時|天))")
    private val explicitJa = Regex("^(?:[0-9]+|今日|明日|明後日).*?(?:リマインド|通知)してください")
    private val explicitKo = Regex("^(?:[0-9]+|오늘|내일|모레).*?알려\\s*주세요")
    private val alternative = Regex("^(?:或(?:是|者)?|還是|or\\b|alternatively\\b|または|もしくは|또는|아니면)",
        RegexOption.IGNORE_CASE)

    /**
     * Only a standalone instruction entered in the capture note may schedule. Media/OCR never
     * reaches this method; unchanged shared text is also excluded, even when more notes are added.
     */
    fun fromCaptureNote(note: String, sharedNote: String, clock: Clock): CaptureReminderInstruction {
        val imported = sharedNote.lineSequence().map(::comparisonKey).filter(String::isNotEmpty).toSet()
        val lines = note.lineSequence().map(String::trim).filter(String::isNotEmpty)
            .filterNot { comparisonKey(it) in imported }.toList()
        val commands = lines.filter { line ->
            val text = normalize(line)
            explicitEn.containsMatchIn(text) || explicitZh.containsMatchIn(text) ||
                zhOrder.containsMatchIn(text) && text.contains("提醒我") ||
                explicitJa.containsMatchIn(text) || explicitKo.containsMatchIn(text)
        }
        if (commands.isEmpty()) return CaptureReminderInstruction.None
        if (commands.size != 1 || lines.any { alternative.containsMatchIn(normalize(it)) }) {
            return CaptureReminderInstruction.Unclear
        }
        return parse(commands.single(), clock)?.let { CaptureReminderInstruction.At(it) }
            ?: parseWithPurpose(commands.single(), clock)?.let { CaptureReminderInstruction.At(it) }
            ?: CaptureReminderInstruction.Unclear
    }

    private val timeLikePurpose = Regex(
        "[0-9]|今天|明天|後天|下[週周]|星期|週[一二三四五六日天]|" +
            "[一二三四五六七八九十兩半]+\\s*(?:點|分鐘|小時)|再提醒|延後|改到|或者|或是|還是|" +
            "\\b(?:am|pm|tomorrow|tonight|yesterday|noon|midnight|in\\s+an?\\s+hour|" +
            "or|instead|reschedule|postpone|earlier|later)\\b",
        RegexOption.IGNORE_CASE,
    )

    private fun parseWithPurpose(command: String, clock: Clock): Long? {
        if (command.length > MAX_COMMAND_LENGTH || command.any(Char::isISOControl)) return null
        val line = normalize(command)
        fun acceptsPurpose(raw: String): Boolean {
            val purpose = raw.trimStart(' ', ',', '、', ':')
            return purpose.firstOrNull()?.isLetter() == true && !timeLikePurpose.containsMatchIn(purpose)
        }
        if (explicitEn.containsMatchIn(line)) {
            val delimiter = Regex("\\s+to\\s+", RegexOption.IGNORE_CASE).find(line) ?: return null
            return if (acceptsPurpose(line.substring(delimiter.range.last + 1))) {
                parse(line.substring(0, delimiter.range.first), clock)
            } else null
        }
        val marker = explicitZh.find(line)
        if (marker != null) {
            val timeAndPurpose = line.substring(marker.range.last + 1).trimStart(' ', ':')
            val time = sequenceOf(dateTime, namedDay, relativeZh).mapNotNull { it.find(timeAndPurpose) }
                .firstOrNull { it.range.first == 0 } ?: return null
            return if (acceptsPurpose(timeAndPurpose.substring(time.range.last + 1))) parse(time.value, clock) else null
        }
        if (zhOrder.containsMatchIn(line)) {
            val position = line.indexOf("提醒我")
            if (position >= 0 && acceptsPurpose(line.substring(position + "提醒我".length))) {
                return parse(line.substring(0, position), clock)
            }
        }
        return null
    }

    fun parse(command: String, clock: Clock): Long? {
        if (command.length > MAX_COMMAND_LENGTH || command.any { it.isISOControl() }) return null
        val text = normalize(command).replaceFirst(Regex("^please\\s+", RegexOption.IGNORE_CASE), "")
        val absolute = text.replaceFirst(Regex("^remind me at\\s+", RegexOption.IGNORE_CASE), "")
            .removePrefix("請").trimStart().removePrefix("提醒我").trimStart(' ', ':')
            .removeSuffix("提醒我").trim()
        val local = dateTime.matchEntire(absolute)?.let {
            runCatching { LocalDateTime.parse("${it.groupValues[1]}T${it.groupValues[2]}") }.getOrNull()
        } ?: namedDay.matchEntire(absolute)?.let {
            val period = it.groupValues[2]
            val hour = it.groupValues[3].toInt()
            val minute = if (it.groupValues[5] == "半") 30 else
                (it.groupValues[4] + it.groupValues[6]).toIntOrNull() ?: 0
            if (minute !in 0..59) return null
            val hourOfDay = when (period) {
                "" -> if (it.groupValues[4].isNotEmpty() && hour in 0..23 &&
                    (it.groupValues[3].length == 2 || hour > 12)) hour else return null
                "中午" -> if (hour == 12) 12 else return null
                "下午" -> if (hour in 1..12) hour % 12 + 12 else return null
                "晚上" -> if (hour in 1..11) hour + 12 else return null
                "凌晨", "早上", "上午" -> if (hour in 1..12) hour % 12 else return null
                else -> return null
            }
            val offset = when (it.groupValues[1]) {
                "今天" -> 0L
                "明天" -> 1L
                "後天" -> 2L
                "大後天" -> 3L
                else -> return null
            }
            LocalDate.now(clock).plusDays(offset).atTime(hourOfDay, minute)
        }
        if (local != null) return futureLocalTime(local, clock)

        val relative = relativeEn.matchEntire(text) ?: relativeZh.matchEntire(absolute) ?:
            relativeJa.matchEntire(text) ?: relativeKo.matchEntire(text) ?: return null
        val duration = when (relative.groupValues[2].lowercase(java.util.Locale.ROOT)) {
            "minute", "分鐘", "分", "분" -> 60_000L
            "hour", "小時", "時間", "시간" -> 3_600_000L
            else -> 86_400_000L
        }
        val delay = relative.groupValues[1].toLong() * duration
        return (clock.millis() + delay).takeIf { delay in 1..MAX_DELAY_MS }
    }

    fun futureLocalTime(local: LocalDateTime, clock: Clock): Long? {
        // A repeated or nonexistent time at a clock change is never guessed.
        val offset: ZoneOffset = clock.zone.rules.getValidOffsets(local).singleOrNull() ?: return null
        val date = local.toInstant(offset).toEpochMilli()
        val now = clock.millis()
        return date.takeIf { it > now && it - now <= MAX_DELAY_MS }
    }

    private fun normalize(line: String): String =
        java.text.Normalizer.normalize(line.trim(), java.text.Normalizer.Form.NFKC)
            .removeSuffix("。").removeSuffix(".").trim()

    private fun comparisonKey(line: String): String =
        normalize(line).replace(Regex("\\s+"), "").lowercase(java.util.Locale.ROOT)

    const val MAX_COMMAND_LENGTH = 150
    const val MAX_DELAY_MS = 366L * 86_400_000L
}
