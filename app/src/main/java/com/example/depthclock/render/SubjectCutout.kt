package com.example.depthclock.render

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlin.concurrent.thread

/** Ek image ka subject cutout (ML Kit + MaskRefiner). onDone background thread par aata hai. */
object SubjectCutout {
    fun run(bmp: Bitmap, onDone: (cut: Bitmap?, refined: Boolean) -> Unit) {
        val opts = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .enableForegroundConfidenceMask()
            .build()
        val seg = SubjectSegmentation.getClient(opts)
        seg.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { r ->
                val basic = r.foregroundBitmap
                val conf = r.foregroundConfidenceMask
                thread {
                    var refined: Bitmap? = null
                    if (conf != null) {
                        try { refined = MaskRefiner.cutout(bmp, conf) } catch (e: Throwable) { refined = null }
                    }
                    try { seg.close() } catch (e: Exception) { }
                    onDone(refined ?: basic, refined != null)
                }
            }
            .addOnFailureListener {
                try { seg.close() } catch (e: Exception) { }
                onDone(null, false)
            }
    }
}
