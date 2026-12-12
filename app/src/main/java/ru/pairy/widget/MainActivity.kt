package ru.pairy.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(48, 96, 48, 48)

        val tv = TextView(this)
        tv.text = "Виджет расписания $GROUP"
        tv.textSize = 18f
        tv.setPadding(0, 0, 0, 48)
        root.addView(tv)

        val btn = Button(this)
        btn.text = "Добавить виджет на экран"
        btn.setOnClickListener { addWidget() }
        root.addView(btn)

        setContentView(root)

        sendBroadcast(
            Intent(this, ScheduleWidget::class.java)
                .setAction(ScheduleWidget.ACTION_REFRESH)
                .putExtra("force", true)
        )
    }

    private fun addWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, ScheduleWidget::class.java), null, null)
        } else {
            Toast.makeText(
                this,
                "Лаунчер не поддерживает добавление отсюда. Добавьте через список виджетов.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
