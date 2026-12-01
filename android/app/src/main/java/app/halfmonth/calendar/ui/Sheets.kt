package app.halfmonth.calendar.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.halfmonth.calendar.CalendarViewModel
import app.halfmonth.calendar.Sheet
import app.halfmonth.calendar.model.AppTheme
import app.halfmonth.calendar.model.CalEvent
import app.halfmonth.calendar.model.DayEvent
import app.halfmonth.calendar.model.ViewMode
import app.halfmonth.calendar.model.dateLabel
import app.halfmonth.calendar.model.formatMinute
import app.halfmonth.calendar.model.weekdayLabel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZoneId

/** 日付を押したときに下から出るシート。ボタンは指の届く下側に固定する */
@Composable
fun SheetHost(vm: CalendarViewModel) {
    val sheet = vm.sheet ?: return
    val p = LocalPalette.current
    BackHandler { if (sheet is Sheet.Form) vm.backFromForm() else vm.closeSheet() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxH = maxHeight
        // シートの外側：カラー版は暗くする。E-ink 版は半透明が見えにくいので暗くしない。押すとシートを閉じる
        Box(
            Modifier
                .fillMaxSize()
                .background(if (p.eink) Color.Transparent else Color.Black.copy(alpha = 0.3f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.closeSheet() },
        )
        val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(min = maxH * 0.45f, max = maxH * 0.8f)
                .clip(shape)
                .background(p.bg)
                .then(if (p.sheetLine > 0.dp) Modifier.border(p.sheetLine, p.text, shape) else Modifier)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            when (sheet) {
                is Sheet.DayList -> DayListSheet(vm, sheet.date)
                is Sheet.Form -> key(sheet) { FormSheet(vm, sheet) }
                Sheet.Settings -> SettingsSheet(vm)
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String) {
    val p = LocalPalette.current
    Text(title, color = p.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp))
}

/** 角の丸い入れ物（予定の一覧、入力欄、設定の選択肢） */
@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(if (p.eink) 8.dp else 12.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.card)
            .border(p.panelLine, p.border, shape),
        content = content,
    )
}

@Composable
internal fun Divider() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(p.panelLine).background(p.rule))
}

// ---------- 予定の一覧 ----------

@Composable
private fun ColumnScope.DayListSheet(vm: CalendarViewModel, date: LocalDate) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val data = vm.days[date]
    Column(Modifier.weight(1f, fill = false)) {
        SheetHeader(date.dateLabel())
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        ) {
            data?.holiday?.let {
                Text(it, color = if (p.eink || data?.dayOff != true) p.text else p.sun, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
            }
            val events = data?.events.orEmpty()
            if (events.isEmpty()) {
                Text(
                    "予定はありません",
                    color = p.sub,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            } else {
                Panel {
                    events.forEachIndexed { i, e ->
                        if (i > 0) Divider()
                        EventRow(e) {
                            // 繰り返しの予定は、このアプリでは変更せず、端末のカレンダーアプリで開く
                            if (e.event.recurring) openInCalendarApp(ctx, e.event) else vm.openForm(date, e.event, fromList = true)
                        }
                    }
                }
            }
        }
    }
    // 右手の親指で押しやすいように右に寄せる。× と ‹ ›、‹ › と＋の間は押し間違えないように空ける
    BottomBar {
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Filled.Close, "閉じる") { vm.closeSheet() }
        Gap(GroupGap)
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前の日") { vm.shiftDay(-1) }
        Gap()
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "次の日") { vm.shiftDay(1) }
        Gap(GroupGap)
        RoundIconButton(Icons.Filled.Add, "予定を追加", primary = true) { vm.openForm(date, null, fromList = true) }
    }
}

/** 予定の一覧の1行：点、時刻（終日・時刻なし）、予定名 */
@Composable
internal fun EventRow(e: DayEvent, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (p.eink) p.text else Color(e.event.color), 8.dp)
        Gap(10.dp)
        Text(
            when {
                e.event.allDay -> "終日"
                e.startMinute != null -> formatMinute(e.startMinute)
                else -> ""
            },
            color = p.sub,
            fontSize = 12.sp,
            modifier = Modifier.width(40.dp),
        )
        Gap(10.dp)
        Text(e.event.title, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Gap(10.dp)
        Text(if (e.event.recurring) "↗" else "›", color = p.sub, fontSize = 14.sp)
    }
}

internal fun openInCalendarApp(ctx: Context, ev: CalEvent) {
    val intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, ev.eventId))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ev.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ev.end)
    try {
        ctx.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "繰り返しの予定を開けるカレンダーアプリがありません", Toast.LENGTH_SHORT).show()
    }
}

// ---------- 予定の登録・編集 ----------

