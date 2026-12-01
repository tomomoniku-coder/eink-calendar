package app.halfmonth.calendar

import android.app.Activity
import android.content.ContentValues
import android.os.Bundle
import android.provider.CalendarContract.Events
import android.util.Log
import app.halfmonth.calendar.data.CalendarRepository
import app.halfmonth.calendar.widget.CalendarWidgetProvider
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.concurrent.thread
import kotlin.math.floor
import kotlin.math.sin

/**
 * 動作確認用：この端末の中だけのカレンダーを作り、今月と前後の月にサンプルの予定を入れる。
 * adb shell am start -n app.halfmonth.calendar/.DebugSeedActivity
 */
class DebugSeedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        thread {
            val repo = CalendarRepository(this)
            if (!repo.hasPermission()) {
                Log.w(TAG, "カレンダーの権限がありません")
            } else if (repo.calendars().any { it.name == "サンプル" }) {
                Log.i(TAG, "サンプルはすでに入っています")
            } else {
                seed(repo)
            }
            runOnUiThread {
                CalendarWidgetProvider.updateAll(this)
                finish()
            }
        }
    }

    private fun seed(repo: CalendarRepository) {
        val sample = repo.createLocalCalendar("サンプル", 0xFF3F8A70.toInt()) ?: return
        val family = repo.createLocalCalendar("家族", 0xFFC87A35.toInt()) ?: return
        val study = repo.createLocalCalendar("勉強", 0xFF4479BD.toInt()) ?: return
        val holidays = repo.createLocalCalendar("日本の祝日", 0xFFB04A3C.toInt()) ?: return
        val work = listOf("チーム朝会", "画面設計のレビュー", "お客様と要件の確認", "1on1 田中さん", "A社 打ち合わせ", "企画書の提出", "予算レビュー", "採用面接", "週報まとめ")
        val life = listOf("公園で朝の散歩" to family, "家族で図書館へ" to family, "ウクレレの練習" to sample, "ジム" to sample, "歯医者" to sample,
            "英会話レッスン" to study, "資格の勉強" to study, "友人と夕食" to sample, "美容院" to sample, "子どもの習い事の送迎" to family, "保護者会" to family)
        val times = listOf(450, 540, 600, 690, 780, 840, 930, 1020, 1110, 1170, 1200)
        val zone = ZoneId.systemDefault()
        var count = 0
        for (m in -1..1) {
            val ym = YearMonth.now().plusMonths(m.toLong())
            for (day in 1..ym.lengthOfMonth()) {
                val d = ym.atDay(day)
                val s = (d.year * 400 + d.monthValue * 32 + d.dayOfMonth).toDouble()
                val weekend = d.dayOfWeek.value >= 6
                val n = floor(rnd(s) * if (weekend) 4 else 6).toInt()
                if (rnd(s + 7) > 0.92) {
                    repo.insert(sample, if (weekend) "家族旅行" else "大阪出張", true, d.atStartOfDay(), d.atStartOfDay())
                    count++
                }
                val used = mutableSetOf<Int>()
                for (i in 0 until n) {
                    var ti = floor(rnd(s + i * 13 + 1) * times.size).toInt()
                    while (ti in used) ti = (ti + 1) % times.size
                    used += ti
                    val k = floor(rnd(s + i * 31 + 3) * (if (weekend) life.size else work.size + life.size)).toInt()
                    val (title, cal) = if (!weekend && k < work.size) work[k] to sample else life[(if (weekend) k else k - work.size) % life.size]
                    d.atTime(times[ti] / 60, times[ti] % 60).let { st -> repo.insert(cal, title, false, st, st.plusHours(1)) }
                    count++
                }
            }
        }
        // 繰り返しの予定（毎週月曜 8:30）。一覧から押すと端末のカレンダーアプリで開く
        val start = LocalDate.now().withDayOfMonth(1).atTime(8, 30).atZone(zone).toInstant().toEpochMilli()
        contentResolver.insert(Events.CONTENT_URI, ContentValues().apply {
            put(Events.CALENDAR_ID, sample)
            put(Events.TITLE, "週の計画")
            put(Events.DTSTART, start)
            put(Events.DURATION, "PT30M")
            put(Events.RRULE, "FREQ=WEEKLY;BYDAY=MO")
            put(Events.EVENT_TIMEZONE, zone.id)
        })
        // 祝日（祝日カレンダーとして扱われ、日付が赤・祝日名で表示される）。クリスマスと大晦日は休みでないので、名前だけ出て日付は黒のまま
        listOf("2026-11-03" to "文化の日", "2026-11-23" to "勤労感謝の日", "2026-12-25" to "クリスマス", "2026-12-31" to "大晦日", "2027-01-01" to "元日", "2027-01-11" to "成人の日")
            .forEach { (date, name) -> LocalDate.parse(date).atStartOfDay().let { st -> repo.insert(holidays, name, true, st, st) } }
        Log.i(TAG, "サンプルの予定を $count 件登録しました（UTC=${ZoneOffset.UTC}）")
    }

    private fun rnd(seed: Double): Double {
        val x = sin(seed) * 10000
        return x - floor(x)
    }

    companion object {
        private const val TAG = "DebugSeed"
    }
}
