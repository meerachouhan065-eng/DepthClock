package com.example.depthclock

import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.Choreographer
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.GlassPresets
import com.example.depthclock.data.Store
import com.example.depthclock.fonts.FontCatalog
import com.example.depthclock.motion.TiltController
import com.example.depthclock.render.Scene
import com.example.depthclock.render.SubjectCutout
import com.example.depthclock.render.MaskRefiner
import com.example.depthclock.render.ClockPositionSolver
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.util.Date
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var cfg: ClockCfg
    private var bg: Bitmap? = null
    private var fg: Bitmap? = null
    private var leftImages: List<Bitmap> = emptyList()
    private var rightImages: List<Bitmap> = emptyList()
    private var activeSide = "left"
    private lateinit var preview: PreviewView
    private lateinit var scene: Scene
    private lateinit var fontSpinner: Spinner
    private lateinit var tilt: TiltController
    private lateinit var tiltStatus: TextView
    private lateinit var scroll: ScrollView
    private lateinit var controls: LinearLayout
    private var tiltX = 0f
    private var tiltY = 0f
    private var previewWake = 1f
    private var previewWakeStartNs = 0L
    private val choreographer by lazy(LazyThreadSafetyMode.NONE) { Choreographer.getInstance() }
    private val previewWakeFrame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            previewWake = ((frameTimeNanos - previewWakeStartNs) / 650_000_000f).coerceIn(0f, 1f)
            if (::preview.isInitialized) preview.invalidate()
            if (previewWake < 1f) choreographer.postFrameCallback(this)
        }
    }
    private val reqPick = 1
    private val reqFont = 2
    private val reqSideImage = 3

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = Store.load(this)
        scene = Scene(applicationContext)
        scene.onReady = { if (::preview.isInitialized) preview.invalidate() }
        tilt = TiltController(this) { x, y ->
            tiltX = x
            tiltY = y
            if (::tiltStatus.isInitialized) {
                val side = when {
                    x < -0.01f -> "LEFT"
                    x > 0.01f -> "RIGHT"
                    else -> "CENTER"
                }
                tiltStatus.text = "Tilt input: ${(kotlin.math.abs(x) * 100f).toInt()}% · $side"
            }
            preview.invalidate()
        }
        Store.loadImages(this)?.let { bg = it.first; fg = it.second }
        leftImages = Store.loadSideImages(this, "left")
        rightImages = Store.loadSideImages(this, "right")
        buildUi()
        syncTilt()
    }

    override fun onResume() {
        super.onResume()
        syncTilt()
    }

    override fun onPause() {
        choreographer.removeFrameCallback(previewWakeFrame)
        previewWake = 1f
        tilt.stop()
        super.onPause()
    }

    override fun onDestroy() {
        choreographer.removeFrameCallback(previewWakeFrame)
        tilt.stop()
        scene.releaseAll()
        bg?.let { if (!it.isRecycled) it.recycle() }
        fg?.let { if (!it.isRecycled) it.recycle() }
        leftImages.forEach { if (!it.isRecycled) it.recycle() }
        rightImages.forEach { if (!it.isRecycled) it.recycle() }
        bg = null
        fg = null
        leftImages = emptyList()
        rightImages = emptyList()
        super.onDestroy()
    }

    private fun syncTilt() {
        tilt.smooth = cfg.tiltSmooth
        tilt.invert = cfg.tiltInvert
        tilt.rangeDegrees = cfg.tiltRangeDegrees
        val powerSaveMode = (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode
        if (::tiltStatus.isInitialized) {
            tiltStatus.text = when {
                cfg.tilt && powerSaveMode -> "Tilt paused · Battery Saver ON"
                cfg.tilt -> "Tilt input: ${(kotlin.math.abs(tiltX) * 100f).toInt()}% · ${if (tiltX < -0.01f) "LEFT" else if (tiltX > 0.01f) "RIGHT" else "CENTER"}"
                else -> "Tilt disabled"
            }
        }
        if (cfg.tilt) {
            tilt.start()
        } else {
            tilt.stop()
            tiltX = 0f
            tiltY = 0f
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun update(n: ClockCfg) {
        cfg = n
        Store.save(this, cfg)
        syncTilt()
        preview.invalidate()
    }

    // ---------- UI helpers ----------
    private fun section(t: String) = TextView(this).apply {
        text = t
        textSize = 16f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(4))
    }

    private fun button(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        setOnClickListener { onClick() }
    }

    private fun seek(
        name: String, v: Float, lo: Float, hi: Float, showValue: Boolean = false,
        valueSuffix: String = "×",
        wholeValue: Boolean = false,
        cb: (Float) -> Unit
    ): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, 0) }
        fun labelFor(value: Float): String {
            val percent = (((value - lo) / (hi - lo)) * 100f).toInt().coerceIn(0, 100)
            val numberFormat = if (wholeValue) "%.0f" else "%.2f"
            val extra = if (showValue) " · ${String.format(java.util.Locale.US, numberFormat, value)}$valueSuffix" else ""
            return "$name · $percent%$extra"
        }
        val label = TextView(this).apply {
            text = labelFor(v)
        }
        box.addView(label)
        box.addView(SeekBar(this).apply {
            max = 1000
            progress = ((v - lo) / (hi - lo) * 1000).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val value = lo + (hi - lo) * p / 1000f
                        label.text = labelFor(value)
                        cb(value)
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        return box
    }

    private fun toggle(t: String, v: Boolean, cb: (Boolean) -> Unit) =
        Switch(this).apply { text = t; isChecked = v; setOnCheckedChangeListener { _, c -> cb(c) } }

    private fun colorRow(colors: IntArray, cb: (Int) -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (col in colors) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(col); setStroke(dp(2), Color.GRAY)
                }
                setOnClickListener { cb(col) }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(8) })
        }
        return row
    }

    private fun presetRows(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (rowStart in intArrayOf(0, 2, 4, 6, 8, 10)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in rowStart until rowStart + 2) {
                row.addView(button(GlassPresets.names[i]) {
                    update(GlassPresets.apply(cfg, i))
                    rebuildControls()
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            box.addView(row)
        }
        return box
    }

    // ---------- UI ----------
    // Preview card upar fixed rehta hai, sirf neeche ke controls scroll hote hain.
    private fun buildUi() {
        val dm = resources.displayMetrics
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFFAFAFA.toInt())
        }
        val holder = FrameLayout(this).apply { setPadding(0, dp(28), 0, dp(10)) }
        val pw = (dm.widthPixels * 0.36f).toInt()
        val ph = pw * dm.heightPixels / dm.widthPixels
        preview = PreviewView(this).apply {
            elevation = dp(4).toFloat()
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
                }
            }
            clipToOutline = true
            setOnClickListener {
                choreographer.removeFrameCallback(previewWakeFrame)
                previewWake = 0f
                previewWakeStartNs = System.nanoTime()
                invalidate()
                choreographer.postFrameCallback(previewWakeFrame)
            }
        }
        holder.addView(preview, FrameLayout.LayoutParams(pw, ph, Gravity.CENTER_HORIZONTAL))
        outer.addView(holder, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(32))
        }
        scroll = ScrollView(this).apply { addView(controls) }
        outer.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        buildControls()
        setContentView(outer)
    }

    /** Controls dobara banata hai (preset/reset ke baad) aur scroll position wahi rakhta hai. */
    private fun rebuildControls() {
        val y = scroll.scrollY
        controls.removeAllViews()
        buildControls()
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun buildControls() {
        val root = controls
        tiltStatus = TextView(this).apply {
            text = "Tilt input: 0% · CENTER"
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(tiltStatus)
        root.addView(button("1) Portrait image chuno (subject auto-detect)") { pickImage() })
        root.addView(button("Reference jaisa preset (sab reset)") { update(ClockCfg()); rebuildControls() })

        root.addView(section("Clock face"))
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "Apple iOS (Liquid)", "Samsung One UI (Staggered)", "OPPO ColorOS (Flux)",
                    "Xiaomi HyperOS (Magazine)", "OnePlus OxygenOS (Immersive)", "Realme UI (Flux 2.0)"
                ))
            setSelection(cfg.face.coerceIn(0, 5))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position != cfg.face) {
                        update(cfg.copy(face = position))
                        rebuildControls()
                    }
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })
        if (cfg.face == 1) {
            root.addView(section("One UI spacing"))
            root.addView(seek("One UI: left pair down / right pair up", cfg.uiColumnVerticalGap, 0f, 0.80f) {
                update(cfg.copy(uiColumnVerticalGap = it))
            })
            root.addView(seek("One UI: horizontal gap between paired digits", cfg.uiDigitGap, 0.20f, 1.20f) {
                update(cfg.copy(uiDigitGap = it))
            })
        }

        root.addView(section("Position & size"))
        root.addView(seek("Clock X", cfg.x, 0f, 1f) { update(cfg.copy(x = it)) })
        root.addView(seek("Clock Y", cfg.y, 0f, 1f) { update(cfg.copy(y = it)) })
        root.addView(seek("Clock size", cfg.size, 0.08f, 0.45f) { update(cfg.copy(size = it)) })
        root.addView(seek("Vertical stretch (short ↔ long)", cfg.stretchY, 0.75f, 1.85f, showValue = true) {
            update(cfg.copy(stretchY = it))
        })
        root.addView(seek("Line spacing (stacked)", cfg.lineSpacing, 0.45f, 1.10f) { update(cfg.copy(lineSpacing = it)) })
        root.addView(toggle("Stacked (HH upar, MM neeche)", cfg.stacked) { update(cfg.copy(stacked = it)) })
        root.addView(toggle("24-hour format", cfg.h24) { update(cfg.copy(h24 = it)) })
        root.addView(toggle("Date dikhao", cfg.showDate) { update(cfg.copy(showDate = it)) })
        root.addView(TextView(this).apply { text = "Date format"; setPadding(0, dp(6), 0, dp(2)) })
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("2-line (MM/dd + Day)", "1-line (Day, Mon D)", "1-line (Day MM/dd)"))
            setSelection(cfg.dateFormat.coerceIn(0, 2))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position != cfg.dateFormat) update(cfg.copy(dateFormat = position))
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        })
        root.addView(seek("Date vertical position", cfg.dateOffsetY, -0.30f, 0.35f) {
            update(cfg.copy(dateOffsetY = it))
        })
        root.addView(seek("Date horizontal position", cfg.dateOffsetX, -0.50f, 0.80f) {
            update(cfg.copy(dateOffsetX = it))
        })
        root.addView(seek("Date size", cfg.dateScale, 0.06f, 0.24f) {
            update(cfg.copy(dateScale = it))
        })
        root.addView(button("Set greeting text (e.g. hello)") {
            val input = EditText(this).apply {
                setSingleLine(true)
                setText(cfg.greeting)
                hint = "hello"
            }
            AlertDialog.Builder(this)
                .setTitle("Lockscreen greeting")
                .setView(input)
                .setPositiveButton("OK") { _, _ -> update(cfg.copy(greeting = input.text.toString().trim())) }
                .setNegativeButton("Clear") { _, _ -> update(cfg.copy(greeting = "")) }
                .show()
        })

        root.addView(section("Font"))
        val names = FontCatalog.get(this).map { it.name }
        fontSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, names)
            setSelection(cfg.font.coerceIn(0, names.size - 1))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != cfg.font) update(cfg.copy(font = pos))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        root.addView(fontSpinner)
        root.addView(button("Apply reference font · Plus Jakarta Sans ExtraBold") {
            val refFont = names.indexOfFirst { it.replace(" ", "").startsWith("PlusJakartaSans", ignoreCase = true) }
                .let { if (it >= 0) it else 7 }
            update(cfg.copy(font = refFont.coerceIn(0, names.lastIndex), weight = 800, width = 100))
            fontSpinner.setSelection(refFont.coerceIn(0, names.lastIndex))
        })
        root.addView(button("Fonts compare karo (preview)") {
            startActivityForResult(Intent(this@MainActivity, FontPreviewActivity::class.java), reqFont)
        })
        root.addView(seek("Letter spacing", cfg.letterSpacing, -0.10f, 0.15f) {
            update(cfg.copy(letterSpacing = it))
        })
        root.addView(seek("Weight (sirf variable fonts)", cfg.weight.toFloat(), 100f, 900f) { update(cfg.copy(weight = it.toInt())) })
        root.addView(seek("Width (Roboto Flex jaise fonts)", cfg.width.toFloat(), 25f, 151f) { update(cfg.copy(width = it.toInt())) })

        root.addView(section("Style"))
        root.addView(toggle("Glass clock (off = solid)", cfg.glass) { update(cfg.copy(glass = it)) })
        root.addView(toggle("Auto colour (off = manual colours below)", cfg.autoColor) { update(cfg.copy(autoColor = it)) })
        root.addView(TextView(this).apply { text = "Solid colour (aur solid mode ki date)"; setPadding(0, dp(8), 0, dp(4)) })
        root.addView(colorRow(intArrayOf(
            Color.WHITE, Color.BLACK, 0xFFFFD54F.toInt(), 0xFFFF8A80.toInt(),
            0xFF80D8FF.toInt(), 0xFFB9F6CA.toInt(), 0xFFEA80FC.toInt()
        )) { update(cfg.copy(color = it)) })

        root.addView(section("Glass presets"))
        root.addView(presetRows())

        root.addView(section("Glass material"))
        root.addView(TextView(this).apply { text = "Glass tint"; setPadding(0, 0, 0, dp(4)) })
        root.addView(colorRow(intArrayOf(
            0xFFB9B4F0.toInt(), 0xFFA9BCD6.toInt(), 0xFFFFFFFF.toInt(),
            0xFF8E93A6.toInt(), 0xFFF0B8CF.toInt(), 0xFFA8E6CF.toInt()
        )) { update(cfg.copy(tint = it)) })
        root.addView(seek("Tint strength", cfg.tintStrength, 0f, 1f) { update(cfg.copy(tintStrength = it)) })
        root.addView(seek("Brightness lift (dark background par halka karo)", cfg.lift, 0f, 1f) { update(cfg.copy(lift = it)) })
        root.addView(seek("Transparency (right = zyada opaque)", cfg.opacity, 0.2f, 1f) { update(cfg.copy(opacity = it)) })
        root.addView(seek("Frost", cfg.frost, 0f, 1f) { update(cfg.copy(frost = it)) })
        root.addView(seek("Blur", cfg.blur, 0f, 1f) { update(cfg.copy(blur = it)) })
        root.addView(seek("Refraction", cfg.refraction, 0f, 1f) { update(cfg.copy(refraction = it)) })
        root.addView(seek("Edge highlights", cfg.edge, 0f, 1f) { update(cfg.copy(edge = it)) })
        root.addView(seek("Reflection (sheen)", cfg.reflection, 0f, 1f) { update(cfg.copy(reflection = it)) })
        root.addView(seek("Shadow", cfg.shadow, 0f, 1f) { update(cfg.copy(shadow = it)) })

        root.addView(section("Image grading"))
        root.addView(seek("Background depth blur (Flux)", cfg.bgBlur, 0f, 1f) { update(cfg.copy(bgBlur = it)) })
        root.addView(seek("Exposure", cfg.gradeExposure, -1f, 1f) { update(cfg.copy(gradeExposure = it)) })
        root.addView(seek("Contrast", cfg.gradeContrast, 0.6f, 1.6f) { update(cfg.copy(gradeContrast = it)) })
        root.addView(seek("Saturation", cfg.gradeSaturation, 0f, 2f) { update(cfg.copy(gradeSaturation = it)) })
        root.addView(seek("Hue shift", cfg.gradeHue, -180f, 180f) { update(cfg.copy(gradeHue = it)) })
        root.addView(seek("Temperature (cool - warm)", cfg.gradeTemp, -1f, 1f) { update(cfg.copy(gradeTemp = it)) })
        root.addView(seek("Tint (green - magenta)", cfg.gradeTint, -1f, 1f) { update(cfg.copy(gradeTint = it)) })
        root.addView(button("Grading reset") {
            update(cfg.copy(gradeExposure = 0f, gradeContrast = 1f, gradeSaturation = 1f,
                gradeHue = 0f, gradeTemp = 0f, gradeTint = 0f))
            rebuildControls()
        })

        root.addView(section("Tilt effect"))
        root.addView(toggle("Tilt wallpaper transition on", cfg.tilt) { update(cfg.copy(tilt = it)) })
        root.addView(toggle("3D parallax effect", cfg.parallax) { update(cfg.copy(parallax = it)) })
        root.addView(seek("Smoothness (right = zyada smooth)", cfg.tiltSmooth, 0f, 1f) { update(cfg.copy(tiltSmooth = it)) })
        root.addView(seek("Tilt angle to reach last image", cfg.tiltRangeDegrees, 10f, 90f, showValue = true, valueSuffix = "°", wholeValue = true) {
            update(cfg.copy(tiltRangeDegrees = it))
        })
        root.addView(toggle("Direction invert", cfg.tiltInvert) { update(cfg.copy(tiltInvert = it)) })

        root.addView(section("Side wallpaper sets"))
        root.addView(TextView(this).apply {
            text = "Center image main wallpaper hai. Har side par same character ke alag versions add karo (subject har image ka apne aap detect hoga). Zyada tilt = sequence mein aage. Max 8 har side."
            setPadding(0, dp(4), 0, dp(8))
        })
        val sideTabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sideTabs.addView(button("← Left") { activeSide = "left"; rebuildControls() }, LinearLayout.LayoutParams(0, -2, 1f))
        sideTabs.addView(button("Right →") { activeSide = "right"; rebuildControls() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(sideTabs)
        val sideImages = if (activeSide == "left") leftImages else rightImages
        root.addView(TextView(this).apply {
            text = "${activeSide.uppercase()} sequence · ${sideImages.size}/8"
            textSize = 14f; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(button("+ Add wallpaper to ${activeSide.uppercase()}") { pickSideImage() })
        sideImages.forEachIndexed { index, image ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(ImageView(this).apply { setImageBitmap(image); scaleType = ImageView.ScaleType.CENTER_CROP },
                LinearLayout.LayoutParams(dp(54), dp(72)).apply { rightMargin = dp(6) })
            row.addView(TextView(this).apply { text = "Wallpaper ${index + 1}" }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(button("↑") { moveSideImage(index, -1) })
            row.addView(button("↓") { moveSideImage(index, 1) })
            row.addView(button("Delete") { removeSideImage(index) })
            root.addView(row)
        }

        root.addView(section("Wallpaper"))
        root.addView(button("2) Live wallpaper set karo (Home / Lock / Both)") { setWallpaper() })
    }

    inner class PreviewView(ctx: Context) : View(ctx) {
        override fun onDraw(canvas: Canvas) {
            scene.draw(canvas, width, height, bg, fg, cfg, Date(), tiltX, tiltY, previewWake)
        }
    }

    // ---------- Image pick + segmentation ----------
    private fun pickImage() {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), reqPick)
    }

    private fun pickSideImage() {
        if (Store.sideCount(this, activeSide) >= 8) {
            Toast.makeText(this, "Each side supports up to 8 wallpapers", Toast.LENGTH_SHORT).show(); return
        }
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), reqSideImage)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == reqPick) data?.data?.let { segment(it) }
        if (requestCode == reqSideImage) data?.data?.let { uri -> addSideVersionFrom(uri) }
        if (requestCode == reqFont) {
            val idx = data?.getIntExtra("font", cfg.font) ?: return
            update(cfg.copy(font = idx))
            fontSpinner.setSelection(idx)
        }
    }

    /** Side wallpaper: decode -> subject cutout -> dono save (background thread). */
    private fun addSideVersionFrom(uri: Uri) {
        val bitmap = try { decode(uri) } catch (e: Exception) {
            Toast.makeText(this, "Wallpaper load failed: ${e.message}", Toast.LENGTH_LONG).show(); return
        }
        val side = activeSide
        Toast.makeText(this, "Subject detect ho raha hai (${side.uppercase()})…", Toast.LENGTH_SHORT).show()
        SubjectCutout.run(bitmap) { cut, refined ->
            if (cut != null) Store.addSideVersion(applicationContext, side, bitmap, cut)
            runOnUiThread {
                bitmap.recycle()
                if (cut != null && !cut.isRecycled) cut.recycle()
                if (cut == null) {
                    Toast.makeText(this, "Subject nahi mila, image add nahi hui", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, if (refined) "Added (mask refined ✓)" else "Added (basic mask)", Toast.LENGTH_SHORT).show()
                    scene.clearSides()
                    reloadSideImages(); rebuildControls(); preview.invalidate()
                }
            }
        }
    }

    private fun removeSideImage(index: Int) {
        Store.removeSideImage(this, activeSide, index)
        scene.clearSides()
        reloadSideImages(); rebuildControls(); preview.invalidate()
    }

    private fun moveSideImage(index: Int, delta: Int) {
        Store.moveSideImage(this, activeSide, index, delta)
        scene.clearSides()
        reloadSideImages(); rebuildControls(); preview.invalidate()
    }

    private fun reloadSideImages() {
        leftImages.forEach { if (!it.isRecycled) it.recycle() }
        rightImages.forEach { if (!it.isRecycled) it.recycle() }
        leftImages = Store.loadSideImages(this, "left")
        rightImages = Store.loadSideImages(this, "right")
    }

    private fun decode(uri: Uri): Bitmap {
        val src = ImageDecoder.createSource(contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > 3200) {
                val s = 3200f / m
                d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
            }
        }
    }

    private fun segment(uri: Uri) {
        val bmp = try { decode(uri) } catch (e: Exception) {
            Toast.makeText(this, "Image load nahi hui: ${e.message}", Toast.LENGTH_LONG).show(); return
        }
        Toast.makeText(this, "Subject detect ho raha hai…", Toast.LENGTH_SHORT).show()
        val opts = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .enableForegroundConfidenceMask()
            .build()
        SubjectSegmentation.getClient(opts)
            .process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { r ->
                val basic = r.foregroundBitmap
                val conf = r.foregroundConfidenceMask
                thread {
                    var refined: Bitmap? = null
                    if (conf != null) {
                        try { refined = MaskRefiner.cutout(bmp, conf) } catch (e: Throwable) { refined = null }
                    }
                    val cut = refined ?: basic
                    if (cut == null) {
                        runOnUiThread { Toast.makeText(this, "Subject nahi mila", Toast.LENGTH_LONG).show() }
                        return@thread
                    }
                    val detector = FaceDetection.getClient(
                        FaceDetectorOptions.Builder()
                            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                            .build()
                    )
                    detector.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener { faces ->
                            detector.close()
                            applyAutoPlacement(bmp, cut, refined != null, faces.map { it.boundingBox })
                        }
                        .addOnFailureListener {
                            detector.close()
                            // Face model can be unavailable on first run; still place using mask + background.
                            applyAutoPlacement(bmp, cut, refined != null, emptyList())
                        }
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Segmentation fail (model download pending ho sakta hai, thodi der baad retry): ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun applyAutoPlacement(bmp: Bitmap, cut: Bitmap, refined: Boolean, faces: List<Rect>) {
        val dm = resources.displayMetrics
        val result = try {
            ClockPositionSolver.findBestClockSpot(bmp, cut, faces, dm.widthPixels, dm.heightPixels)
        } catch (_: Exception) {
            null
        }
        runOnUiThread {
            bg = bmp
            fg = cut
            if (result != null) {
                cfg = cfg.copy(
                    x = result.x / dm.widthPixels.toFloat(),
                    y = result.y / dm.heightPixels.toFloat(),
                    size = (cfg.size * result.scale).coerceIn(0.08f, 0.45f),
                    depthEnabled = result.isDepthEnabled,
                    color = result.textColor
                )
                update(cfg)
            } else {
                preview.invalidate()
            }
            val status = if (refined) "Subject mask refined" else "Basic subject mask"
            val position = result?.let { " · ${it.zone}" } ?: ""
            val depth = if (result?.isDepthEnabled == false) " · depth off for readability" else ""
            Toast.makeText(this, "$status · auto clock placement$position$depth", Toast.LENGTH_LONG).show()
        }
        Store.saveImages(applicationContext, bmp, cut)
    }

    // ---------- Set wallpaper ----------
    private fun setWallpaper() {
        val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this, DepthWallpaperService::class.java))
        try { startActivity(i) }
        catch (e: ActivityNotFoundException) { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
    }
}
