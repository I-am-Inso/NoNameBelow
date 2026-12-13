package com.nonamebelow.bot

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Minimal supervised shell. Platform capabilities are added in later spike tasks. */
class MainActivity : Activity() {
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 32, 24, 24)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        content.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
        })

        statusText = TextView(this).apply {
            text = "Проверочный прототип\nЗахват экрана: не запущен\nУправление: отключено"
            textSize = 16f
            setPadding(0, 24, 0, 24)
        }
        content.addView(statusText)

        content.addView(Button(this).apply {
            text = "Аварийная остановка"
            isEnabled = false
            setOnClickListener { statusText.text = "Остановлено" }
        })

        content.addView(TextView(this).apply {
            text = "Автоматические игровые действия на этом этапе отсутствуют."
            textSize = 14f
            setPadding(0, 24, 0, 0)
        })

        setContentView(content)
    }
}
