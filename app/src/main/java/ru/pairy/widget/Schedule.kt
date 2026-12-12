package ru.pairy.widget

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TreeMap

// Ваша группа. Чтобы сменить, поправьте здесь и пересоберите приложение.
const val GROUP = "ПО-201"

private const val API = "https://xn--80a3ae8b.xn--j1al4b.xn--p1ai/api/schedules/public"
private const val CACHE_MS = 30 * 60 * 1000L
private val FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DAYS = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

data class Lesson(val index: Int, val title: String, val room: String?)
data class Row(val title: String, val time: String)
data class Model(val now: Row?, val next: Row?, val error: Boolean, val triggerAt: Long)

private fun t(h: Int, m: Int): LocalTime = LocalTime.of(h, m)

// Звонки: пара целиком (начало первой половины - конец второй). Корпус 1.
private val WEEK = mapOf(
    0 to (t(8, 0) to t(8, 55)),
    1 to (t(9, 0) to t(10, 35)),
    2 to (t(10, 50) to t(12, 25)),
    3 to (t(12, 45) to t(14, 20)),
    4 to (t(14, 30) to t(16, 5)),
    5 to (t(16, 15) to t(17, 50))
)
private val SAT = mapOf(
    1 to (t(8, 0) to t(9, 35)),
    2 to (t(9, 45) to t(11, 20)),
    3 to (t(11, 30) to t(13, 5)),
    4 to (t(13, 15) to t(14, 50)),
    5 to (t(15, 0) to t(16, 0))
)

private fun slot(d: LocalDate, i: Int): Pair<LocalTime, LocalTime>? =
    if (d.dayOfWeek == DayOfWeek.SATURDAY) (SAT[i] ?: WEEK[i]) else WEEK[i]

private fun parse(body: String): List<Lesson> {
    val arr = JSONObject(body).optJSONArray("schedules") ?: return emptyList()
    val byIndex = TreeMap<Int, Lesson>()
    // сначала основное расписание, поверх него замены
    for (pass in listOf("main", "changes")) {
        for (k in 0 until arr.length()) {
            val s = arr.getJSONObject(k)
            if (s.optString("type") != pass) continue
            val ls = s.optJSONArray("lessons") ?: continue
            for (j in 0 until ls.length()) {
                val l = ls.getJSONObject(j)
                val idx = l.optInt("index")
                val title = if (l.isNull("subject_name")) "" else l.optString("subject_name")
                val room = if (l.isNull("cabinet")) null else l.optString("cabinet")
                byIndex[idx] = Lesson(idx, title, room)
            }
        }
    }
    return byIndex.values.toList()
}

private fun load(ctx: Context, d: LocalDate, force: Boolean): List<Lesson>? {
    val prefs = ctx.getSharedPreferences("cache", Context.MODE_PRIVATE)
    val key = d.format(FMT)
    val body = prefs.getString("b_$key", null)
    val ts = prefs.getLong("t_$key", 0L)
    if (body != null && !force && System.currentTimeMillis() - ts < CACHE_MS) {
        val cached = runCatching { parse(body) }.getOrNull()
        if (cached != null) return cached
    }
    try {
        val url = URL("$API?date=$key&group=" + URLEncoder.encode(GROUP, "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        val text = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val res = parse(text)
        prefs.edit().putString("b_$key", text).putLong("t_$key", System.currentTimeMillis()).apply()
        return res
    } catch (e: Exception) {
        return body?.let { runCatching { parse(it) }.getOrNull() }
    }
}

private fun row(l: Lesson, a: LocalTime, b: LocalTime, pre: String = ""): Row {
    val room = if (l.room.isNullOrBlank()) "" else " · каб. ${l.room}"
    val title = if (l.title.isBlank()) "Пара ${l.index}" else l.title
    return Row(title, "$pre${a.format(HM)}–${b.format(HM)}$room")
}

fun compute(ctx: Context, force: Boolean): Model {
    val zone = ZoneId.systemDefault()
    val nowDt = LocalDateTime.now()
    val today = nowDt.toLocalDate()
    val tm = nowDt.toLocalTime()
    val nowMs = System.currentTimeMillis()

    val lessons = load(ctx, today, force)
        ?: return Model(null, null, true, nowMs + 10 * 60 * 1000L)

    var now: Row? = null
    var next: Row? = null
    var boundary: LocalDateTime? = null

    for (l in lessons) {
        val s = slot(today, l.index) ?: continue
        val a = s.first
        val b = s.second
        if (now == null && !tm.isBefore(a) && tm.isBefore(b)) {
            now = row(l, a, b)
        } else if (next == null && a.isAfter(tm)) {
            next = row(l, a, b)
        }
        for (x in listOf(a, b)) {
            if (x.isAfter(tm)) {
                val dt = LocalDateTime.of(today, x)
                val cur = boundary
                if (cur == null || dt.isBefore(cur)) boundary = dt
            }
        }
    }

    if (next == null) {
        for (k in 1..7) {
            val d = today.plusDays(k.toLong())
            val ls = load(ctx, d, false) ?: break
            val l = ls.firstOrNull { slot(d, it.index) != null } ?: continue
            val s = slot(d, l.index)!!
            val pre = if (k == 1) "Завтра, " else DAYS[d.dayOfWeek.value - 1] + ", "
            next = row(l, s.first, s.second, pre)
            break
        }
    }

    val limit = nowMs + CACHE_MS
    val bd = boundary
    val trig = if (bd != null) {
        minOf(bd.atZone(zone).toInstant().toEpochMilli() + 5000, limit)
    } else {
        today.plusDays(1).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
    }
    return Model(now, next, false, trig)
}
