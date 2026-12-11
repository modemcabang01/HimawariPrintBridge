package id.himawari.printbridge

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable

/** Palet dan pembuat drawable untuk tema "Sunflower" (v0.5.5). Semua dibuat lewat kode, tanpa berkas layout. */
object Sun {
    val CREAM = Color.parseColor("#FFF9EB")
    val CARD = Color.parseColor("#FFFDF7")
    val TAN = Color.parseColor("#F9EED7")
    val PETAL = Color.parseColor("#FFD23F")
    val PETAL_LIGHT = Color.parseColor("#FFE373")
    val GOLD = Color.parseColor("#F9B816")
    val BROWN = Color.parseColor("#5C3A21")
    val BROWN_LIGHT = Color.parseColor("#8C6239")
    val LEAF = Color.parseColor("#8AC926")
    val LEAF_SOFT = Color.parseColor("#E6F4D7")
    val LEAF_DARK = Color.parseColor("#4D7C0F")
    val WARM_YELLOW = Color.parseColor("#FFF0B3")
    val PALE_YELLOW = Color.parseColor("#FFF3C4")
    val RED_SOFT = Color.parseColor("#FEE2E2")
    val RED_DARK = Color.parseColor("#991B1B")

    private fun dp(c: Context, v: Float) = v * c.resources.displayMetrics.density

    fun rounded(c: Context, fill: Int, radiusDp: Float, strokeDp: Float = 0f, stroke: Int = BROWN, dashDp: Float = 0f): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill); cornerRadius = dp(c, radiusDp)
            if (strokeDp > 0f) {
                if (dashDp > 0f) setStroke(dp(c, strokeDp).toInt().coerceAtLeast(1), stroke, dp(c, dashDp), dp(c, dashDp * 0.7f))
                else setStroke(dp(c, strokeDp).toInt().coerceAtLeast(1), stroke)
            }
        }

    fun oval(c: Context, fill: Int, strokeDp: Float, stroke: Int = BROWN): GradientDrawable =
        GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill); setStroke(dp(c, strokeDp).toInt(), stroke) }

    /** Tombol kartun 3D: muka bergradasi, garis tepi cokelat, bayangan cokelat di bawah; saat ditekan muka turun 2dp. */
    fun cartoon(c: Context, top: Int, bottom: Int = top, radiusDp: Float = 16f, shadowDp: Float = 3f, strokeDp: Float = 2f): Drawable {
        fun layered(faceTop: Int, faceBottom: Int): LayerDrawable {
            val shadow = rounded(c, BROWN, radiusDp)
            val face = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
                cornerRadius = dp(c, radiusDp); setStroke(dp(c, strokeDp).toInt(), BROWN)
            }
            return LayerDrawable(arrayOf(shadow, face)).apply {
                setLayerInset(0, 0, dp(c, shadowDp).toInt(), 0, 0)
                setLayerInset(1, 0, faceTop, 0, faceBottom)
            }
        }
        val sh = dp(c, shadowDp).toInt()
        val press = dp(c, 2f).toInt()
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), layered(press, (sh - press).coerceAtLeast(0)))
            addState(intArrayOf(), layered(0, sh))
        }
    }
}
