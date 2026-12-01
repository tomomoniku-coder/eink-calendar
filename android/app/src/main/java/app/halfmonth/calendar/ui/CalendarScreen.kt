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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import app.halfmonth.calendar.CalendarViewModel
import app.halfmonth.calendar.R
import app.halfmonth.calendar.model.DayData
import app.halfmonth.calendar.model.DayEvent
import app.halfmonth.calendar.model.MonthLayout
import app.halfmonth.calendar.model.ViewMode
import app.halfmonth.calendar.model.formatMinute
import app.halfmonth.calendar.model.label
import app.halfmonth.calendar.model.weekdayLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
fun CalendarScreen(vm: CalendarViewModel) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Column(Modifier.fillMaxSize()) {
            // 年月の帯は、下のボタンの帯と同じ地の色にし、境目に線を引く
            Text(
                if (vm.important) "重要イベント　${vm.importantStart.label()}〜" else vm.month.label(),
                color = p.text,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(p.card).padding(top = 10.dp, bottom = 10.dp),
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
            if (vm.monthView && !vm.important) MonthCalendar(vm, Modifier.weight(1f)) else MonthBody(vm, Modifier.weight(1f))
            // 月の移動と今日に戻るボタンは、右手の親指で押しやすいように右下に寄せる
            BottomBar {
                RoundIconButton(Icons.Outlined.Settings, "設定") { vm.openSettings() }
                Gap()
                // 1ヶ月表示と「並べ方」の表示を切り替える。押すと切り替わる先の表示のアイコンを出す
                RoundIconButton(
                    ImageVector.vectorResource(if (vm.monthView) R.drawable.ic_view_cards else R.drawable.ic_view_month),
                    when {
                        !vm.monthView -> "1ヶ月表示に切り替える"
                        vm.viewMode == ViewMode.HALF -> "半月の表示に切り替える"
                        else -> "1週間ごとのカードに切り替える"
                    },
                ) { vm.toggleMonthView() }
                Spacer(Modifier.weight(1f))
                // 重要イベントを表示しているときは、塗りつぶした星を強調色のボタンで出す
                RoundIconButton(
                    if (vm.important) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    "重要イベント",
                    primary = vm.important,
                ) { vm.toggleImportant() }
                Gap(GroupGap)
                RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前の月") { vm.prevMonth() }
                Gap()
                RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "次の月") { vm.nextMonth() }
                Gap(GroupGap)
                RoundIconButton(Icons.Filled.Refresh, "今日に戻る") { vm.goToday() }
            }
        }
        SheetHost(vm)
    }
}

