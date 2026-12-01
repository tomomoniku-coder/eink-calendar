package app.halfmonth.calendar.model

import java.time.LocalDate
import java.time.YearMonth

/** カレンダーの予定1件。繰り返しの予定は、その回の開始・終了時刻を持つ */
data class CalEvent(
    val eventId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int,
    val calendarId: Long,
    val recurring: Boolean,
)

/** 日付セルに並べる1行。startMinute はその日の0時からの分で、時刻を出さない行（終日・2日目以降）は null */
data class DayEvent(val event: CalEvent, val startMinute: Int?)

/**
 * 1日分の表示内容。holiday は祝日カレンダーにある名前で、クリスマスなどの休みでない記念日も入る。
 * dayOff は国民の祝日・振替休日・国民の休日のときだけ true にし、日付を赤字にするかをこれで決める
 */
data class DayData(val holiday: String?, val events: List<DayEvent>, val dayOff: Boolean = false)

data class CalendarInfo(
    val id: Long,
    val name: String,
    val color: Int,
    val account: String,
    val writable: Boolean,
    val visible: Boolean,
    val holiday: Boolean,
)

enum class AppTheme { COLOR, EINK }

/** カレンダーの並べ方。HALF は左に1〜15日・右に16日〜月末の2枚のカード、WEEK は日曜〜土曜の週カードを左右の列に分けて並べる */
enum class ViewMode { HALF, WEEK }

object MonthLayout {
    /** 左のカード（1〜15日）と右のカード（16日〜月末）の日付 */
    fun halves(ym: YearMonth): Pair<List<LocalDate>, List<LocalDate>> =
        (1..15).map { ym.atDay(it) } to (16..ym.lengthOfMonth()).map { ym.atDay(it) }

    /** 月を日曜〜土曜の週に分ける。月初と月末の週には前月・次月の日付も入れる */
    fun weeks(ym: YearMonth): List<List<LocalDate>> {
        var d = ym.atDay(1).let { it.minusDays((it.dayOfWeek.value % 7).toLong()) }
        val out = mutableListOf<List<LocalDate>>()
        while (!d.isAfter(ym.atEndOfMonth())) {
            out += (0L until 7L).map { d.plusDays(it) }
            d = d.plusDays(7)
        }
        return out
    }

    /**
     * 週カードを2枚ずつ組にして、1組を左右に並べる（1週目と2週目、3週目と4週目…）。
     * 週の数が奇数のときは、最後の週の次の週（次月の週）を足して組をそろえる
     */
    /** 1ヶ月表示で、選んだ日がないときに選ぶ日。今月なら今日、ほかの月なら1日 */
    fun defaultSelected(ym: YearMonth, today: LocalDate): LocalDate = if (YearMonth.from(today) == ym) today else ym.atDay(1)

    fun weekPairs(ym: YearMonth): List<List<List<LocalDate>>> {
        val w = weeks(ym).toMutableList()
        if (w.size % 2 == 1) w += w.last().map { it.plusDays(7) }
        return w.chunked(2)
    }

    /** 予定を読み込む範囲。週カードの表示で前月・次月の日付も出すため、その分も含める */
    fun loadRange(ym: YearMonth): Pair<LocalDate, LocalDate> = weekPairs(ym).let { it.first().first().first() to it.last().last().last() }

    /** 重要イベントの表示で読む範囲。start の月から12か月分。今月から表示するときは、今日より前の日は含めない */
    fun importantRange(start: YearMonth, today: LocalDate): Pair<LocalDate, LocalDate> {
        val from = if (start == YearMonth.from(today)) today else start.atDay(1)
        return from to start.plusMonths(11).atEndOfMonth()
    }

    /** 重要イベントのある日を月ごとにまとめ、月のカードを2枚ずつ組にする（左上→右上→左下→右下の順に並べる） */
    fun importantPairs(days: Map<LocalDate, DayData>): List<List<Pair<YearMonth, List<LocalDate>>>> =
        days.keys.sorted().groupBy { YearMonth.from(it) }.toList().chunked(2)
}

private val WEEKDAYS = arrayOf("日", "月", "火", "水", "木", "金", "土")

fun LocalDate.weekdayLabel(): String = WEEKDAYS[dayOfWeek.value % 7]

fun LocalDate.dateLabel(): String = "${monthValue}月${dayOfMonth}日（${weekdayLabel()}）"

fun formatMinute(m: Int): String = "%02d:%02d".format(m / 60, m % 60)

fun YearMonth.label(): String = "${year}年${monthValue}月"
