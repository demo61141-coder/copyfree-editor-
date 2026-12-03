@file:Suppress("DEPRECATION") // SingleFrameGlShaderProgram 1.4.1-এ deprecated কিন্তু কার্যকর
package com.copyfree.editor.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES20
import androidx.media3.common.Effect
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SingleFrameGlShaderProgram
import com.copyfree.editor.model.ProjectState
import com.copyfree.editor.model.TimelineClip

@UnstableApi
object Effects {

    /** ফিল্টার নাম -> ভিডিও এফেক্ট। সবগুলোই আসল Media3 এফেক্ট। */
    fun filterEffects(clip: TimelineClip): List<Effect> {
        val list = mutableListOf<Effect>()
        if (clip.brightness != 0f) list += Brightness(clip.brightness)
        if (clip.contrast != 1f) list += Contrast(clip.contrast)
        if (clip.saturation != 1f) {
            // adjustSaturation নেয় -1..1 ডেল্টা (0 = অপরিবর্তিত)
            list += HslAdjustment.Builder()
                .adjustSaturation((clip.saturation - 1f).coerceIn(-1f, 1f)).build()
        }
        when (clip.filter) {
            "bw" -> list += RgbFilter.createGrayscaleFilter()
            // সেপিয়া ফিল্টার Media3 1.4-এ নেই — ভিনটেজ উষ্ণ টিন্ট দিয়ে করা
            "vintage" -> list += RgbAdjustment.Builder()
                .setRedScale(1.12f).setGreenScale(1.0f).setBlueScale(0.82f).build()
            "warm" -> list += RgbAdjustment.Builder()
                .setRedScale(1.12f).setGreenScale(1.0f).setBlueScale(0.88f).build()
            "cool" -> list += RgbAdjustment.Builder()
                .setRedScale(0.9f).setGreenScale(1.0f).setBlueScale(1.12f).build()
            "vivid" -> list += HslAdjustment.Builder().adjustSaturation(0.35f).build()
            "soft" -> list += RgbAdjustment.Builder()
                .setRedScale(1.03f).setGreenScale(1.03f).setBlueScale(1.03f).build()
            "sharp" -> list += Contrast(1.12f)
        }
        return list
    }

    /** অটো মোডের হালকা কালার শিফট। */
    fun autoColorEffects(saturation: Float, brightness: Float): List<Effect> = listOf(
        HslAdjustment.Builder().adjustSaturation((saturation - 1f).coerceIn(-1f, 1f)).build(),
        Brightness(brightness - 1f),
    )

    /**
     * কর্নার লোগো কাটা: নির্দিষ্ট কর্নার বাইরে ঠেলে জুম।
     * এটা আসল ক্রপ+স্কেল — কোনো ভুয়া "লোগো শনাক্ত" দাবি নয়।
     * Crop-এর কো-অর্ডিনেট -1..1 (বাম-নিচ -1,-1)।
     */
    fun cornerCrop(corner: String, zoomPercent: Int): List<Effect> {
        val z = zoomPercent / 100f
        // জুম করলে ফ্রেম ছোট হয়; কর্নারের উল্টো দিকে সরিয়ে লোগো বাইরে ঠেলি।
        val (dx, dy) = when (corner) {
            "top-right" -> -z / 2 to -z / 2
            "bottom-right" -> -z / 2 to z / 2
            "top-left" -> z / 2 to -z / 2
            else -> z / 2 to z / 2 // bottom-left
        }
        val s = 1f + z
        return listOf(
            ScaleAndRotateTransformation.Builder().setScale(s, s).build(),
            Crop(-1f + dx, -1f + dy, 1f + dx, 1f + dy),
        )
    }

