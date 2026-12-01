package app.halfmonth.calendar.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.widget.RemoteViewsCompat
import app.halfmonth.calendar.MainActivity
import app.halfmonth.calendar.R
import app.halfmonth.calendar.data.CalendarRepository
import app.halfmonth.calendar.data.Prefs
import app.halfmonth.calendar.data.WidgetPrefs
import app.halfmonth.calendar.model.AppTheme
import app.halfmonth.calendar.model.DayData
import app.halfmonth.calendar.model.MonthLayout
import app.halfmonth.calendar.model.ViewMode
import app.halfmonth.calendar.model.formatMinute
import app.halfmonth.calendar.model.label
import app.halfmonth.calendar.model.weekdayLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * ホーム画面ウィジェット。アプリの設定と同じ並べ方で表示する。
 * 半月の表示：一覧の1行に「左のカードのn日目」と「右のカードのn日目」を並べ、カードの上・途中・下の部品をつないで2枚のカードに見せる。
 * 週の表示：一覧の1行に週カードを2枚（1週目と2週目、3週目と4週目…）並べる。
 * 今日を含む組によって、1・2週目は一番上、3・4週目は組を上の端に、5週目と次の週は一番下に置く。
 * 重要イベントの表示：繰り返しでない予定のある日だけを月ごとのカードにし、一覧の1行に2か月分ずつ並べる。
 * 1ヶ月表示（下の切り替えボタン）：上に日曜始まりの月のカレンダー、下に選んだ日の予定の一覧。
 * 日付を押すとウィジェットの中でその日を選び、一覧の予定や ＋ を押すとアプリを開く。
 */
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        // 週の表示では少し後にもう一度スクロールするので、それが済むまで受け取りを終わらせない
        val pending = goAsync()
        handler.postDelayed({ pending.finish() }, SECOND_SCROLL_DELAY + 500)
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                updateAll(context)
                return
            }
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        when (intent.action) {
            ACTION_PREV -> WidgetPrefs.shift(context, id, -1)
            ACTION_NEXT -> WidgetPrefs.shift(context, id, 1)
            ACTION_TODAY -> WidgetPrefs.reset(context, id)
            ACTION_IMPORTANT -> WidgetPrefs.toggleImportant(context, id)
            ACTION_VIEW -> WidgetPrefs.toggleMonthView(context, id)
            ACTION_SELECT -> WidgetPrefs.select(context, id, intent.getLongExtra(EXTRA_SELECT_DAY, LocalDate.now().toEpochDay()))
            else -> return
        }
        render(context, AppWidgetManager.getInstance(context), id)
    }

    /** ウィジェットの大きさを変えたときは、1ヶ月表示のマスに出す予定の件数を決め直す */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        render(context, manager, id)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetPrefs.delete(context, it) }
    }

    companion object {
        private const val ACTION_PREV = "app.halfmonth.calendar.widget.PREV"
        private const val ACTION_NEXT = "app.halfmonth.calendar.widget.NEXT"
        private const val ACTION_TODAY = "app.halfmonth.calendar.widget.TODAY"
        private const val ACTION_IMPORTANT = "app.halfmonth.calendar.widget.IMPORTANT"
        private const val ACTION_VIEW = "app.halfmonth.calendar.widget.VIEW"
        private const val ACTION_SELECT = "app.halfmonth.calendar.widget.SELECT"
        private const val EXTRA_SELECT_DAY = "select_day"

        private val handler = Handler(Looper.getMainLooper())
        /** 一番下までのスクロールが終わってから、3・4週目の組へスクロールし直すまでの時間（ミリ秒） */
        private const val SECOND_SCROLL_DELAY = 1000L

        /** widget_pair の日付を入れる枠。1行の中で ID が重ならないので、押した日付を正しく渡せる */
        private val LEFT_SLOTS = listOf(R.id.l0, R.id.l1, R.id.l2, R.id.l3, R.id.l4, R.id.l5, R.id.l6, R.id.l7, R.id.l8, R.id.l9, R.id.l10, R.id.l11, R.id.l12, R.id.l13, R.id.l14, R.id.l15, R.id.l16, R.id.l17, R.id.l18, R.id.l19, R.id.l20, R.id.l21, R.id.l22, R.id.l23, R.id.l24, R.id.l25, R.id.l26, R.id.l27, R.id.l28, R.id.l29, R.id.l30)
        private val RIGHT_SLOTS = listOf(R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5, R.id.r6, R.id.r7, R.id.r8, R.id.r9, R.id.r10, R.id.r11, R.id.r12, R.id.r13, R.id.r14, R.id.r15, R.id.r16, R.id.r17, R.id.r18, R.id.r19, R.id.r20, R.id.r21, R.id.r22, R.id.r23, R.id.r24, R.id.r25, R.id.r26, R.id.r27, R.id.r28, R.id.r29, R.id.r30)

        /** アプリで予定や表示の設定を変えたときに、置いてあるウィジェットをすべて描き直す */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))
                .forEach { render(context, manager, it) }
        }

        fun render(context: Context, manager: AppWidgetManager, id: Int, secondPass: Boolean = false) {
            val eink = Prefs.theme(context) == AppTheme.EINK
            val pkg = context.packageName
            val today = LocalDate.now()
            val ym = YearMonth.from(today).plusMonths(WidgetPrefs.offset(context, id).toLong())
            val important = WidgetPrefs.important(context, id)
            val monthView = WidgetPrefs.monthView(context, id) && !important
            val rv = RemoteViews(pkg, R.layout.widget_root)
            rv.setTextViewText(R.id.title, if (important) "重要イベント　${ym.label()}〜" else ym.label())
            // ウィジェットは前の見た目の指定を引き継いで描き直されるので、カラー版・E-ink 版のどちらでも毎回すべて指定する
            val textColor = if (eink) Color.BLACK else ContextCompat.getColor(context, R.color.text)
            val iconColor = if (eink) Color.BLACK else ContextCompat.getColor(context, R.color.on_tonal)
            rv.setInt(R.id.root, "setBackgroundResource", if (eink) R.drawable.widget_bg_eink else R.drawable.widget_bg)
            rv.setTextColor(R.id.title, textColor)
            rv.setTextColor(R.id.message, textColor)
            val lineColor = if (eink) Color.BLACK else ContextCompat.getColor(context, R.color.border)
            rv.setInt(R.id.title_line, "setBackgroundColor", lineColor)
            rv.setInt(R.id.bar_line, "setBackgroundColor", lineColor)
            listOf(
                R.id.btn_prev to ACTION_PREV, R.id.btn_next to ACTION_NEXT, R.id.btn_today to ACTION_TODAY, R.id.btn_important to ACTION_IMPORTANT,
            ).forEachIndexed { i, (view, action) ->
                val intent = Intent(context, CalendarWidgetProvider::class.java).setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                rv.setOnClickPendingIntent(
                    view,
                    PendingIntent.getBroadcast(context, id * 10 + i, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
                rv.setInt(view, "setBackgroundResource", if (eink) R.drawable.widget_btn_eink else R.drawable.widget_btn)
                rv.setInt(view, "setColorFilter", iconColor)
            }
            // 重要イベントを表示しているときは、塗りつぶした星を強調色のボタンで出す
            if (important) {
                rv.setImageViewResource(R.id.btn_important, R.drawable.ic_star_filled)
                rv.setInt(R.id.btn_important, "setBackgroundResource", if (eink) R.drawable.widget_btn_on_eink else R.drawable.widget_btn_on)
                rv.setInt(R.id.btn_important, "setColorFilter", Color.WHITE)
            } else {
                rv.setImageViewResource(R.id.btn_important, R.drawable.ic_star)
            }
            // 1ヶ月表示と「並べ方」の表示の切り替え。押すと切り替わる先の表示のアイコンを出す
            rv.setOnClickPendingIntent(
                R.id.btn_view,
                PendingIntent.getBroadcast(
                    context, id * 10 + 6,
                    Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_VIEW).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            rv.setImageViewResource(R.id.btn_view, if (WidgetPrefs.monthView(context, id)) R.drawable.ic_view_cards else R.drawable.ic_view_month)
            rv.setInt(R.id.btn_view, "setBackgroundResource", if (eink) R.drawable.widget_btn_eink else R.drawable.widget_btn)
            rv.setInt(R.id.btn_view, "setColorFilter", iconColor)
            // 設定ボタンはアプリのカレンダーを開く
            rv.setOnClickPendingIntent(
                R.id.btn_settings,
                PendingIntent.getActivity(context, id * 10 + 5, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            rv.setInt(R.id.btn_settings, "setBackgroundResource", if (eink) R.drawable.widget_btn_eink else R.drawable.widget_btn)
            rv.setInt(R.id.btn_settings, "setColorFilter", iconColor)

            val repo = CalendarRepository(context)
            if (!repo.hasPermission()) {
                rv.setViewVisibility(R.id.list, View.GONE)
                rv.setViewVisibility(R.id.month_box, View.GONE)
                rv.setViewVisibility(R.id.message, View.VISIBLE)
                rv.setOnClickPendingIntent(
                    R.id.message,
                    PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
                manager.updateAppWidget(id, rv)
                return
            }
            rv.setViewVisibility(R.id.list, if (monthView) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.month_box, if (monthView) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.message, View.GONE)
            rv.setTextViewText(R.id.message, context.getString(R.string.widget_need_permission))

            val style = Style(context, eink)
            if (monthView) {
                renderMonth(context, rv, id, ym, today, repo, style)
                manager.updateAppWidget(id, rv)
                return
            }
            val items = RemoteViewsCompat.RemoteCollectionItems.Builder()
            var todayRow = -1
            // 週の表示で、今日を含む組の番号（0 = 1・2週目）と組の数
            var todayPair = -1
            var pairCount = 0
            val base = ym.atDay(1).toEpochDay() * 100
            if (important) {
                val days = MonthLayout.importantRange(ym, today).let { (f, t) -> repo.loadImportant(f, t) }
                val pairs = MonthLayout.importantPairs(days)
                if (pairs.isEmpty()) {
                    rv.setViewVisibility(R.id.list, View.GONE)
                    rv.setViewVisibility(R.id.message, View.VISIBLE)
                    rv.setTextViewText(R.id.message, context.getString(R.string.no_important))
                }
                pairs.forEachIndexed { i, pair ->
                    val row = pairRow(pkg, s = style)
                    pair.forEachIndexed { side, (month, dates) ->
                        fillCard(context, row, side, month.label(), dates, null, days, today, style)
                    }
                    items.addItem(base + 80 + i, row)
                }
            } else if (Prefs.viewMode(context) == ViewMode.HALF) {
                val days = MonthLayout.loadRange(ym).let { (f, t) -> repo.load(f, t) }
                val (left, right) = MonthLayout.halves(ym)
                val rows = maxOf(left.size, right.size)
                for (i in 0 until rows) {
                    val row = newRow(pkg)
                    // 押した日付は、1行の中で ID が重ならない左右の枠（left・right）に持たせる
                    left.getOrNull(i)?.let {
                        row.addView(R.id.left, segment(context, it, i, left.size, days, today, style))
                        row.setOnClickFillInIntent(R.id.left, dayIntent(it))
                    }
                    right.getOrNull(i)?.let {
                        row.addView(R.id.right, segment(context, it, i, right.size, days, today, style))
                        row.setOnClickFillInIntent(R.id.right, dayIntent(it))
                    }
                    if (left.getOrNull(i) == today || right.getOrNull(i) == today) todayRow = i
                    items.addItem(base + i, row)
                }
            } else {
                // 1行に週カードを2枚（1週目と2週目、3週目と4週目…）並べる
                val days = MonthLayout.loadRange(ym).let { (f, t) -> repo.load(f, t) }
                val pairs = MonthLayout.weekPairs(ym)
                pairCount = pairs.size
                pairs.forEachIndexed { i, pair ->
                    val row = pairRow(pkg, s = style)
                    pair.forEachIndexed { side, week -> fillCard(context, row, side, null, week, ym, days, today, style) }
                    if (pair.any { today in it }) todayPair = i
                    items.addItem(base + 50 + i, row)
                }
            }
            items.setHasStableIds(true)
            RemoteViewsCompat.setRemoteAdapter(context, rv, id, R.id.list, items.build())

            // 日付を押すとアプリを開く。押した日付は各セルの fill-in intent で渡す
            val template = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            rv.setPendingIntentTemplate(
                R.id.list,
                PendingIntent.getActivity(context, 1000 + id, template, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE),
            )
            if (todayPair >= 0) {
                // 週の表示：1・2週目は一番上、3・4週目は組を上の端に、5週目と次の週は一番下に置く。
                // 一覧は「指定した行が見えるところまで」しかスクロールできず、上にある行へ戻るときだけ行が上の端にそろう。
                // そのため3・4週目は、いったん一番下までスクロールしてから、少し後に3・4週目の組へスクロールし直す
                val target = when {
                    todayPair == 0 -> 0
                    todayPair == 1 && secondPass -> 1
                    else -> pairCount - 1
                }
                rv.setScrollPosition(R.id.list, target)
                manager.updateAppWidget(id, rv)
                if (todayPair == 1 && pairCount > 2 && !secondPass) {
                    handler.postDelayed({ render(context, manager, id, secondPass = true) }, SECOND_SCROLL_DELAY)
                }
            } else {
                // 今日の行が見えるところまでスクロールする（上の方の行ならスクロールしない）
                rv.setScrollPosition(R.id.list, if (todayRow >= 0) todayRow else 0)
                manager.updateAppWidget(id, rv)
            }
        }

        /** 1ヶ月表示。上に月のカレンダー、下に選んだ日の予定の一覧を入れる */
        private fun renderMonth(c: Context, rv: RemoteViews, id: Int, ym: YearMonth, today: LocalDate, repo: CalendarRepository, s: Style) {
            val pkg = c.packageName
            val days = MonthLayout.loadRange(ym).let { (f, t) -> repo.load(f, t) }
            val weeks = MonthLayout.weeks(ym)
            val first = weeks.first().first()
            val last = weeks.last().last()
            // 選んだ日がこの月のカレンダーにないときは、今月なら今日、ほかの月なら1日を選ぶ
            val lines = monthLines(c, id)
            val selected = WidgetPrefs.selected(c, id)?.let { LocalDate.ofEpochDay(it) }
                ?.takeIf { !it.isBefore(first) && !it.isAfter(last) }
                ?: MonthLayout.defaultSelected(ym, today)

            // 月のカレンダー。ウィジェットは前の描画の部品を引き継ぐので、入れ直す前に消す
            rv.removeAllViews(R.id.mgrid)
            rv.setInt(R.id.mgrid, "setBackgroundResource", if (s.eink) R.drawable.widget_card_eink else R.drawable.widget_card)
            val head = RemoteViews(pkg, R.layout.widget_mweek)
            listOf("日", "月", "火", "水", "木", "金", "土").forEachIndexed { i, label ->
                val wd = RemoteViews(pkg, R.layout.widget_mwd)
                wd.setTextViewText(R.id.wd, label)
                if (s.eink) {
                    wd.setTextColor(R.id.wd, if (i == 0) Color.WHITE else Color.BLACK)
                    if (i == 0) wd.setInt(R.id.wd, "setBackgroundResource", R.drawable.wd_box_black)
                    if (i == 6) wd.setInt(R.id.wd, "setBackgroundResource", R.drawable.wd_box_outline)
                } else {
                    wd.setTextColor(R.id.wd, when (i) { 0 -> s.sun; 6 -> s.sat; else -> s.sub })
                }
                head.addView(R.id.mweek, wd)
            }
            rv.addView(R.id.mgrid, head)
            weeks.forEach { week ->
                rv.addView(R.id.mgrid, divider(c, s))
                val row = RemoteViews(pkg, R.layout.widget_mweek)
                week.forEachIndexed { i, date ->
                    if (i > 0) {
                        val line = RemoteViews(pkg, R.layout.widget_vline)
                        line.setInt(R.id.vline, "setBackgroundColor", if (s.eink) Color.BLACK else ContextCompat.getColor(c, R.color.rule))
                        row.addView(R.id.mweek, line)
                    }
                    row.addView(R.id.mweek, monthCell(c, id, date, days[date], date == today, date == selected, YearMonth.from(date) != ym, lines, s))
                }
                rv.addView(R.id.mgrid, row)
            }

            // 選んだ日の見出しと ＋（アプリを開いて登録の画面を出す）
            val data = days[selected]
            val title = SpannableStringBuilder("${selected.monthValue}月${selected.dayOfMonth}日（${selected.weekdayLabel()}）")
            data?.holiday?.let {
                val st = title.length
                title.append("  ").append(it)
                // 休みでない記念日（クリスマスなど）は赤字にしない
                if (data?.dayOff == true) title.setSpan(ForegroundColorSpan(s.sun), st, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(RelativeSizeSpan(0.85f), st, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            rv.setTextViewText(R.id.day_title, title)
            rv.setTextColor(R.id.day_title, s.text)
            val add = Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_EPOCH_DAY, selected.toEpochDay())
                .putExtra(MainActivity.EXTRA_ADD, true)
            rv.setOnClickPendingIntent(
                R.id.btn_add,
                PendingIntent.getActivity(c, id * 10 + 7, add, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            rv.setInt(R.id.btn_add, "setBackgroundResource", if (s.eink) R.drawable.widget_btn_on_eink else R.drawable.widget_btn_on)
            rv.setInt(R.id.btn_add, "setColorFilter", Color.WHITE)

            // 選んだ日の予定の一覧。予定を押すとアプリを開いて編集の画面を出す
            val events = data?.events.orEmpty()
            rv.setViewVisibility(R.id.day_list, if (events.isEmpty()) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.day_empty, if (events.isEmpty()) View.VISIBLE else View.GONE)
            rv.setTextColor(R.id.day_empty, s.sub)
            rv.setInt(R.id.day_list, "setBackgroundResource", if (s.eink) R.drawable.widget_card_eink else R.drawable.widget_card)
            val items = RemoteViewsCompat.RemoteCollectionItems.Builder()
            events.forEachIndexed { i, e ->
                val item = RemoteViews(pkg, R.layout.widget_day_item)
                item.setViewVisibility(R.id.item_line, if (i == 0) View.GONE else View.VISIBLE)
                item.setInt(R.id.item_line, "setBackgroundColor", if (s.eink) Color.BLACK else ContextCompat.getColor(c, R.color.rule))
                item.setTextColor(R.id.item_dot, if (s.eink) Color.BLACK else e.event.color)
                item.setTextViewText(
                    R.id.item_time,
                    when {
                        e.event.allDay -> "終日"
                        e.startMinute != null -> formatMinute(e.startMinute)
                        else -> ""
                    },
                )
                item.setTextColor(R.id.item_time, s.sub)
                item.setTextViewText(R.id.item_title, e.event.title)
                item.setTextColor(R.id.item_title, s.text)
                item.setOnClickFillInIntent(
                    R.id.item,
                    Intent().putExtra(MainActivity.EXTRA_EPOCH_DAY, selected.toEpochDay()).putExtra(MainActivity.EXTRA_EVENT_ID, e.event.eventId),
                )
                items.addItem(selected.toEpochDay() * 100 + i, item)
            }
            items.setHasStableIds(true)
            RemoteViewsCompat.setRemoteAdapter(c, rv, id, R.id.day_list, items.build())
            val template = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            rv.setPendingIntentTemplate(
                R.id.day_list,
                PendingIntent.getActivity(c, 2000 + id, template, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE),
            )
        }

        /**
         * 1ヶ月表示のマスに出す予定の行数（3〜0）。どの月もマスの高さを同じにするため、6週ある月に合わせて選ぶ。
         * 5週の月は、余った高さの分だけ下の一覧が広くなる。
         * 一覧に1行分ほどの場所が残る行数を選び、3行にするのは、ウィジェットを画面いっぱいに広げて一覧に2行分ほどの場所が残るときだけにする。
         * 高さは dp で、各部品の高さはエミュレーターの画面で測った値に合わせる（予定1行は約 12.5dp）
         */
        private fun monthLines(c: Context, id: Int): Int {
            val height = AppWidgetManager.getInstance(c).getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            if (height <= 0) return 2
            // 年月の帯と下のボタンの帯、1ヶ月表示の上の余白・曜日の見出し、選んだ日の見出し
            val fixed = 79 + 5 + 19 + 36
            for (lines in 3 downTo 1) {
                val cell = 15 + 1 + lines * 25 / 2 + 2 + 1
                val listRows = if (lines == 3) 2 else 1
                if (fixed + 6 * cell + listRows * 32 <= height) return lines
            }
            return 0
        }

        /**
         * 1ヶ月表示の1日分。予定名だけを lines 件まで出す。予定が lines 件より多い日は、最後の行に残りの件数を「＋N件」で出す
         * （lines が 0 なら「N件」）。
         * 押すとウィジェットの中でその日を選ぶ（アプリは開かない）
         */
        private fun monthCell(
            c: Context, id: Int, date: LocalDate, data: DayData?, isToday: Boolean, isSelected: Boolean, otherMonth: Boolean, lines: Int, s: Style,
        ): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_mcell)
            v.setFloat(R.id.mcell, "setAlpha", if (otherMonth) 0.45f else 1f)
            if (isSelected) v.setInt(R.id.mcell, "setBackgroundResource", if (s.eink) R.drawable.day_today_eink else R.drawable.day_today)
            val red = date.dayOfWeek == DayOfWeek.SUNDAY || data?.dayOff == true
            val blue = date.dayOfWeek == DayOfWeek.SATURDAY
            v.setTextViewText(R.id.mn, date.dayOfMonth.toString())
            if (s.eink) {
                // 日曜・祝日は黒地に白抜き、土曜は枠。今日は日付の段を黒地にして白黒を反転する
                if (isToday) v.setInt(R.id.mhead, "setBackgroundColor", Color.BLACK)
                val fg = if (isToday) Color.WHITE else Color.BLACK
                v.setTextColor(R.id.mn, fg)
                when {
                    red -> {
                        v.setInt(R.id.mn, "setBackgroundResource", if (isToday) R.drawable.wd_box_white else R.drawable.wd_box_black)
                        v.setTextColor(R.id.mn, if (isToday) Color.BLACK else Color.WHITE)
                    }
                    blue -> v.setInt(R.id.mn, "setBackgroundResource", if (isToday) R.drawable.wd_box_outline_white else R.drawable.wd_box_outline)
                }
            } else if (isToday) {
                v.setInt(R.id.mn, "setBackgroundResource", R.drawable.mnum_today)
                v.setTextColor(R.id.mn, Color.WHITE)
            } else {
                v.setTextColor(R.id.mn, when { red -> s.sun; blue -> s.sat; else -> s.text })
            }
            val events = data?.events.orEmpty()
            // 入りきらない日は、最後の行を件数の表示に使う
            val shown = if (events.size > lines) maxOf(lines - 1, 0) else events.size
            listOf(R.id.e1, R.id.e2, R.id.e3).forEachIndexed { i, view ->
                if (i >= lines) return@forEachIndexed
                val e = events.getOrNull(i)
                when {
                    i < shown && e != null -> {
                        v.setViewVisibility(view, View.VISIBLE)
                        v.setTextViewText(view, e.event.title)
                        v.setTextColor(view, s.text)
                        // 終日の予定は、E-ink 版は細い枠、カラー版は予定の色の薄い地にする
                        if (e.event.allDay) {
                            if (s.eink) v.setInt(view, "setBackgroundResource", R.drawable.mev_allday_eink)
                            else v.setInt(view, "setBackgroundColor", (e.event.color and 0x00FFFFFF) or 0x2E000000)
                        }
                    }
                    i == shown && events.size > lines -> {
                        v.setViewVisibility(view, View.VISIBLE)
                        v.setTextViewText(view, "＋${events.size - shown}件")
                        v.setTextColor(view, s.sub)
                    }
                    // どの日も同じ高さにするため、予定のない行も場所を残す
                    else -> v.setViewVisibility(view, View.INVISIBLE)
                }
            }
            if (lines == 0) {
                v.setViewVisibility(R.id.more, if (events.isEmpty()) View.INVISIBLE else View.VISIBLE)
                v.setTextViewText(R.id.more, "${events.size}件")
                v.setTextColor(R.id.more, s.sub)
            }
            val select = Intent(c, CalendarWidgetProvider::class.java)
                .setAction(ACTION_SELECT)
                // 日付ごとに別の PendingIntent にするため、日付を data に入れる
                .setData(android.net.Uri.parse("halfmonth://select/$id/${date.toEpochDay()}"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(EXTRA_SELECT_DAY, date.toEpochDay())
            v.setOnClickPendingIntent(
                R.id.mcell,
                PendingIntent.getBroadcast(c, 0, select, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            return v
        }

        /** ウィジェットで使う色（カラー版はアプリの色資源、E-ink 版は白黒） */
        private class Style(c: Context, val eink: Boolean) {
            val text = if (eink) Color.BLACK else ContextCompat.getColor(c, R.color.text)
            val sub = if (eink) Color.BLACK else ContextCompat.getColor(c, R.color.sub)
            val sun = if (eink) Color.BLACK else ContextCompat.getColor(c, R.color.sun)
            val sat = if (eink) Color.BLACK else ContextCompat.getColor(c, R.color.sat)
            val accent = if (eink) Color.BLACK else ContextCompat.getColor(c, R.color.accent)
        }

        /** 半月の表示の1行。一覧は行の部品を使い回すため、前に入れたカードを消してから使う */
        private fun newRow(pkg: String): RemoteViews {
            val row = RemoteViews(pkg, R.layout.widget_row)
            row.removeAllViews(R.id.left)
            row.removeAllViews(R.id.right)
            return row
        }

        /** 週の表示と重要イベントの表示の1行。左右のカードの枠をすべて隠した状態から使う */
        private fun pairRow(pkg: String, s: Style): RemoteViews {
            val row = RemoteViews(pkg, R.layout.widget_pair)
            for (card in listOf(R.id.lcard, R.id.rcard)) {
                row.setViewVisibility(card, View.INVISIBLE)
                row.setInt(card, "setBackgroundResource", if (s.eink) R.drawable.widget_card_eink else R.drawable.widget_card)
            }
            for (slot in LEFT_SLOTS + RIGHT_SLOTS) row.setViewVisibility(slot, View.GONE)
            row.setViewVisibility(R.id.ltitle, View.GONE)
            row.setViewVisibility(R.id.rtitle, View.GONE)
            return row
        }

        /**
         * 行の左（side = 0）または右（side = 1）のカードに日付セルを入れる。
         * ym を渡すと、その月でない日付（週の表示の前月・次月の日付）を薄くする。title を渡すとカードの上に出す
         */
        private fun fillCard(
            c: Context, row: RemoteViews, side: Int, title: String?, dates: List<LocalDate>, ym: YearMonth?,
            days: Map<LocalDate, DayData>, today: LocalDate, s: Style,
        ) {
            val slots = if (side == 0) LEFT_SLOTS else RIGHT_SLOTS
            row.setViewVisibility(if (side == 0) R.id.lcard else R.id.rcard, View.VISIBLE)
            if (title != null) {
                val t = if (side == 0) R.id.ltitle else R.id.rtitle
                row.setViewVisibility(t, View.VISIBLE)
                row.setTextViewText(t, title)
                row.setTextColor(t, s.text)
            }
            dates.take(slots.size).forEachIndexed { i, date ->
                val slot = slots[i]
                row.removeAllViews(slot)
                row.setViewVisibility(slot, View.VISIBLE)
                if (i > 0 || title != null) row.addView(slot, divider(c, s))
                val other = ym != null && YearMonth.from(date) != ym
                row.addView(slot, dayCell(c, date, days[date], date == today, other, s, R.layout.widget_day))
                row.setOnClickFillInIntent(slot, dayIntent(date))
            }
        }

        private fun dayIntent(date: LocalDate) = Intent().putExtra(MainActivity.EXTRA_EPOCH_DAY, date.toEpochDay())

        private fun dp(@Suppress("UNUSED_PARAMETER") pkg: String, v: Int): Int =
            (v * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

        /** 半月のカードの1日分。index が 0 ならカードの上端、count - 1 なら下端の部品にする */
        private fun segment(c: Context, date: LocalDate, index: Int, count: Int, days: Map<LocalDate, DayData>, today: LocalDate, s: Style): RemoteViews {
            val seg = RemoteViews(c.packageName, R.layout.widget_seg)
            val first = index == 0
            val last = index == count - 1
            val bg = when {
                first -> if (s.eink) R.drawable.seg_top_eink else R.drawable.seg_top
                last -> if (s.eink) R.drawable.seg_bottom_eink else R.drawable.seg_bottom
                else -> if (s.eink) R.drawable.seg_mid_eink else R.drawable.seg_mid
            }
            seg.setInt(R.id.seg, "setBackgroundResource", bg)
            val px1 = dp(c.packageName, 1)
            seg.setViewPadding(R.id.seg, px1, if (first) px1 else 0, px1, if (last) px1 else 0)
            if (!first) seg.addView(R.id.seg, divider(c, s))
            seg.addView(R.id.seg, dayCell(c, date, days[date], date == today, false, s, R.layout.widget_day_fill))
            return seg
        }

        private fun divider(c: Context, s: Style): RemoteViews {
            val line = RemoteViews(c.packageName, R.layout.widget_divider)
            line.setInt(R.id.divider, "setBackgroundColor", if (s.eink) Color.BLACK else ContextCompat.getColor(c, R.color.rule))
            return line
        }

        private fun dayCell(c: Context, date: LocalDate, data: DayData?, isToday: Boolean, otherMonth: Boolean, s: Style, layout: Int): RemoteViews {
            val v = RemoteViews(c.packageName, layout)
            v.setFloat(R.id.day_root, "setAlpha", if (otherMonth) 0.45f else 1f)
            val holiday = data?.holiday
            val red = date.dayOfWeek == DayOfWeek.SUNDAY || data?.dayOff == true
            val blue = date.dayOfWeek == DayOfWeek.SATURDAY
            v.setTextViewText(R.id.dnum, date.dayOfMonth.toString())
            v.setTextViewText(R.id.wd, date.weekdayLabel())

            if (!s.eink) {
                val color = when { red -> s.sun; blue -> s.sat; else -> s.text }
                v.setTextColor(R.id.dnum, color)
                v.setTextColor(R.id.wd, when { red -> s.sun; blue -> s.sat; else -> s.sub })
                if (isToday) {
                    v.setInt(R.id.day_root, "setBackgroundResource", R.drawable.day_today)
                    v.setInt(R.id.dnum, "setBackgroundResource", R.drawable.dnum_today)
                    v.setTextColor(R.id.dnum, Color.WHITE)
                    v.setTextColor(R.id.wd, s.accent)
                }
            } else {
                // E-ink 版：日曜・祝日は曜日を黒地に白抜き、土曜は枠。今日は日付の列を黒地にしてセルを太枠で囲む
                val fg = if (isToday) Color.WHITE else Color.BLACK
                v.setTextColor(R.id.dnum, fg)
                v.setTextColor(R.id.wd, fg)
                if (isToday) {
                    v.setInt(R.id.day_root, "setBackgroundResource", R.drawable.day_today_eink)
                    v.setInt(R.id.dcol, "setBackgroundColor", Color.BLACK)
                }
                when {
                    red -> {
                        v.setInt(R.id.wd, "setBackgroundResource", if (isToday) R.drawable.wd_box_white else R.drawable.wd_box_black)
                        v.setTextColor(R.id.wd, if (isToday) Color.BLACK else Color.WHITE)
                    }
                    blue -> v.setInt(R.id.wd, "setBackgroundResource", if (isToday) R.drawable.wd_box_outline_white else R.drawable.wd_box_outline)
                }
            }

            if (holiday != null) {
                val h = RemoteViews(c.packageName, R.layout.widget_event)
                h.setTextViewText(R.id.ev, holiday)
                h.setTextColor(R.id.ev, if (data?.dayOff == true) s.sun else s.text)
                h.setTextViewTextSize(R.id.ev, android.util.TypedValue.COMPLEX_UNIT_SP, 9f)
                v.addView(R.id.evs, h)
            }
            data?.events?.forEach { e ->
                val line = RemoteViews(c.packageName, R.layout.widget_event)
                val color = if (s.eink) Color.BLACK else e.event.color
                val sb = SpannableStringBuilder()
                if (e.event.allDay) {
                    if (s.eink) {
                        // 「終日」の文字だけを黒地に白で出し、予定名は普通の黒い文字にする
                        val labelStart = sb.length
                        sb.append(" 終日 ")
                        sb.setSpan(BackgroundColorSpan(Color.BLACK), labelStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.setSpan(ForegroundColorSpan(Color.WHITE), labelStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.append(" ").append(e.event.title)
                        line.setTextColor(R.id.ev, s.text)
                    } else {
                        line.setInt(R.id.ev, "setBackgroundResource", R.drawable.allday_color)
                        sb.append("▍", ForegroundColorSpan(color), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.append("終日 ").append(e.event.title)
                    }
                } else {
                    val dotStart = sb.length
                    sb.append("● ")
                    sb.setSpan(ForegroundColorSpan(color), dotStart, dotStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(RelativeSizeSpan(0.7f), dotStart, dotStart + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (e.startMinute != null) {
                        sb.append(formatMinute(e.startMinute), ForegroundColorSpan(s.sub), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.append(" ")
                    }
                    sb.append(e.event.title)
                    line.setTextColor(R.id.ev, s.text)
                }
                line.setTextViewText(R.id.ev, sb)
                v.addView(R.id.evs, line)
            }
            return v
        }
    }
}
