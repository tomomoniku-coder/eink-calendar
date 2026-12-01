package app.halfmonth.calendar

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import app.halfmonth.calendar.widget.CalendarWidgetProvider

/**
 * 動作確認用：ホーム画面にウィジェットを置く確認の画面を出す。
 * adb shell am start -n app.halfmonth.calendar/.DebugPinWidgetActivity
 */
class DebugPinWidgetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(AppWidgetManager::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(this, CalendarWidgetProvider::class.java), null, null)
        }
        finish()
    }
}
