package ru.pairy.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this)
        tv.text = "Виджет расписания $GROUP.\n\nУдерживайте палец на главном экране → Виджеты → «Расписание» и добавьте виджет."
        tv.textSize = 18f
        tv.setPadding(48, 96, 48, 48)
        setContentView(tv)
        sendBroadcast(
            Intent(this, ScheduleWidget::class.java)
                .setAction(ScheduleWidget.ACTION_REFRESH)
                .putExtra("force", true)
        )
    }
}
