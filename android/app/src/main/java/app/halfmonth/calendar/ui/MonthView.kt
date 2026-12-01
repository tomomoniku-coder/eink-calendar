package app.halfmonth.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.halfmonth.calendar.CalendarViewModel
import app.halfmonth.calendar.model.DayData
import app.halfmonth.calendar.model.DayEvent
import app.halfmonth.calendar.model.MonthLayout
import app.halfmonth.calendar.model.dateLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private val WEEKDAY_LABELS = listOf("日", "月", "火", "水", "木", "金", "土")

/**
 * 1ヶ月表示。上に日曜始まりの月のカレンダー、下に選んだ日の予定の一覧を出す。
 * 日付を押すとその日を選んで下の一覧を入れ替える（登録の画面は開かない）。予定の追加は下の一覧の ＋ で行う
 */
@Composable
fun MonthCalendar(vm: CalendarViewModel, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MonthGrid(vm)
        DayPanel(vm, Modifier.weight(1f))
    }
}

@Composable
private fun MonthGrid(vm: CalendarViewModel) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.eink) 6.dp else 12.dp)
    val weeks = remember(vm.month) { MonthLayout.weeks(vm.month) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.card)
            .border(p.cardLine, p.border, shape),
    ) {
        Row(Modifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            WEEKDAY_LABELS.forEachIndexed { i, label ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { WeekdayHeader(label, i) }
            }
        }
        weeks.forEach { week ->
            Box(Modifier.fillMaxWidth().height(p.cardLine).background(p.rule))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                week.forEachIndexed { i, date ->
                    if (i > 0) Box(Modifier.width(p.cardLine).fillMaxHeight().background(p.rule))
                    MonthCell(
                        date = date,
                        data = vm.days[date],
                        isToday = date == vm.today,
                        isSelected = date == vm.selected,
                        otherMonth = YearMonth.from(date) != vm.month,
                        modifier = Modifier.weight(1f),
                    ) { vm.selectDay(date) }
                }
            }
        }
    }
}

/** 曜日の見出し。E-ink 版は日曜を黒地に白抜き、土曜を枠で囲む。カラー版は日曜を赤、土曜を青にする */
@Composable
private fun WeekdayHeader(label: String, index: Int) {
    val p = LocalPalette.current
    val box = RoundedCornerShape(3.dp)
    // 文字の上下の余白をなくして、どの曜日も同じ高さの中央に置く
    val (bg, fg, outline) = when {
        !p.eink -> Triple(null, when (index) { 0 -> p.sun; 6 -> p.sat; else -> p.sub }, null)
        index == 0 -> Triple(p.text, p.card, null)
        index == 6 -> Triple(null, p.text, p.text)
        else -> Triple(null, p.text, null)
    }
    Box(
        Modifier
            .size(15.dp)
            .then(if (bg != null) Modifier.clip(box).background(bg) else Modifier)
            .then(if (outline != null) Modifier.border(1.dp, outline, box) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, style = BoxedLabel)
    }
}

/** 月のカレンダーの1日分。予定名だけを4件まで出し、5件以上ある日は3件を出して4行目に残りの件数を「＋N件」で出す */
@Composable
private fun MonthCell(
    date: LocalDate,
    data: DayData?,
    isToday: Boolean,
    isSelected: Boolean,
    otherMonth: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val red = date.dayOfWeek == DayOfWeek.SUNDAY || data?.dayOff == true
    val blue = date.dayOfWeek == DayOfWeek.SATURDAY
    val events = data?.events.orEmpty()
    Box(
        modifier
            // どの月もマスの高さを同じにする。6週ある月は、その分だけ下の一覧が狭くなる
            .height(66.dp)
            .clipToBounds()
            .then(if (isSelected && !p.eink) Modifier.background(p.todayBg) else Modifier)
            .clickable(onClick = onClick),
    ) {
        // 前月・次月の日付は薄くする
        Column(Modifier.fillMaxWidth().alpha(if (otherMonth) 0.45f else 1f)) {
            // E-ink 版の今日は、日付の段を黒地にする
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(17.dp)
                    .then(if (isToday && p.eink) Modifier.background(p.text) else Modifier)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonthDateNumber(date, isToday, red, blue)
            }
            Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 1.dp, bottom = 2.dp)) {
                val shown = if (events.size > MONTH_LINES) MONTH_LINES - 1 else events.size
                events.take(shown).forEach { MonthEventLine(it) }
                if (events.size > MONTH_LINES) MonthLineText("＋${events.size - shown}件", p.sub, Modifier)
            }
        }
        // 選んだ日は枠で囲む
        if (isSelected) Box(Modifier.matchParentSize().border(2.dp, p.accent))
    }
}