@Composable
private fun MonthBody(vm: CalendarViewModel, modifier: Modifier) {
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    var contentCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // 月や並べ方を変えたら、前の表示の今日のセルの位置は使わない
    var todayCoords by remember(vm.month, vm.viewMode, vm.important, vm.importantStart) { mutableStateOf<LayoutCoordinates?>(null) }
    val onTodayPositioned: (LayoutCoordinates) -> Unit = { todayCoords = it }
    // 週カードの表示で、今日を含む組の番号（0 = 1・2週目）と、その組の行の位置
    val weekPairs = remember(vm.month) { MonthLayout.weekPairs(vm.month) }
    val todayPair = weekPairs.indexOfFirst { pair -> pair.any { vm.today in it } }
    var todayPairCoords by remember(vm.month, vm.viewMode, vm.important) { mutableStateOf<LayoutCoordinates?>(null) }

    Box(modifier.fillMaxWidth().onSizeChanged { viewport = it.height }.verticalScroll(scroll)) {
        val content = Modifier.fillMaxWidth().padding(6.dp).onGloballyPositioned { contentCoords = it }
        when {
            vm.important -> {
                // 重要イベントのある月のカードを、左上→右上→左下→右下の順に並べる
                val pairs = remember(vm.importantDays) { MonthLayout.importantPairs(vm.importantDays) }
                if (pairs.isEmpty()) {
                    Text(
                        "この先1年に、繰り返しでない予定はありません",
                        color = LocalPalette.current.sub,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    )
                } else {
                    CardPairs(pairs, content) { (ym, dates), m ->
                        DaysCard(dates, vm, m, onTodayPositioned, title = ym.label(), data = vm.importantDays, otherMonth = { false })
                    }
                }
            }
            vm.viewMode == ViewMode.HALF -> {
                val (left, right) = remember(vm.month) { MonthLayout.halves(vm.month) }
                Row(content, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (dates in listOf(left, right)) {
                        DaysCard(dates, vm, Modifier.weight(1f), onTodayPositioned)
                    }
                }
            }
            else -> {
                // 1週目と2週目、3週目と4週目…を左右に並べる
                CardPairs(
                    weekPairs,
                    content,
                    onPairPositioned = { i, coords -> if (i == todayPair) todayPairCoords = coords },
                ) { week, m -> DaysCard(week, vm, m, onTodayPositioned) }
            }
        }
    }

    // 半月・重要イベントの表示では、今日のセルを表示枠の上から35%に置く。月の上の方の日付はスクロール0のまま、
    // 下の方の日付は一番下までスクロールした位置で止まる（scrollTo が範囲内に収める）
    LaunchedEffect(vm.scrollRequest) {
        if (vm.scrollRequest == 0) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val c = contentCoords
        // 週カードの表示では、今日を含む組で位置を決める。
        // 1・2週目は一番上、3・4週目は組を表示枠の中央、5週目以降（5週目と次の週）は一番下
        if (!vm.important && vm.viewMode == ViewMode.WEEK && todayPair >= 0) {
            val r = todayPairCoords
            when {
                todayPair == 0 -> scroll.scrollTo(0)
                todayPair >= 2 -> scroll.scrollTo(scroll.maxValue)
                c != null && r != null && c.isAttached && r.isAttached -> {
                    val y = c.localPositionOf(r, Offset.Zero).y
                    scroll.scrollTo((y + r.size.height / 2f - viewport / 2f).roundToInt().coerceAtLeast(0))
                }
                else -> scroll.scrollTo(0)
            }
            return@LaunchedEffect
        }
        val t = todayCoords
        if (c == null || t == null || !t.isAttached || !c.isAttached) {
            scroll.scrollTo(0)
            return@LaunchedEffect
        }
        val y = c.localPositionOf(t, Offset.Zero).y
        scroll.scrollTo((y - viewport * 0.35f).roundToInt().coerceAtLeast(0))
    }
}

/** カードを2枚ずつ横に並べ、組を縦に積む。同じ行の2枚は高さをそろえる */
@Composable
private fun <T> CardPairs(
    pairs: List<List<T>>,
    modifier: Modifier,
    onPairPositioned: ((Int, LayoutCoordinates) -> Unit)? = null,
    card: @Composable (T, Modifier) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        pairs.forEachIndexed { i, pair ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .then(if (onPairPositioned != null) Modifier.onGloballyPositioned { onPairPositioned(i, it) } else Modifier),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pair.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * 日付セルを縦に並べたカード。半月の表示では15日分前後、週の表示では7日分、重要イベントの表示ではその月の予定のある日を入れる。
 * 重要イベントの表示では、カードの上に年月（title）を出す
 */
@Composable
private fun DaysCard(
    dates: List<LocalDate>,
    vm: CalendarViewModel,
    modifier: Modifier,
    onTodayPositioned: (LayoutCoordinates) -> Unit,
    title: String? = null,
    data: Map<LocalDate, DayData> = vm.days,
    otherMonth: (LocalDate) -> Boolean = { YearMonth.from(it) != vm.month },
) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.eink) 6.dp else 12.dp)
    Column(
        modifier
            .clip(shape)
            .background(p.card)
            .border(p.cardLine, p.border, shape),
    ) {
        if (title != null) {
            Text(title, color = p.text, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp))
        }
        dates.forEachIndexed { i, date ->
            if (i > 0 || title != null) Box(Modifier.fillMaxWidth().height(p.cardLine).background(p.rule))
            val isToday = date == vm.today
            DayCell(
                date = date,
                data = data[date],
                isToday = isToday,
                otherMonth = otherMonth(date),
                modifier = if (isToday) Modifier.onGloballyPositioned(onTodayPositioned) else Modifier,
                onClick = { vm.onDayClick(date) },
            )
        }
    }
}

