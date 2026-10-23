package com.pulseport.app.health

import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.pulseport.app.R

/**
 * Why PulsePort reads health data (M7.12): Health Connect opens this from its permission screen and
 * settings. Plain text with a close button; no network, no data.
 */
class PermissionsRationaleActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16f, resources.displayMetrics).toInt()
        val body = TextView(this).apply {
            setText(R.string.health_rationale_body)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }
        val close = Button(this).apply {
            setText(R.string.health_rationale_close)
            setOnClickListener { finish() }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(body)
            addView(close)
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