/**
 * マスに出す予定の行数。マスの高さ 66dp は、日付の段 17dp と上下の余白 3dp と、予定1行 11dp（高さ 10dp と下の隙間 1dp）の4行分と、残りの 2dp
 */
private const val MONTH_LINES = 4

private val MonthEventStyle = TextStyle(
    fontSize = 8.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

private val DateNumberStyle = TextStyle(
    fontSize = 11.sp,
    lineHeight = 11.sp,
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/**
 * 日付の数字。E-ink 版は日曜・祝日を黒地に白抜き、土曜を枠で囲み、今日の段では白黒を反転する。
 * カラー版は日曜・祝日を赤、土曜を青にし、今日は青地に白抜きにする
 */
@Composable
private fun MonthDateNumber(date: LocalDate, isToday: Boolean, red: Boolean, blue: Boolean) {
    val p = LocalPalette.current
    val box = RoundedCornerShape(3.dp)
    val base = Modifier.widthIn(min = 16.dp).height(15.dp)
    val (bg, fg, outline) = if (p.eink) {
        val ink = if (isToday) Color.White else Color.Black
        val paper = if (isToday) Color.Black else Color.White
        when {
            red -> Triple(ink, paper, null)
            blue -> Triple(null, ink, ink)
            else -> Triple(null, ink, null)
        }
    } else {
        when {
            isToday -> Triple(p.accent, p.onAccent, null)
            red -> Triple(null, p.sun, null)
            blue -> Triple(null, p.sat, null)
            else -> Triple(null, p.text, null)
        }
    }
    val shape = if (!p.eink && isToday) RoundedCornerShape(8.dp) else box
    Box(
        base
            .then(if (bg != null) Modifier.clip(shape).background(bg) else Modifier)
            .then(if (outline != null) Modifier.border(1.dp, outline, shape) else Modifier)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("${date.dayOfMonth}", color = fg, style = DateNumberStyle)
    }
}

/** マスの中の予定1行。予定名だけを出す。終日の予定は E-ink 版で細い枠、カラー版で薄い色の地にする */
@Composable
private fun MonthEventLine(e: DayEvent) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(2.dp)
    val mark = when {
        !e.event.allDay -> Modifier
        p.eink -> Modifier.border(1.dp, p.text, shape)
        else -> Modifier.clip(shape).background(Color(e.event.color).copy(alpha = 0.18f))
    }
    MonthLineText(e.event.title, p.text, mark)
}

/**
 * マスの1行。日本語の文字は行の高さの指定より高く並ぶため、高さ 10dp の枠に入れて、文字を枠の上下の中央に置く
 */
@Composable
private fun MonthLineText(text: String, color: Color, mark: Modifier) {
    Box(
        Modifier.fillMaxWidth().padding(bottom = 1.dp).height(10.dp).then(mark).padding(horizontal = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            color = color,
            style = MonthEventStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.wrapContentHeight(unbounded = true),
        )
    }
}

/** 選んだ日の予定の一覧。予定を押すと編集、＋ で新しい予定を登録する */
@Composable
private fun DayPanel(vm: CalendarViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val date = vm.selected
    val data = vm.days[date]
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(date.dateLabel(), color = p.text, fontSize = 15.sp, maxLines = 1)
            data?.holiday?.let {
                Text(
                    it,
                    // 休みでない記念日（クリスマスなど）は赤字にしない
                    color = if (p.eink || data?.dayOff != true) p.text else p.sun,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp).weight(1f),
                )
            }
            // 祝日の名前がない日は、空きで ＋ を右端に置く
            if (data?.holiday == null) Spacer(Modifier.weight(1f))
            RoundIconButton(Icons.Filled.Add, "予定を追加", size = 38.dp, primary = true) {
                vm.openForm(date, null, fromList = false)
            }
        }
        val events = data?.events.orEmpty()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (events.isEmpty()) {
                Text(
                    "予定はありません",
                    color = p.sub,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                )
            } else {
                Panel {
                    events.forEachIndexed { i, e ->
                        if (i > 0) Divider()
                        EventRow(e) {
                            // 繰り返しの予定は、このアプリでは変更せず、端末のカレンダーアプリで開く
                            if (e.event.recurring) openInCalendarApp(ctx, e.event) else vm.openForm(date, e.event, fromList = false)
                        }
                    }
                }
            }
        }
    }
}