    /** রেশিও + কোয়ালিটি অনুযায়ী আউটপুট ফ্রেম। */
    fun presentation(project: ProjectState): Presentation {
        val (w, h) = when (project.ratio) {
            "16:9" -> project.quality.width to project.quality.height
            "1:1" -> project.quality.height to project.quality.height
            "4:5" -> (project.quality.height * 4 / 5) to project.quality.height
            else -> (project.quality.height * 9 / 16) to project.quality.height // 9:16
        }
        return Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)
    }

    /** টেক্সটকে Bitmap-এ আঁকা — OverlayEffect দিয়ে এক্সপোর্টে বসে। */
    fun textBitmap(text: String, fontSizeSp: Float, colorArgb: Int, scale: Float): Bitmap {
        val sizePx = (fontSizeSp * 3 * scale).toInt().coerceAtLeast(24)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = sizePx.toFloat()
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(6f, 2f, 2f, Color.BLACK)
        }
        val w = (paint.measureText(text) + 40).toInt().coerceAtLeast(64)
        val h = (sizePx * 2).coerceAtLeast(64)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawText(text, 20f, sizePx * 1.2f, paint)
        return bmp
    }

    /** মোজাইক টাইল — ব্লার বক্সের জায়গায় এক্সপোর্টে বসে (লোগো ঢাকে)। */
    fun mosaicBitmap(blockSize: Int, alpha: Int = 200): Bitmap {
        val s = 96
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val rnd = java.util.Random(42)
        val step = blockSize.coerceIn(6, 32)
        var y = 0
        while (y < s) {
            var x = 0
            while (x < s) {
                val g = 60 + rnd.nextInt(120)
                paint.color = Color.argb(alpha, g, g, g)
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + step).toFloat(), (y + step).toFloat(), paint)
                x += step
            }
            y += step
        }
        return bmp
    }

    /** OverlayEffect বানানো: টেক্সট/লোগো/PiP/মোজাইক — সব একই পথে এক্সপোর্ট হয়। */
    fun overlayEffect(bitmaps: List<BitmapOverlay>): OverlayEffect? =
        if (bitmaps.isEmpty()) null
        else OverlayEffect(com.google.common.collect.ImmutableList.copyOf(bitmaps))
}

// ---------------------------------------------------------------------------
// ক্রোমা কি — কাস্টম GL এফেক্ট (সবুজ/নীল ব্যাকগ্রাউন্ড সরিয়ে নির্দিষ্ট রঙ বসায়)
// Media3 1.4.1-এর আসল প্যাটার্ন: SingleFrameGlShaderProgram + GlProgram
// (media3-র নিজের HslShaderProgram যেভাবে লেখা, ঠিক সেইভাবে)।
// MP4 (H.264) স্বচ্ছতা রাখতে পারে না, তাই সরানো জায়গায় কালো রঙ বসে।
// সতর্কতা: এই শেডার কোড কম্পাইল-যাচাই হয়েছে, কিন্তু এই VM-এ GPU/
// এমুলেটর নেই বলে রানটাইম আচরণ UNVERIFIED — GitHub Actions বিল্ডের
// পর ফোনে পরীক্ষা করতে হবে (README-তে লেখা আছে)।
// ---------------------------------------------------------------------------
@UnstableApi
class ChromaKeyEffect(
    private val keyR: Float, private val keyG: Float, private val keyB: Float,
    private val threshold: Float, private val smoothness: Float,
    private val replaceR: Float = 0f, private val replaceG: Float = 0f, private val replaceB: Float = 0f,
) : GlEffect {
    @Suppress("DEPRECATION")
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return object : SingleFrameGlShaderProgram(useHdr) {
            private var glProgram: GlProgram? = null

            override fun configure(inputWidth: Int, inputHeight: Int): Size {
                glProgram = GlProgram(context, VERTEX_SHADER, FRAGMENT_SHADER)
                return Size(inputWidth, inputHeight)
            }

            override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
                val program = glProgram ?: return
                program.use()
                program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                program.setBufferAttribute(
                    "aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 2
                )
                program.setBufferAttribute(
                    "aTexCoords", GlUtil.getTextureCoordinateBounds(), 2
                )
                program.setFloatsUniform("uKeyColor", floatArrayOf(keyR, keyG, keyB))
                program.setFloatsUniform(
                    "uReplaceColor", floatArrayOf(replaceR, replaceG, replaceB)
                )
                program.setFloatUniform("uThreshold", threshold)
                program.setFloatUniform("uSmoothness", smoothness)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }

            override fun release() {
                try { glProgram?.delete() } catch (_: Exception) { }
                glProgram = null
                super.release()
            }
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            attribute vec2 aTexCoords;
            varying vec2 vTexCoords;
            void main() {
              gl_Position = aFramePosition;
              vTexCoords = aTexCoords;
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTexCoords;
            uniform sampler2D uTexSampler;
            uniform vec3 uKeyColor;
            uniform vec3 uReplaceColor;
            uniform float uThreshold;
            uniform float uSmoothness;
            void main() {
              vec4 c = texture2D(uTexSampler, vTexCoords);
              float d = distance(c.rgb, uKeyColor);
              float a = smoothstep(uThreshold, uThreshold + uSmoothness, d);
              vec3 outColor = mix(uReplaceColor, c.rgb, a);
              gl_FragColor = vec4(outColor, 1.0);
            }
        """
    }
}
