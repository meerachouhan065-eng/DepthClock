package com.example.depthclock

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.depthclock.data.Store
import com.example.depthclock.fonts.FontCatalog

/** Saare fonts ek saath compare karo. Row par tap = font select. Weight/width main screen ke sliders se. */
class FontPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = Store.load(this)
        val fonts = FontCatalog.get(this)
        val dp = resources.displayMetrics.density

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(20, 22, 30))
            setPadding((16 * dp).toInt(), (24 * dp).toInt(), (16 * dp).toInt(), (24 * dp).toInt())
        }
        root.addView(TextView(this).apply {
            text = "Font par tap karke chuno.\nVariable fonts par weight ${cfg.weight}, width ${cfg.width} lagta hai."
            setTextColor(Color.LTGRAY)
        })

        fonts.forEachIndexed { i, e ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, (14 * dp).toInt(), 0, (6 * dp).toInt())
                setOnClickListener {
                    setResult(RESULT_OK, Intent().putExtra("font", i))
                    finish()
                }
            }
            row.addView(TextView(this).apply {
                text = if (e.variable) "${e.name}  (variable)" else e.name
                setTextColor(Color.GRAY)
            })
            row.addView(TextView(this).apply {
                text = "10 45"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 64f)
                typeface = e.typeface
                if (e.variable) setFontVariationSettings(FontCatalog.variationSettings(cfg))
            })
            root.addView(row)
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