@Composable
private fun ColumnScope.FormSheet(vm: CalendarViewModel, s: Sheet.Form) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val ev = s.editing
    val zone = ZoneId.systemDefault()
    var title by remember { mutableStateOf(ev?.title ?: "") }
    var allDay by remember { mutableStateOf(ev?.allDay ?: false) }
    // 開始と終了。終日の予定では日付だけを使う
    var start by remember {
        mutableStateOf(
            when {
                ev == null -> s.date.atTime(defaultStartHour(s.date), 0)
                ev.allDay -> Instant.ofEpochMilli(ev.begin).atZone(ZoneOffset.UTC).toLocalDate().atTime(defaultStartHour(s.date), 0)
                else -> Instant.ofEpochMilli(ev.begin).atZone(zone).toLocalDateTime()
            },
        )
    }
    var end by remember {
        mutableStateOf(
            when {
                ev == null -> start.plusHours(1)
                // 終日の予定の終了は「最後の日の翌日の0時」で保存されているので、最後の日に戻す
                ev.allDay -> Instant.ofEpochMilli(ev.end).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1)
                    .coerceAtLeast(start.toLocalDate()).atTime(start.toLocalTime()).plusHours(1)
                else -> Instant.ofEpochMilli(ev.end).atZone(zone).toLocalDateTime()
            },
        )
    }
    var titleError by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val endError = if (allDay) end.toLocalDate() < start.toLocalDate() else end < start
    // 新しい予定は設定で選んだカレンダーに入れる。登録済みの予定は今のカレンダーのまま
    val canSave = ev != null || vm.addCalendar != null
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (ev == null && canSave) focus.requestFocus() }

    Column(Modifier.weight(1f, fill = false)) {
        SheetHeader(if (ev == null) "新しい予定" else "予定の編集")
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!canSave) {
                Panel {
                    Column(Modifier.padding(12.dp)) {
                        Text("予定を追加するカレンダーがありません。設定でカレンダーを選ぶか、この端末にカレンダーを作ってください。", color = p.text, fontSize = 13.sp, lineHeight = 20.sp)
                        VGap(10.dp)
                        PillButton("設定を開く", Modifier.fillMaxWidth()) { vm.openSettings() }
                    }
                }
            }
            Field("タイトル") {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it; titleError = false },
                    singleLine = true,
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(p.text),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (title.isEmpty()) Text("予定の内容を入力", color = p.sub, fontSize = 15.sp)
                            inner()
                        }
                    },
                )
                if (titleError) Text("タイトルを入力してください", color = if (p.eink) p.text else p.sun, fontSize = 11.sp)
            }
            Panel(Modifier.clickable { allDay = !allDay }) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("終日", color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Checkbox(
                        checked = allDay,
                        onCheckedChange = { allDay = it },
                        colors = CheckboxDefaults.colors(checkedColor = p.accent, uncheckedColor = p.sub, checkmarkColor = p.onAccent),
                    )
                }
            }
            // 開始と終了を縦に並べる。右のボタンで日付（終日でなければ続けて時刻）を選ぶ
            Panel {
                Column(Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    DateTimeRow("開始", start, allDay) {
                        pickDateTime(ctx, start, allDay) { v ->
                            // 終了は、開始と同じだけずらして長さを保つ
                            end = end.plusSeconds(java.time.Duration.between(start, v).seconds)
                            start = v
                        }
                    }
                    DateTimeRow("終了", end, allDay) {
                        pickDateTime(ctx, end, allDay) { v -> end = v }
                    }
                    if (endError) {
                        Text("終了を開始より後にしてください", color = if (p.eink) p.text else p.sun, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
                    }
                }
            }
        }
    }
    // 削除は取り消せないので、押したら確かめてから削除する
    if (confirmDelete && ev != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = p.card,
            shape = RoundedCornerShape(if (p.eink) 8.dp else 16.dp),
            modifier = if (p.eink) Modifier.border(p.cardLine, p.border, RoundedCornerShape(8.dp)) else Modifier,
            title = { Text("予定を削除しますか？", color = p.text, fontSize = 16.sp) },
            text = { Text("「${ev.title}」を削除します。\n削除した予定は元に戻せません。", color = p.text, fontSize = 13.sp, lineHeight = 20.sp) },
            dismissButton = { PillButton("やめる", Modifier.width(96.dp)) { confirmDelete = false } },
            confirmButton = {
                PillButton("削除する", Modifier.width(96.dp), primary = true, enabled = !vm.saving) {
                    confirmDelete = false
                    vm.delete(s)
                }
            },
        )
    }
    // 左のゴミ箱で予定を削除する（編集のときだけ）。× で登録画面を閉じる（一覧から開いたときは一覧に戻る）。
    // 保存との間は押し間違えないように空ける
    BottomBar {
        if (ev != null) RoundIconButton(Icons.Outlined.Delete, "予定を削除", enabled = !vm.saving) { confirmDelete = true }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Filled.Close, "閉じる") { vm.backFromForm() }
        Gap(GroupGap)
        RoundIconButton(Icons.Outlined.Save, "保存", primary = true, enabled = canSave && !vm.saving) {
            when {
                title.isBlank() -> {
                    titleError = true
                    focus.requestFocus()
                }
                endError -> Unit
                else -> vm.save(s, title.trim(), allDay, start, end)
            }
        }
    }
}

