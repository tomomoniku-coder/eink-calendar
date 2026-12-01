package app.halfmonth.calendar.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 画面の色と線の太さ。カラー版（EventBag と同じ明るい配色。端末のダークモードに関係なく明るく表示する）と
 * E-ink 版（白黒）の2種類
 */
@Immutable
data class Palette(
    val eink: Boolean,
    val bg: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    /** 日付セルの間の線。太さは cardLine と同じ */
    val rule: Color,
    /** カード・一覧・入力欄の外枠 */
    val border: Color,
    val sun: Color,
    val sat: Color,
    val accent: Color,
    val todayBg: Color,
    val onAccent: Color,
    /** アイコンボタンの地の色と、アイコンの色 */
    val tonal: Color,
    val onTonal: Color,
    /** カードの外枠、一覧・入力欄の外枠、シートの外枠、ボタンの外枠の太さ */
    val cardLine: Dp,
    val panelLine: Dp,
    val sheetLine: Dp,
    val buttonLine: Dp,
)

val ColorPalette = Palette(
    eink = false,
    bg = Color(0xFFF4F5F7), card = Color.White, text = Color(0xFF1C1F24), sub = Color(0xFF5F6670),
    rule = Color(0xFFE6E9ED), border = Color(0xFFCDD3DB), sun = Color(0xFFD64545), sat = Color(0xFF1F6FEB),
    accent = Color(0xFF1F6FEB), todayBg = Color(0xFFE3EDFF), onAccent = Color.White,
    tonal = Color(0xFFE8DEF8), onTonal = Color(0xFF1D192B),
    cardLine = 1.dp, panelLine = 1.dp, sheetLine = 0.dp, buttonLine = 0.dp,
)

val EinkPalette = Palette(
    eink = true,
    bg = Color.White, card = Color.White, text = Color.Black, sub = Color(0xFF555555),
    rule = Color.Black, border = Color.Black, sun = Color.Black, sat = Color.Black,
    accent = Color.Black, todayBg = Color.White, onAccent = Color.White,
    tonal = Color.White, onTonal = Color.Black,
    cardLine = 1.dp, panelLine = 1.dp, sheetLine = 1.5.dp, buttonLine = 1.dp,
)

val LocalPalette = staticCompositionLocalOf { ColorPalette }
