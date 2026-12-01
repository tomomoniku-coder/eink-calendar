package app.halfmonth.calendar.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.halfmonth.calendar.CalendarViewModel
import app.halfmonth.calendar.model.AppTheme

private val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

@Composable
fun App(vm: CalendarViewModel) {
    // 端末のダークモードに関係なく、いつも明るい表示にする
    val palette = if (vm.theme == AppTheme.EINK) EinkPalette else ColorPalette
    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        window.statusBarColor = palette.card.toArgb()
        window.navigationBarColor = palette.card.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }
    val ctx = LocalContext.current
    LaunchedEffect(vm.errorMessage) {
        vm.errorMessage?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show()
            vm.errorMessage = null
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.onPermissionResult() }
    LaunchedEffect(Unit) { if (!vm.hasPermission) launcher.launch(CALENDAR_PERMISSIONS) }

    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = lightColorScheme(primary = palette.accent)) {
            if (vm.hasPermission) {
                CalendarScreen(vm)
            } else {
                PermissionScreen(
                    onRequest = { launcher.launch(CALENDAR_PERMISSIONS) },
                    onOpenSettings = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().background(p.bg).padding(24.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "この端末のカレンダー（Google カレンダーなど）の予定を表示・登録するために、カレンダーへのアクセスを許可してください。",
            color = p.text,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.padding(bottom = 24.dp),
        )
        PillButton("許可する", Modifier.fillMaxWidth(), primary = true, onClick = onRequest)
        Text(
            "許可の画面が出ないときは、端末の設定で「カレンダー」を許可してください。",
            color = p.sub,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        PillButton("端末の設定を開く", Modifier.fillMaxWidth(), onClick = onOpenSettings)
    }
}
