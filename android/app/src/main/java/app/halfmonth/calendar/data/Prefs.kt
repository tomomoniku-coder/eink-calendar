package app.halfmonth.calendar.data

import android.content.Context
import app.halfmonth.calendar.model.AppTheme
import app.halfmonth.calendar.model.ViewMode

/** アプリの設定（配色、カレンダーの並べ方、予定を追加するカレンダー） */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun theme(c: Context): AppTheme =
        runCatching { AppTheme.valueOf(sp(c).getString("theme", null) ?: AppTheme.COLOR.name) }
            .getOrDefault(AppTheme.COLOR)

    fun setTheme(c: Context, t: AppTheme) = sp(c).edit().putString("theme", t.name).apply()

    fun viewMode(c: Context): ViewMode =
        runCatching { ViewMode.valueOf(sp(c).getString("view_mode", null) ?: ViewMode.HALF.name) }
            .getOrDefault(ViewMode.HALF)

    fun setViewMode(c: Context, m: ViewMode) = sp(c).edit().putString("view_mode", m.name).apply()

    /** 下のボタンで1ヶ月表示に切り替えているとき true。false のときは「並べ方」の表示 */
    fun monthView(c: Context): Boolean = sp(c).getBoolean("month_view", false)

    fun setMonthView(c: Context, on: Boolean) = sp(c).edit().putBoolean("month_view", on).apply()

    /** 新しい予定を入れるカレンダーの ID。設定していなければ -1 */
    fun addCalendar(c: Context): Long = sp(c).getLong("add_calendar", sp(c).getLong("last_calendar", -1))

    fun setAddCalendar(c: Context, id: Long) = sp(c).edit().putLong("add_calendar", id).apply()
}

/** ウィジェットごとに、今月から何か月ずらして表示しているか、重要イベント・1ヶ月表示にしているか、1ヶ月表示で選んだ日 */
object WidgetPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun offset(c: Context, id: Int): Int = sp(c).getInt("offset_$id", 0)

    /** 月を移したときは、1ヶ月表示で選んだ日も選び直す（今月なら今日、ほかの月なら1日） */
    fun shift(c: Context, id: Int, n: Int) = sp(c).edit().putInt("offset_$id", offset(c, id) + n).remove("selected_$id").apply()

    fun reset(c: Context, id: Int) = sp(c).edit().remove("offset_$id").remove("selected_$id").apply()

    fun monthView(c: Context, id: Int): Boolean = sp(c).getBoolean("month_$id", false)

    /** 1ヶ月表示と「並べ方」の表示を切り替える。重要イベントの表示はやめる */
    fun toggleMonthView(c: Context, id: Int) =
        sp(c).edit().putBoolean("month_$id", !monthView(c, id)).putBoolean("important_$id", false).apply()

    /** 1ヶ月表示で選んだ日（エポック日）。選んでいなければ null */
    fun selected(c: Context, id: Int): Long? = sp(c).getLong("selected_$id", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }

    fun select(c: Context, id: Int, epochDay: Long) = sp(c).edit().putLong("selected_$id", epochDay).apply()

    fun clearSelected(c: Context, id: Int) = sp(c).edit().remove("selected_$id").apply()

    fun important(c: Context, id: Int): Boolean = sp(c).getBoolean("important_$id", false)

    /** 重要イベントの表示を切り替える。切り替えたときは今月から表示する */
    fun toggleImportant(c: Context, id: Int) =
        sp(c).edit().putBoolean("important_$id", !important(c, id)).remove("offset_$id").apply()

    fun delete(c: Context, id: Int) =
        sp(c).edit().remove("offset_$id").remove("important_$id").remove("month_$id").remove("selected_$id").apply()
}
