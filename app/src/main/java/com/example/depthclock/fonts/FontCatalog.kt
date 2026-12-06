package com.example.depthclock.fonts

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import com.example.depthclock.data.ClockCfg

object FontCatalog {
    class Entry(val name: String, val typeface: Typeface, val variable: Boolean)

    private var cached: List<Entry>? = null

    /** Pehle 7 entries purane app jaise (index compatible), uske baad assets/fonts ke TTF/OTF. */
    fun get(ctx: Context): List<Entry> {
        cached?.let { return it }
        val l = ArrayList<Entry>()
        l.add(Entry("Thin", Typeface.create("sans-serif-thin", Typeface.NORMAL), false))
        l.add(Entry("Light", Typeface.create("sans-serif-light", Typeface.NORMAL), false))
        l.add(Entry("Regular", Typeface.create("sans-serif", Typeface.NORMAL), false))
        l.add(Entry("Bold", Typeface.create("sans-serif", Typeface.BOLD), false))
        l.add(Entry("Condensed", Typeface.create("sans-serif-condensed", Typeface.BOLD), false))
        l.add(Entry("Serif", Typeface.SERIF, false))
        l.add(Entry("Mono", Typeface.MONOSPACE, false))
        try {
            val files = ctx.assets.list("fonts") ?: emptyArray()
            for (f in files.sorted()) {
                if (!(f.endsWith(".ttf", true) || f.endsWith(".otf", true))) continue
                try {
                    val tf = Typeface.createFromAsset(ctx.assets, "fonts/$f")
                    val variable = !f.equals("DepthClock-SlimSpire-1.000.ttf", ignoreCase = true)
                    l.add(Entry(prettyName(f), tf, variable))
                } catch (e: Exception) { /* bad font file: skip */ }
            }
        } catch (e: Exception) { /* no fonts folder */ }
        cached = l
        return l
    }

    private fun prettyName(f: String): String {
        if (f.equals("DepthClock-SlimSpire-1.000.ttf", ignoreCase = true)) {
            return "Slim Spire · DepthClock"
        }
        var n = f.substringBeforeLast('.')
        n = n.substringBefore("-VariableFont").substringBefore("[")
        return n.replace('_', ' ').replace('-', ' ')
    }

    fun variationSettings(cfg: ClockCfg) = "'wght' ${cfg.weight}, 'wdth' ${cfg.width}"

    fun apply(ctx: Context, p: Paint, cfg: ClockCfg) {
        val all = get(ctx)
        val e = all.getOrNull(cfg.font) ?: all[2]
        p.typeface = e.typeface
        if (e.variable) p.setFontVariationSettings(variationSettings(cfg))
    }
}
