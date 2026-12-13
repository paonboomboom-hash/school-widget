package ru.schoolwidget

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class Lesson(val subject: String, val room: String) {
    val isWindow: Boolean get() = subject.isBlank()
}

data class Bell(val start: LocalTime, val end: LocalTime)

enum class Kind { LESSON, WINDOW, BREAK, BEFORE, DONE, FREE }

data class NowInfo(
    val kind: Kind,
    val index: Int,          // 0-based слот текущего урока, -1 если нет
    val number: Int,         // номер урока для бейджа (1-based), 0 если нет
    val subject: String,
    val room: String,
    val untilTime: LocalTime?,
    val remainingSec: Long,
    val totalSec: Long,
    val nextNumber: Int,     // 0 = следующего нет
    val nextSubject: String,
    val nextRoom: String,
)

object ScheduleParser {
    private val dashes = setOf("—", "-", "–", "−", "_", "окно")

    private fun dayIndex(key: String): Int = when {
        key.startsWith("пн") || key.startsWith("пон") -> 0
        key.startsWith("вт") -> 1
        key.startsWith("ср") -> 2
        key.startsWith("чт") || key.startsWith("чет") -> 3
        key.startsWith("пт") || key.startsWith("пят") -> 4
        key.startsWith("сб") || key.startsWith("суб") -> 5
        key.startsWith("вс") || key.startsWith("вос") -> 6
        else -> -1
    }

    /** Формат строки: "Пн: Алгебра @204, —, Физика". Пропуск/тире = окно, кабинет после @. */
    fun parse(text: String): Map<DayOfWeek, List<Lesson>> {
        val res = LinkedHashMap<DayOfWeek, List<Lesson>>()
        for (raw in text.lines()) {
            val line = raw.trim()
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val idx = dayIndex(line.substring(0, colon).trim().lowercase())
            if (idx < 0) continue
            val items = line.substring(colon + 1).split(',').map { parseItem(it) }
            res[DayOfWeek.of(idx + 1)] = items.dropLastWhile { it.isWindow }
        }
        return res
    }

    private fun parseItem(raw: String): Lesson {
        val s = raw.trim()
        if (s.isEmpty() || s.lowercase() in dashes) return Lesson("", "")
        val at = s.indexOf('@')
        return if (at < 0) Lesson(s, "") else Lesson(s.substring(0, at).trim(), s.substring(at + 1).trim())
    }

    /** Формат: "1: 08:00-08:40" по строке на урок. */
    fun parseBells(text: String): List<Bell> {
        val re = Regex("""^\s*(\d+)\s*[:.)]?\s*(\d{1,2})[:.](\d{2})\s*[-–—]\s*(\d{1,2})[:.](\d{2})""")
        val out = ArrayList<Pair<Int, Bell>>()
        for (line in text.lines()) {
            val m = re.find(line) ?: continue
            val g = m.groupValues
            try {
                out += g[1].toInt() to Bell(
                    LocalTime.of(g[2].toInt(), g[3].toInt()),
                    LocalTime.of(g[4].toInt(), g[5].toInt())
                )
            } catch (_: Exception) { }
        }
        return out.sortedBy { it.first }.map { it.second }
    }

    fun compute(now: LocalDateTime, week: Map<DayOfWeek, List<Lesson>>, bells: List<Bell>): NowInfo {
        val lessons = week[now.dayOfWeek].orEmpty()
        val n = minOf(lessons.size, bells.size)
        val none = NowInfo(Kind.FREE, -1, 0, "", "", null, 0, 0, 0, "", "")
        val first = (0 until n).firstOrNull { !lessons[it].isWindow } ?: return none
        val t = now.toLocalTime().withNano(0)
        if (!t.isBefore(bells[n - 1].end)) return none.copy(kind = Kind.DONE)

        fun nextAfter(i: Int): Int = ((i + 1) until n).firstOrNull { !lessons[it].isWindow } ?: -1

        for (i in first until n) {
            val b = bells[i]
            if (t.isBefore(b.start)) {
                val j = (i until n).firstOrNull { !lessons[it].isWindow } ?: return none.copy(kind = Kind.DONE)
                val total = if (i == first) 3600L else Duration.between(bells[i - 1].end, b.start).seconds
                val rem = Duration.between(t, b.start).seconds
                return NowInfo(
                    if (i == first) Kind.BEFORE else Kind.BREAK, -1, j + 1, "", "", b.start,
                    rem, total, j + 1, lessons[j].subject, lessons[j].room
                )
            }
            if (t.isBefore(b.end)) {
                val l = lessons[i]
                val nx = nextAfter(i)
                return NowInfo(
                    if (l.isWindow) Kind.WINDOW else Kind.LESSON, i, i + 1, l.subject, l.room, b.end,
                    Duration.between(t, b.end).seconds, Duration.between(b.start, b.end).seconds,
                    if (nx >= 0) nx + 1 else 0,
                    if (nx >= 0) lessons[nx].subject else "", if (nx >= 0) lessons[nx].room else ""
                )
            }
        }
        return none.copy(kind = Kind.DONE)
    }

    /** Когда в следующий раз перерисовать виджет (epoch millis). */
    fun nextUpdateMillis(now: LocalDateTime, info: NowInfo): Long {
        val zone = ZoneId.systemDefault()
        val minute = now.withSecond(0).withNano(0).plusMinutes(1).plusSeconds(1)
        val target = when (info.kind) {
            Kind.LESSON, Kind.WINDOW, Kind.BREAK -> minute
            Kind.BEFORE -> if (info.remainingSec > 3600) now.plusMinutes(30) else minute
            Kind.DONE, Kind.FREE -> now.toLocalDate().plusDays(1).atTime(0, 5)
        }
        return target.atZone(zone).toInstant().toEpochMilli()
    }
}
