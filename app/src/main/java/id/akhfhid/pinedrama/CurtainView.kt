package id.akhfhid.pinedrama

import android.animation.TimeInterpolator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/**
 * Layar pembuka: tirai panggung terbuka, pohon pinus muncul di bawah sorot lampu.
 * Rancangannya ada di desain/PineDrama.figcraft (halaman "Animasi · Pembuka", bidang 411 x 914).
 */
@SuppressLint("ViewConstructor")
class CurtainView(context: Context, loadingText: String) : FrameLayout(context) {
    private val stage = image(R.drawable.panggung)
    private val light = image(R.drawable.sorot)
    private val pine = image(R.drawable.pinus)
    private val curtainLeft = image(R.drawable.tirai)
    private val curtainRight = image(R.drawable.tirai)
    private val valance = image(R.drawable.tirai_atas)
    private val title = label("PineDrama", 38f, "#FFF6DF", Typeface.DEFAULT_BOLD)
    private val loading = label(loadingText, 14f, "#D9FFF6DF", Typeface.DEFAULT)
    private var opened = false
    private var ready = false
    private var leaving = false
    private var whenOpen: (() -> Unit)? = null

    init {
        setBackgroundColor(Color.parseColor("#051610"))
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = loadingText
        listOf(light, pine, title, loading).forEach { it.alpha = 0f }
    }

    private fun image(res: Int) = ImageView(context).also {
        it.setImageResource(res)
        it.scaleType = ImageView.ScaleType.FIT_XY
        it.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(it, LayoutParams(0, 0))
    }

    private fun label(value: String, size: Float, color: String, face: Typeface) = TextView(context).also {
        it.text = value
        it.textSize = size
        it.typeface = face
        it.gravity = Gravity.CENTER
        it.setTextColor(Color.parseColor(color))
        addView(it, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val x = w / 411f
        val y = h / 914f
        place(stage, 0f, 0f, w.toFloat(), h.toFloat())
        place(light, 0f, 0f, w.toFloat(), h.toFloat())
        val pineHeight = minOf(325.5f * y, 325.5f * x * 1.15f)
        val pineWidth = pineHeight * 490 / 638
        place(pine, (w - pineWidth) / 2, 640 * y - pineHeight, pineWidth, pineHeight)
        pine.pivotX = pineWidth / 2
        pine.pivotY = pineHeight
        place(curtainLeft, -12 * x, -24 * y, 222 * x, 960 * y)
        place(curtainRight, 201 * x, -24 * y, 222 * x, 960 * y)
        curtainLeft.pivotX = 0f
        curtainRight.pivotX = 222 * x
        place(valance, -6 * x, -10 * y, 423 * x, 423 * x * 404 / 1280)
        (title.layoutParams as LayoutParams).topMargin = (706 * y).toInt()
        (loading.layoutParams as LayoutParams).topMargin = (776 * y).toInt()
        post { requestLayout(); if (!opened) { opened = true; open(y) } }
    }

    private fun place(view: View, x: Float, y: Float, w: Float, h: Float) {
        view.layoutParams = LayoutParams(w.toInt(), h.toInt()).apply { leftMargin = x.toInt(); topMargin = y.toInt() }
    }

    private fun View.play(delay: Long, time: Long, curve: TimeInterpolator, change: android.view.ViewPropertyAnimator.() -> Unit) {
        animate().setStartDelay(delay).setDuration(time).setInterpolator(curve).withLayer().apply(change)
    }

    private fun open(y: Float) {
        val part = PathInterpolator(.65f, 0f, .15f, 1f)
        val out = DecelerateInterpolator()
        curtainLeft.play(150, 800, part) { scaleX(FOLDED) }
        curtainRight.play(150, 800, part) { scaleX(FOLDED) }
        light.play(420, 480, out) { alpha(1f) }
        pine.scaleX = .55f
        pine.scaleY = .55f
        pine.play(420, 560, OvershootInterpolator(1.4f)) { alpha(1f); scaleX(1f); scaleY(1f) }
        title.translationY = 24 * y
        title.play(780, 360, out) { alpha(1f); translationY(0f) }
        // Teks memuat hanya untuk koneksi lambat.
        loading.play(2600, 400, out) { alpha(1f) }
        postDelayed({ ready = true; whenOpen?.invoke(); whenOpen = null }, 1450)
    }

    /** Menutup layar ini setelah tirainya selesai terbuka, lalu memanggil [done]. */
    fun leave(done: () -> Unit) {
        if (leaving) return
        leaving = true
        val go = {
            val away = PathInterpolator(.5f, 0f, .9f, .4f)
            curtainLeft.play(0, 260, away) { translationX(-curtainLeft.width * .4f) }
            curtainRight.play(0, 260, away) { translationX(curtainRight.width * .4f) }
            valance.play(0, 260, away) { translationY(-valance.height.toFloat()) }
            animate().setDuration(300).alpha(0f).withEndAction(done)
            Unit
        }
        if (ready) go() else whenOpen = go
    }

    private companion object {
        /** Lebar tirai yang sudah terkumpul di pinggir. */
        const val FOLDED = .27f
    }
}
