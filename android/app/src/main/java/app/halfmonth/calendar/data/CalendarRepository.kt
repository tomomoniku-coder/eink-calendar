package app.halfmonth.calendar.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.core.content.ContextCompat
import app.halfmonth.calendar.model.CalEvent
import app.halfmonth.calendar.model.CalendarInfo
import app.halfmonth.calendar.model.DayData
import app.halfmonth.calendar.model.DayEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** 端末のカレンダー（CalendarContract）から予定を読み、予定を登録・更新する */
class CalendarRepository(context: Context) {
    private val app = context.applicationContext
    private val cr: ContentResolver get() = app.contentResolver

    fun hasPermission(): Boolean =
        granted(Manifest.permission.READ_CALENDAR) && granted(Manifest.permission.WRITE_CALENDAR)

    private fun granted(p: String) =
        ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED

    fun calendars(): List<CalendarInfo> {
        if (!hasPermission()) return emptyList()
        val proj = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR, Calendars.ACCOUNT_NAME,
            Calendars.CALENDAR_ACCESS_LEVEL, Calendars.OWNER_ACCOUNT, Calendars.VISIBLE,
        )
        val out = mutableListOf<CalendarInfo>()
        cr.query(Calendars.CONTENT_URI, proj, null, null, "${Calendars._ID} ASC")?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: ""
                out += CalendarInfo(
                    id = c.getLong(0),
                    name = name,
                    color = c.getInt(2),
                    account = c.getString(3) ?: "",
                    writable = c.getInt(4) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                    visible = c.getInt(6) == 1,
                    holiday = isHolidayCalendar(name, c.getString(5) ?: ""),
                )
            }
        }
        return out
    }

    /** Google カレンダーの「日本の祝日」などを祝日カレンダーとして扱う。祝日は予定の行ではなく祝日名として表示する */
    private fun isHolidayCalendar(name: String, owner: String) =
        owner.contains("#holiday@group.v.calendar.google.com") ||
            name.contains("祝日") || name.contains("Holidays", ignoreCase = true)

    /**
     * Google の「日本の祝日」カレンダーは、クリスマス・大晦日・銀行休業日・節分なども祝日と同じ形で入れており、
     * 説明文も同じ「祭日」なので、予定名が国民の祝日の名前かどうかで休みの日を見分ける。
     * 名前に日本語がない祝日カレンダー（英語版など）は見分けられないため、すべて休みとして扱う
     */
    private fun isDayOff(title: String): Boolean {
        if (title.none { Character.UnicodeScript.of(it.code) in JAPANESE_SCRIPTS }) return true
        return PUBLIC_HOLIDAYS.any { title.contains(it) }
    }

    /** from〜to の各日について、祝日名と予定（終日 → 時刻なし → 開始時刻の早い順）を返す */
    fun load(from: LocalDate, to: LocalDate): Map<LocalDate, DayData> {
        val events = HashMap<LocalDate, MutableList<DayEvent>>()
        val holidays = HashMap<LocalDate, String>()
        val daysOff = HashSet<LocalDate>()
        if (hasPermission()) {
            val cals = calendars().filter { it.visible }.associateBy { it.id }
            val zone = ZoneId.systemDefault()
            // 終日の予定は UTC の0時で保存されているため、前後1日ずつ広めに取得する
            val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
            val uri = Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, begin)
                ContentUris.appendId(it, end)
            }.build()
            val proj = arrayOf(
                Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
                Instances.DISPLAY_COLOR, Instances.CALENDAR_ID, Instances.RRULE, Instances.RDATE, Instances.STATUS,
                Instances.ORIGINAL_ID,
            )
            cr.query(uri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (!c.isNull(9) && c.getInt(9) == Events.STATUS_CANCELED) continue
                    val cal = cals[c.getLong(6)] ?: continue
                    val allDay = c.getInt(4) == 1
                    val ev = CalEvent(
                        eventId = c.getLong(0),
                        title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "（タイトルなし）",
                        begin = c.getLong(2),
                        end = c.getLong(3),
                        allDay = allDay,
                        color = c.getInt(5),
                        calendarId = cal.id,
                        // 繰り返しの予定の1回だけを変えたもの（ORIGINAL_ID がある）も、繰り返しの予定として扱う
                        recurring = !c.getString(7).isNullOrEmpty() || !c.getString(8).isNullOrEmpty() || !c.isNull(10),
                    )
                    val first = Instant.ofEpochMilli(ev.begin).atZone(if (allDay) ZoneOffset.UTC else zone)
                    val firstDate = first.toLocalDate()
                    val lastDate = if (allDay) {
                        later(firstDate, Instant.ofEpochMilli(ev.end).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1))
                    } else {
                        Instant.ofEpochMilli(maxOf(ev.begin, ev.end - 1)).atZone(zone).toLocalDate()
                    }
                    var d = later(firstDate, from)
                    val stop = earlier(lastDate, to)
                    while (d <= stop) {
                        if (cal.holiday) {
                            // 同じ日に記念日と祝日が両方あるときは、祝日の名前を出す
                            if (isDayOff(ev.title)) {
                                if (daysOff.add(d)) holidays[d] = ev.title
                            } else {
                                holidays.putIfAbsent(d, ev.title)
                            }
                        } else {
                            val minute = if (!allDay && d == firstDate) first.hour * 60 + first.minute else null
                            events.getOrPut(d) { mutableListOf() } += DayEvent(ev, minute)
                        }
                        d = d.plusDays(1)
                    }
                }
            }
        }
        val order = compareBy<DayEvent>(
            { when { it.event.allDay -> 0; it.startMinute == null -> 1; else -> 2 } },
            { it.startMinute ?: 0 },
            { it.event.title },
        )
        val out = LinkedHashMap<LocalDate, DayData>()
        var d = from
        while (d <= to) {
            out[d] = DayData(holidays[d], events[d].orEmpty().sortedWith(order), d in daysOff)
            d = d.plusDays(1)
        }
        return out
    }

    /** 重要イベント：繰り返しでない予定がある日だけを、その予定だけにして返す */
    fun loadImportant(from: LocalDate, to: LocalDate): Map<LocalDate, DayData> =
        load(from, to).mapValues { (_, d) -> d.copy(events = d.events.filter { !it.event.recurring }) }
            .filterValues { it.events.isNotEmpty() }

    private fun later(a: LocalDate, b: LocalDate) = if (a.isAfter(b)) a else b
    private fun earlier(a: LocalDate, b: LocalDate) = if (a.isBefore(b)) a else b

    /**
     * 新しい予定を登録する。終日の予定は start と end の日付（end の日も含む）を使い、時刻は使わない
     */
    fun insert(calendarId: Long, title: String, allDay: Boolean, start: LocalDateTime, end: LocalDateTime): Boolean {
        val v = ContentValues().apply {
            put(Events.CALENDAR_ID, calendarId)
            put(Events.TITLE, title)
            putTimes(this, allDay, start, end)
        }
        return cr.insert(Events.CONTENT_URI, v) != null
    }

    /** 繰り返しでない予定を更新する */
    fun update(ev: CalEvent, title: String, allDay: Boolean, start: LocalDateTime, end: LocalDateTime): Boolean {
        val v = ContentValues().apply {
            put(Events.TITLE, title)
            putTimes(this, allDay, start, end)
        }
        return cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, ev.eventId), v, null, null) > 0
    }

    /** 繰り返しでない予定を削除する */
    fun delete(ev: CalEvent): Boolean =
        cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, ev.eventId), null, null) > 0

    private fun putTimes(v: ContentValues, allDay: Boolean, start: LocalDateTime, end: LocalDateTime) {
        if (allDay) {
            // 終日の予定は、開始日の UTC の0時から、終了日の翌日の UTC の0時までとして保存する（CalendarContract の決まり）
            val s = start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val e = end.toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            v.put(Events.DTSTART, s)
            v.put(Events.DTEND, maxOf(e, s + 86_400_000L))
            v.put(Events.EVENT_TIMEZONE, "UTC")
            v.put(Events.ALL_DAY, 1)
        } else {
            val zone = ZoneId.systemDefault()
            v.put(Events.DTSTART, start.atZone(zone).toInstant().toEpochMilli())
            v.put(Events.DTEND, end.atZone(zone).toInstant().toEpochMilli())
            v.put(Events.EVENT_TIMEZONE, zone.id)
            v.put(Events.ALL_DAY, 0)
        }
    }

    /** Google アカウントがない端末向けに、この端末の中だけに保存するカレンダーを作る */
    fun createLocalCalendar(name: String = "この端末", color: Int = 0xFF3F8A70.toInt()): Long? {
        val account = "半月カレンダー"
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, account)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val v = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, account)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, name)
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, color)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, account)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, ZoneId.systemDefault().id)
        }
        return cr.insert(uri, v)?.lastPathSegment?.toLongOrNull()
    }
}

private val JAPANESE_SCRIPTS = setOf(Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA)

/** 国民の祝日に関する法律で休みになる日の名前。「憲法記念日 振替休日」のように名前の一部に含まれていても休みとする */
private val PUBLIC_HOLIDAYS = listOf(
    "元日", "成人の日", "建国記念の日", "天皇誕生日", "春分の日", "昭和の日", "憲法記念日", "みどりの日",
    "こどもの日", "海の日", "山の日", "敬老の日", "秋分の日", "体育の日", "スポーツの日", "文化の日", "勤労感謝の日",
    "振替休日", "国民の休日", "即位", "大喪の礼", "結婚の儀",
)