/** 今日なら次の正時、それ以外の日は9時 */
private fun defaultStartHour(date: LocalDate): Int =
    if (date == LocalDate.now()) (LocalDateTime.now().hour + 1).coerceAtMost(23) else 9

/** 日付を選び、終日でなければ続けて時刻を選ぶ */
private fun pickDateTime(ctx: Context, initial: LocalDateTime, dateOnly: Boolean, onPicked: (LocalDateTime) -> Unit) {
    DatePickerDialog(ctx, { _, y, m, d ->
        val date = LocalDate.of(y, m + 1, d)
        if (dateOnly) {
            onPicked(date.atTime(initial.toLocalTime()))
        } else {
            TimePickerDialog(ctx, { _, h, min -> onPicked(date.atTime(h, min)) }, initial.hour, initial.minute, true).show()
        }
    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
}

/** 「開始 11/20（金） 10:00 [日時を変えるボタン]」の1行 */
@Composable
private fun DateTimeRow(label: String, t: LocalDateTime, dateOnly: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val date = t.toLocalDate()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = p.sub, fontSize = 13.sp, modifier = Modifier.width(40.dp))
        Text("${date.monthValue}/${date.dayOfMonth}（${date.weekdayLabel()}）", color = p.text, fontSize = 18.sp)
        if (!dateOnly) {
            Gap(10.dp)
            Text(formatMinute(t.hour * 60 + t.minute), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Normal)
        }
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Outlined.EditCalendar, "${label}の日時を変更", size = 40.dp, onClick = onClick)
    }
}

@Composable
private fun Field(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Panel(modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, color = p.sub, fontSize = 11.sp)
            VGap(4.dp)
            content()
        }
    }
}

// ---------- 設定 ----------

@Composable
private fun ColumnScope.SettingsSheet(vm: CalendarViewModel) {
    val p = LocalPalette.current
    Column(Modifier.weight(1f, fill = false)) {
        SheetHeader("設定")
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        ) {
            SectionLabel("カレンダーの並べ方")
            Panel {
                Choice("半月（左に1〜15日、右に16日〜月末）", vm.viewMode == ViewMode.HALF) { vm.changeViewMode(ViewMode.HALF) }
                Divider()
                Choice("1週間ごとのカード", vm.viewMode == ViewMode.WEEK) { vm.changeViewMode(ViewMode.WEEK) }
            }
            SectionLabel("配色")
            Panel {
                Choice("カラー（普通のスマホ向け）", vm.theme == AppTheme.COLOR) { vm.changeTheme(AppTheme.COLOR) }
                Divider()
                Choice("E-ink（白黒）", vm.theme == AppTheme.EINK) { vm.changeTheme(AppTheme.EINK) }
            }
            SectionLabel("予定を追加するカレンダー")
            val writable = vm.writableCalendars
            if (writable.isEmpty()) {
                Panel {
                    Column(Modifier.padding(12.dp)) {
                        Text("予定を書き込めるカレンダーがありません。", color = p.text, fontSize = 13.sp)
                        VGap(10.dp)
                        PillButton("この端末にカレンダーを作る", Modifier.fillMaxWidth()) { vm.createLocalCalendar() }
                    }
                }
            } else {
                val selected = vm.addCalendar?.id
                Panel {
                    writable.forEachIndexed { i, cal ->
                        if (i > 0) Divider()
                        Choice(cal.name, cal.id == selected, sub = cal.account, color = Color(cal.color)) { vm.changeAddCalendar(cal.id) }
                    }
                }
            }
        }
    }
    BottomBar {
        Spacer(Modifier.weight(1f))
        RoundIconButton(Icons.Filled.Close, "閉じる") { vm.closeSheet() }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = LocalPalette.current
    Text(text, color = p.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp))
}

/** 設定の選択肢1行。選んでいるものに ● を付ける */
@Composable
private fun Choice(label: String, selected: Boolean, sub: String? = null, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null && !p.eink) {
            Dot(color, 10.dp)
            Gap(10.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank() && sub != label) Text(sub, color = p.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Gap(10.dp)
        // 選んでいるものは輪の中に点を入れる
        Box(
            Modifier.size(18.dp).border(1.5.dp, if (selected) p.accent else p.sub, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Dot(p.accent, 9.dp)
        }
    }
}
