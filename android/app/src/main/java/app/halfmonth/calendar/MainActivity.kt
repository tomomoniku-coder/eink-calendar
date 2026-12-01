package app.halfmonth.calendar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import app.halfmonth.calendar.ui.App
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val vm: CalendarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent { App(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    /**
     * ウィジェットから開いたとき。日付を押したときはその日の一覧（予定がなければ登録）、
     * 1ヶ月表示の下の一覧の予定を押したときはその予定の編集、＋ を押したときは登録を開く
     */
    private fun handleIntent(intent: Intent?) {
        val day = intent?.getLongExtra(EXTRA_EPOCH_DAY, Long.MIN_VALUE) ?: return
        if (day == Long.MIN_VALUE) return
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
        val add = intent.getBooleanExtra(EXTRA_ADD, false)
        intent.removeExtra(EXTRA_EPOCH_DAY)
        intent.removeExtra(EXTRA_EVENT_ID)
        intent.removeExtra(EXTRA_ADD)
        vm.openFromWidget(LocalDate.ofEpochDay(day), eventId, add)
    }

    companion object {
        const val EXTRA_EPOCH_DAY = "epoch_day"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_ADD = "add"
    }
}
