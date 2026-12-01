package app.halfmonth.calendar

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.halfmonth.calendar.data.CalendarRepository
import app.halfmonth.calendar.data.Prefs
import app.halfmonth.calendar.model.AppTheme
import app.halfmonth.calendar.model.CalEvent
import app.halfmonth.calendar.model.CalendarInfo
import app.halfmonth.calendar.model.DayData
import app.halfmonth.calendar.model.MonthLayout
import app.halfmonth.calendar.model.ViewMode
import app.halfmonth.calendar.widget.CalendarWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** 下から出るシートの種類 */
sealed interface Sheet {
    data class DayList(val date: LocalDate) : Sheet
    data class Form(val date: LocalDate, val editing: CalEvent?, val fromList: Boolean) : Sheet
    data object Settings : Sheet
}

class CalendarViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CalendarRepository(app)

    var hasPermission by mutableStateOf(repo.hasPermission()); private set
    var theme by mutableStateOf(Prefs.theme(app)); private set
    var viewMode by mutableStateOf(Prefs.viewMode(app)); private set
    /** 下のボタンで1ヶ月表示に切り替えているとき true */
    var monthView by mutableStateOf(Prefs.monthView(app)); private set
    /** 1ヶ月表示で選んでいる日。下の一覧にこの日の予定を出す */
    var selected by mutableStateOf(LocalDate.now()); private set
    var addCalendarId by mutableStateOf(Prefs.addCalendar(app)); private set
    var month by mutableStateOf(YearMonth.now()); private set
    var today by mutableStateOf(LocalDate.now()); private set
    var days by mutableStateOf<Map<LocalDate, DayData>>(emptyMap()); private set
    var calendars by mutableStateOf<List<CalendarInfo>>(emptyList()); private set
    var sheet by mutableStateOf<Sheet?>(null); private set

    /** 重要イベント（繰り返しでない予定）だけを月ごとのカードで表示しているとき true */
    var important by mutableStateOf(false); private set
    /** 重要イベントの表示を始める月。‹ › でずらす */
    var importantStart by mutableStateOf(YearMonth.now()); private set
    var importantDays by mutableStateOf<Map<LocalDate, DayData>>(emptyMap()); private set

    /** 増えるたびに、カレンダーを今日の位置（今月でなければ先頭）へスクロールする */
    var scrollRequest by mutableIntStateOf(0); private set
    var saving by mutableStateOf(false); private set
    var errorMessage by mutableStateOf<String?>(null)

    private var firstLoadDone = false

    private suspend fun load(ym: YearMonth, scroll: Boolean) {
        if (!repo.hasPermission()) {
            hasPermission = false
            return
        }
        hasPermission = true
        today = LocalDate.now()
        val (d, c) = withContext(Dispatchers.IO) { MonthLayout.loadRange(ym).let { (f, t) -> repo.load(f, t) } to repo.calendars() }
        if (ym != month) return
        days = d
        calendars = c
        if (scroll) scrollRequest++
    }

    private suspend fun loadImportant() {
        if (!repo.hasPermission()) return
        val start = importantStart
        val (f, t) = MonthLayout.importantRange(start, LocalDate.now())
        val d = withContext(Dispatchers.IO) { repo.loadImportant(f, t) }
        if (start == importantStart) importantDays = d
    }

    /** 画面を開くたびに読み直す。最初の1回だけ今日の位置へスクロールする */
    fun onResume() {
        viewModelScope.launch {
            val first = !firstLoadDone
            firstLoadDone = true
            load(month, scroll = first)
            if (important) loadImportant()
        }
    }

    /** 重要イベントの表示と、ふだんの表示を切り替える */
    fun toggleImportant() {
        important = !important
        if (important) {
            importantStart = YearMonth.now()
            importantDays = emptyMap()
            viewModelScope.launch {
                loadImportant()
                scrollRequest++
            }
        } else {
            scrollRequest++
        }
    }

    private fun changeImportantStart(ym: YearMonth) {
        importantStart = ym
        importantDays = emptyMap()
        viewModelScope.launch {
            loadImportant()
            scrollRequest++
        }
    }

    fun onPermissionResult() {
        viewModelScope.launch {
            firstLoadDone = true
            load(month, true)
            updateWidgets()
        }
    }

    fun prevMonth() = if (important) changeImportantStart(importantStart.minusMonths(1)) else changeMonth(month.minusMonths(1))
    fun nextMonth() = if (important) changeImportantStart(importantStart.plusMonths(1)) else changeMonth(month.plusMonths(1))
    fun goToday() = if (important) changeImportantStart(YearMonth.now()) else changeMonth(YearMonth.now())

    private fun changeMonth(ym: YearMonth) {
        month = ym
        selected = MonthLayout.defaultSelected(ym, LocalDate.now())
        days = emptyMap()
        viewModelScope.launch { load(ym, true) }
    }

    /** 1ヶ月表示と「並べ方」の表示を切り替える。重要イベントを表示しているときは、それもやめる */
    fun toggleMonthView() {
        monthView = !monthView
        Prefs.setMonthView(getApplication(), monthView)
        important = false
        selected = MonthLayout.defaultSelected(month, LocalDate.now())
        scrollRequest++
    }

    /** 1ヶ月表示で日付を押したとき：その日を選び、下の一覧をその日の予定にする。登録の画面は開かない */
    fun selectDay(date: LocalDate) {
        selected = date
    }

    /** 日付を押したとき：予定がなければ登録、あれば一覧 */
    fun onDayClick(date: LocalDate) {
        if (days.containsKey(date)) {
            sheet = sheetFor(date)
            return
        }
        // 重要イベントの表示では、別の月の日付も押せる。その月の予定を読んでから開く
        month = YearMonth.from(date)
        days = emptyMap()
        viewModelScope.launch {
            load(month, false)
            if (hasPermission) sheet = sheetFor(date)
        }
    }

    private fun sheetFor(date: LocalDate): Sheet =
        if (days[date]?.events.isNullOrEmpty()) Sheet.Form(date, null, fromList = false) else Sheet.DayList(date)

    /**
     * ウィジェットから開いたとき。
     * 週カード・半月の日付を押したときは、その日の一覧（予定がなければ登録）を開く。
     * 1ヶ月表示の下の一覧の予定を押したときは eventId の予定の編集、＋ を押したときは add = true で登録を開く
     */
    fun openFromWidget(date: LocalDate, eventId: Long? = null, add: Boolean = false) {
        viewModelScope.launch {
            month = YearMonth.from(date)
            selected = date
            firstLoadDone = true
            load(month, true)
            if (!hasPermission) return@launch
            val ev = eventId?.let { id -> days[date]?.events?.firstOrNull { it.event.eventId == id }?.event }
            sheet = when {
                add -> Sheet.Form(date, null, fromList = false)
                // 繰り返しの予定はこのアプリでは変更しないので、その日の一覧を開く
                ev != null && !ev.recurring -> Sheet.Form(date, ev, fromList = false)
                ev != null -> Sheet.DayList(date)
                else -> sheetFor(date)
            }
        }
    }

    /** 一覧の「前の日」「次の日」。月をまたぐときはカレンダーもその月に切り替える */
    fun shiftDay(n: Long) {
        val s = sheet as? Sheet.DayList ?: return
        val d = s.date.plusDays(n)
        val ym = YearMonth.from(d)
        if (ym != month) {
            month = ym
            days = emptyMap()
            viewModelScope.launch {
                load(ym, false)
                sheet = Sheet.DayList(d)
            }
        } else {
            sheet = Sheet.DayList(d)
        }
    }

    fun openForm(date: LocalDate, ev: CalEvent?, fromList: Boolean) {
        sheet = Sheet.Form(date, ev, fromList)
    }

    fun openSettings() {
        sheet = Sheet.Settings
    }

    fun closeSheet() {
        sheet = null
    }

    fun backFromForm() {
        val f = sheet as? Sheet.Form
        sheet = if (f?.fromList == true) Sheet.DayList(f.date) else null
    }

    /** 予定を書き込めるカレンダー（祝日カレンダーは除く） */
    val writableCalendars: List<CalendarInfo> get() = calendars.filter { it.writable && !it.holiday }

    /** 新しい予定を入れるカレンダー。設定で選んだものがなければ、書き込める最初のカレンダー */
    val addCalendar: CalendarInfo?
        get() = writableCalendars.let { w -> w.firstOrNull { it.id == addCalendarId } ?: w.firstOrNull() }

    fun changeAddCalendar(id: Long) {
        Prefs.setAddCalendar(getApplication(), id)
        addCalendarId = id
    }

    fun save(form: Sheet.Form, title: String, allDay: Boolean, start: LocalDateTime, end: LocalDateTime) {
        val calendarId = addCalendar?.id ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    if (form.editing != null) repo.update(form.editing, title, allDay, start, end)
                    else repo.insert(calendarId, title, allDay, start, end)
                }.getOrDefault(false)
            }
            load(month, false)
            if (important) loadImportant()
            updateWidgets()
            saving = false
            if (ok) backFromForm() else errorMessage = "予定を保存できませんでした"
        }
    }

    /** 編集中の予定を削除して、登録画面を閉じる（一覧から開いたときは一覧に戻る） */
    fun delete(form: Sheet.Form) {
        val ev = form.editing ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { repo.delete(ev) }.getOrDefault(false) }
            load(month, false)
            if (important) loadImportant()
            updateWidgets()
            saving = false
            if (ok) backFromForm() else errorMessage = "予定を削除できませんでした"
        }
    }

    fun changeTheme(t: AppTheme) {
        Prefs.setTheme(getApplication(), t)
        theme = t
        viewModelScope.launch { updateWidgets() }
    }

    /** 設定で並べ方を選んだときは、1ヶ月表示をやめてその並べ方で表示する */
    fun changeViewMode(m: ViewMode) {
        Prefs.setViewMode(getApplication(), m)
        viewMode = m
        Prefs.setMonthView(getApplication(), false)
        monthView = false
        scrollRequest++
        viewModelScope.launch { updateWidgets() }
    }

    fun createLocalCalendar() {
        viewModelScope.launch {
            val (id, list) = withContext(Dispatchers.IO) { repo.createLocalCalendar() to repo.calendars() }
            calendars = list
            if (id != null) changeAddCalendar(id)
        }
    }

    private suspend fun updateWidgets() = withContext(Dispatchers.IO) {
        CalendarWidgetProvider.updateAll(getApplication())
    }
}
