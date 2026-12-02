package com.example.depthclock

import android.app.Activity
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
import android.view.View
import android.widget.*
import com.example.depthclock.data.ClockCfg
import com.example.depthclock.data.Store
import com.example.depthclock.fonts.FontCatalog
import com.example.depthclock.render.FrameCompositor
import com.example.depthclock.render.MaskRefiner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var cfg: ClockCfg
    private var bg: Bitmap? = null
    private var fg: Bitmap? = null
    private lateinit var preview: PreviewView
    private lateinit var compositor: FrameCompositor
    private lateinit var fontSpinner: Spinner
    private val reqPick = 1
    private val reqFont = 2

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = Store.load(this)
        compositor = FrameCompositor(applicationContext)
        Store.loadImages(this)?.let { bg = it.first; fg = it.second }
        buildUi()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun update(n: ClockCfg) {
        cfg = n
        Store.save(this, cfg)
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

    private fun seek(name: String, v: Float, lo: Float, hi: Float, cb: (Float) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6), 0, 0) }
        box.addView(TextView(this).apply { text = name })
        box.addView(SeekBar(this).apply {
            max = 1000
            progress = ((v - lo) / (hi - lo) * 1000).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) cb(lo + (hi - lo) * p / 1000f)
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

    // ---------- UI ----------
    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }
        val dm = resources.displayMetrics
        val pw = (dm.widthPixels * 0.55f).toInt()
        val ph = pw * dm.heightPixels / dm.widthPixels
        preview = PreviewView(this)
        root.addView(preview, LinearLayout.LayoutParams(pw, ph).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12)
        })

        root.addView(button("1) Portrait image chuno (subject auto-detect)") { pickImage() })
        root.addView(button("Reference jaisa preset (sab reset)") { update(ClockCfg()); recreate() })

        root.addView(section("Position & size"))
        root.addView(seek("Clock X", cfg.x, 0f, 1f) { update(cfg.copy(x = it)) })
        root.addView(seek("Clock Y", cfg.y, 0f, 1f) { update(cfg.copy(y = it)) })
        root.addView(seek("Clock size", cfg.size, 0.08f, 0.45f) { update(cfg.copy(size = it)) })
        root.addView(seek("Line spacing (stacked)", cfg.lineSpacing, 0.45f, 1.10f) { update(cfg.copy(lineSpacing = it)) })
        root.addView(toggle("Stacked (HH upar, MM neeche)", cfg.stacked) { update(cfg.copy(stacked = it)) })
        root.addView(toggle("24-hour format", cfg.h24) { update(cfg.copy(h24 = it)) })
        root.addView(toggle("Date dikhao", cfg.showDate) { update(cfg.copy(showDate = it)) })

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
        root.addView(button("Fonts compare karo (preview)") {
            startActivityForResult(Intent(this@MainActivity, FontPreviewActivity::class.java), reqFont)
        })
        root.addView(seek("Weight (sirf variable fonts)", cfg.weight.toFloat(), 100f, 900f) { update(cfg.copy(weight = it.toInt())) })
        root.addView(seek("Width (Roboto Flex jaise fonts)", cfg.width.toFloat(), 25f, 151f) { update(cfg.copy(width = it.toInt())) })

        root.addView(section("Style"))
        root.addView(toggle("Glass clock (off = solid)", cfg.glass) { update(cfg.copy(glass = it)) })
        root.addView(TextView(this).apply { text = "Solid colour (aur date ka colour)"; setPadding(0, dp(8), 0, dp(4)) })
        root.addView(colorRow(intArrayOf(
            Color.WHITE, Color.BLACK, 0xFFFFD54F.toInt(), 0xFFFF8A80.toInt(),
            0xFF80D8FF.toInt(), 0xFFB9F6CA.toInt(), 0xFFEA80FC.toInt()
        )) { update(cfg.copy(color = it)) })

        root.addView(section("Glass material"))
        root.addView(TextView(this).apply { text = "Glass tint"; setPadding(0, 0, 0, dp(4)) })
        root.addView(colorRow(intArrayOf(
            0xFFB9B4F0.toInt(), 0xFFA9BCD6.toInt(), 0xFFFFFFFF.toInt(),
            0xFF8E93A6.toInt(), 0xFFF0B8CF.toInt(), 0xFFA8E6CF.toInt()
        )) { update(cfg.copy(tint = it)) })
        root.addView(seek("Tint strength", cfg.tintStrength, 0f, 1f) { update(cfg.copy(tintStrength = it)) })
        root.addView(seek("Transparency (right = zyada opaque)", cfg.opacity, 0.2f, 1f) { update(cfg.copy(opacity = it)) })
        root.addView(seek("Frost", cfg.frost, 0f, 1f) { update(cfg.copy(frost = it)) })
        root.addView(seek("Blur", cfg.blur, 0f, 1f) { update(cfg.copy(blur = it)) })
        root.addView(seek("Refraction", cfg.refraction, 0f, 1f) { update(cfg.copy(refraction = it)) })
        root.addView(seek("Edge highlights", cfg.edge, 0f, 1f) { update(cfg.copy(edge = it)) })
        root.addView(seek("Reflection (sheen)", cfg.reflection, 0f, 1f) { update(cfg.copy(reflection = it)) })
        root.addView(seek("Shadow", cfg.shadow, 0f, 1f) { update(cfg.copy(shadow = it)) })

        root.addView(section("Wallpaper"))
        root.addView(button("2) Live wallpaper set karo (Home / Lock / Both)") { setWallpaper() })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    inner class PreviewView(ctx: Context) : View(ctx) {
        override fun onDraw(canvas: Canvas) {
            compositor.draw(canvas, width, height, bg, fg, cfg)
        }
    }

    // ---------- Image pick + segmentation ----------
    private fun pickImage() {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), reqPick)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == reqPick) data?.data?.let { segment(it) }
        if (requestCode == reqFont) {
            val idx = data?.getIntExtra("font", cfg.font) ?: return
            update(cfg.copy(font = idx))
            fontSpinner.setSelection(idx)
        }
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
                    runOnUiThread {
                        if (cut == null) {
                            Toast.makeText(this, "Subject nahi mila", Toast.LENGTH_LONG).show()
                        } else {
                            bg = bmp; fg = cut
                            preview.invalidate()
                            Toast.makeText(this,
                                if (refined != null) "Subject mask: refined ✓" else "Subject mask: basic (refine nahi hua)",
                                Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (cut != null) Store.saveImages(applicationContext, bmp, cut)
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Segmentation fail (model download pending ho sakta hai, thodi der baad retry): ${e.message}", Toast.LENGTH_LONG).show()
            }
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
