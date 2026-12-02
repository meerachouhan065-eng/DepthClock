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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var cfg: ClockCfg
    private var bg: Bitmap? = null
    private var fg: Bitmap? = null
    private lateinit var preview: PreviewView
    private val reqPick = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = Store.load(this)
        Store.loadImages(this)?.let { bg = it.first; fg = it.second }
        buildUi()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun update(n: ClockCfg) {
        cfg = n
        Store.save(this, cfg)
        preview.invalidate()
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

        root.addView(Button(this).apply {
            text = "1) Portrait image chuno (subject auto-detect)"
            setOnClickListener { pickImage() }
        })
        root.addView(seek("Clock X", cfg.x, 0f, 1f) { update(cfg.copy(x = it)) })
        root.addView(seek("Clock Y", cfg.y, 0f, 1f) { update(cfg.copy(y = it)) })
        root.addView(seek("Clock size", cfg.size, 0.05f, 0.30f) { update(cfg.copy(size = it)) })

        root.addView(label("Color"))
        root.addView(colorRow())

        root.addView(label("Font"))
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, ClockRenderer.fontNames)
            setSelection(cfg.font)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != cfg.font) update(cfg.copy(font = pos))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })

        root.addView(toggle("Stacked (HH upar, MM neeche)", cfg.stacked) { update(cfg.copy(stacked = it)) })
        root.addView(toggle("24-hour format", cfg.h24) { update(cfg.copy(h24 = it)) })
        root.addView(toggle("Date dikhao", cfg.showDate) { update(cfg.copy(showDate = it)) })

        root.addView(Button(this).apply {
            text = "2) Live wallpaper set karo"
            setOnClickListener { setWallpaper() }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun label(t: String) = TextView(this).apply { text = t; setPadding(0, dp(12), 0, 0) }

    private fun seek(name: String, v: Float, lo: Float, hi: Float, cb: (Float) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0) }
        box.addView(TextView(this).apply { text = name })
        box.addView(SeekBar(this).apply {
            max = 1000
            progress = ((v - lo) / (hi - lo) * 1000).toInt()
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

    private fun colorRow(): View {
        val colors = intArrayOf(
            Color.WHITE, Color.BLACK, 0xFFFFD54F.toInt(), 0xFFFF8A80.toInt(),
            0xFF80D8FF.toInt(), 0xFFB9F6CA.toInt(), 0xFFEA80FC.toInt()
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (col in colors) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(col); setStroke(dp(2), Color.GRAY)
                }
                setOnClickListener { update(cfg.copy(color = col)) }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(8) })
        }
        return row
    }

    inner class PreviewView(ctx: Context) : View(ctx) {
        override fun onDraw(canvas: Canvas) {
            ClockRenderer.draw(canvas, width, height, bg, fg, cfg)
        }
    }

    // ---------- Image pick + segmentation ----------
    private fun pickImage() {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), reqPick)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqPick && resultCode == RESULT_OK) data?.data?.let { segment(it) }
    }

    private fun decode(uri: Uri): Bitmap {
        val src = ImageDecoder.createSource(contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > 1600) {
                val s = 1600f / m
                d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
            }
        }
    }

    private fun segment(uri: Uri) {
        val bmp = try { decode(uri) } catch (e: Exception) {
            Toast.makeText(this, "Image load nahi hui: ${e.message}", Toast.LENGTH_LONG).show(); return
        }
        Toast.makeText(this, "Subject detect ho raha hai…", Toast.LENGTH_SHORT).show()
        val opts = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        SubjectSegmentation.getClient(opts)
            .process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { r ->
                val cut = r.foregroundBitmap
                if (cut == null) {
                    Toast.makeText(this, "Subject nahi mila", Toast.LENGTH_LONG).show()
                } else {
                    bg = bmp; fg = cut
                    preview.invalidate()
                    thread { Store.saveImages(applicationContext, bmp, cut) }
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
