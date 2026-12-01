package app.halfmonth.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 丸いアイコンだけのボタン（‹ › 更新 など）。
 * primary は「追加」「保存」で、カラー版は青地に白、E-ink 版は黒地に白にする
 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    size: Dp = 44.dp,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val bg = if (primary) p.accent else p.tonal
    val fg = if (primary) p.onAccent else p.onTonal
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(bg)
            .then(if (p.buttonLine > 0.dp) Modifier.border(p.buttonLine, p.text, CircleShape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(size * 0.52f))
    }
}

/** 横長の文字のボタン（設定の「閉じる」、許可の画面など） */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (primary) p.accent else p.tonal)
            .then(if (p.buttonLine > 0.dp) Modifier.border(p.buttonLine, p.text, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (primary) p.onAccent else p.onTonal,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

/** 画面の下に固定するボタンの帯 */
@Composable
fun BottomBar(content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    // 線とボタンの列を1つにまとめる（シートの中で間を空けられないように）
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
        Row(
            Modifier.fillMaxWidth().background(p.card).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun RowScope.Gap(width: Dp = 8.dp) = Spacer(Modifier.size(width))

/** ‹ › と、更新・追加のボタンの間に入れる間隔 */
val GroupGap = 24.dp

@Composable
fun ColumnScope.VGap(height: Dp = 8.dp) = Spacer(Modifier.height(height))

/** 予定のカレンダーの色を表す点 */
@Composable
fun Dot(color: Color, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}