/** 日付セル：左に日付と曜日を縦に、右に予定を1行ずつ */
@Composable
fun DayCell(
    date: LocalDate,
    data: DayData?,
    isToday: Boolean,
    otherMonth: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val holiday = data?.holiday
    val red = date.dayOfWeek == DayOfWeek.SUNDAY || data?.dayOff == true
    val blue = date.dayOfWeek == DayOfWeek.SATURDAY
    val todayModifier = when {
        !isToday -> Modifier
        p.eink -> Modifier
        else -> Modifier.background(p.todayBg)
    }
    Row(
        modifier
            .fillMaxWidth()
            // 週の表示で入れる前月・次月の日付は薄くする
            .alpha(if (otherMonth) 0.45f else 1f)
            .then(todayModifier)
            .clickable(onClick = onClick)
            .heightIn(min = 36.dp)
            .height(IntrinsicSize.Min)
            .then(
                when {
                    !isToday -> Modifier
                    p.eink -> Modifier.border(2.dp, p.text)
                    else -> Modifier.border(2.dp, p.accent)
                },
            ),
    ) {
        Column(
            Modifier
                .width(26.dp)
                .fillMaxHeight()
                .then(if (isToday && p.eink) Modifier.background(p.text) else Modifier)
                .padding(top = 4.dp, bottom = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DateNumber(date, isToday, red, blue)
            Weekday(date, isToday, red, blue)
        }
        Column(Modifier.weight(1f).padding(start = 1.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)) {
            if (holiday != null) {
                Text(
                    holiday,
                    // 休みでない記念日（クリスマスなど）は赤字にしない
                    color = if (p.eink || data?.dayOff != true) p.text else p.sun,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
            data?.events?.forEach { EventLine(it) }
        }
    }
}

@Composable
private fun DateNumber(date: LocalDate, isToday: Boolean, red: Boolean, blue: Boolean) {
    val p = LocalPalette.current
    if (isToday && !p.eink) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
            Text("${date.dayOfMonth}", color = p.onAccent, fontSize = 11.sp)
        }
    } else {
        val color = when {
            isToday -> p.card
            red -> p.sun
            blue -> p.sat
            else -> p.text
        }
        Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            Text("${date.dayOfMonth}", color = color, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Weekday(date: LocalDate, isToday: Boolean, red: Boolean, blue: Boolean) {
    val p = LocalPalette.current
    val label = date.weekdayLabel()
    if (!p.eink) {
        val color = when {
            isToday -> p.accent
            red -> p.sun
            blue -> p.sat
            else -> p.sub
        }
        Text(label, color = color, fontSize = 9.sp)
        return
    }
    // E-ink 版：日曜・祝日は黒地に白抜き、土曜は枠で囲む。今日のセルは白黒を反転する
    val fg = if (isToday) Color.White else Color.Black
    val bg = if (isToday) Color.Black else Color.White
    val box = RoundedCornerShape(3.dp)
    when {
        red -> Box(Modifier.size(15.dp).clip(box).background(fg), contentAlignment = Alignment.Center) {
            Text(label, color = bg, style = BoxedLabel)
        }
        blue -> Box(Modifier.size(15.dp).border(1.dp, fg, box), contentAlignment = Alignment.Center) {
            Text(label, color = fg, style = BoxedLabel)
        }
        else -> Box(Modifier.size(15.dp), contentAlignment = Alignment.Center) {
            Text(label, color = fg, style = BoxedLabel)
        }
    }
}

/** 小さな四角の中に1文字を収めるため、文字の上下の余白をなくして中央に置く */
internal val BoxedLabel = TextStyle(
    fontSize = 9.sp,
    lineHeight = 9.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** 予定1行。折り返さず、入りきらない分は切る */
@Composable
fun EventLine(e: DayEvent, fontSize: TextUnit = 11.sp) {
    val p = LocalPalette.current
    val color = if (p.eink) p.text else Color(e.event.color)
    if (e.event.allDay && p.eink) {
        // E-ink 版は「終日」の文字だけを黒地に白で出し、予定名は普通の黒い文字にする
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "終日",
                color = p.card,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clip(RoundedCornerShape(2.dp)).background(p.text).padding(horizontal = 3.dp),
            )
            Text(
                e.event.title,
                color = p.text,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(start = 3.dp),
            )
        }
    } else if (e.event.allDay) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 1.dp)
                .background(color.copy(alpha = 0.18f))
                .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
                .padding(start = 5.dp),
        ) {
            Text(
                "終日 ${e.event.title}",
                color = p.text,
                fontSize = fontSize,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(start = 1.dp, end = 3.dp)) { Dot(color, if (p.eink) 4.dp else 5.dp) }
            Text(
                buildAnnotatedString {
                    if (e.startMinute != null) {
                        // 数字の幅をそろえて、予定名の開始位置を合わせる
                        withStyle(SpanStyle(color = if (p.eink) p.text else p.sub, fontFeatureSettings = "tnum")) { append(formatMinute(e.startMinute)) }
                        append(" ")
                    }
                    append(e.event.title)
                },
                color = p.text,
                fontSize = fontSize,
                lineHeight = fontSize * 1.5f,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
