package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import com.jlindemann.science.ai.cards.NfpaLabels
import kotlin.math.sqrt

/**
 * The NFPA 704 diamond as it is printed: four fields in their fixed colours, fire on top, health on
 * the left, reactivity on the right and special hazards below. The same drawing as in the other
 * apps' chats. The element screen keeps its own, smaller one in the theme's colours
 * (`view_nfpa_diamond`), and both take their figures from [NfpaLabels].
 */
class HazardDiamondView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var labels: NfpaLabels? = null
    private val fieldPaint = fill(ChartPalette.NFPA_FIRE)
    private val borderPaint = stroke(ChartPalette.NFPA_BORDER, 1f)
    private val valuePaint = text(18f, 0xFF111111.toInt(), Paint.Align.CENTER, bold = true)

    fun setLabels(labels: NfpaLabels?) {
        this.labels = labels
        contentChanged(labels?.let { listOf(it.fireText, it.healthText, it.reactivityText, it.specialText).joinToString() })
    }

    override fun contentHeight(width: Float): Float = width

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = labels ?: return
        val centreX = width / 2f
        val centreY = height / 2f
        val reach = minOf(width, height) / 2f - borderPaint.strokeWidth
        val side = reach / sqrt(2f)

        canvas.save()
        canvas.rotate(45f, centreX, centreY)
        fun field(left: Float, top: Float, colour: Int) {
            fieldPaint.color = colour
            canvas.drawRect(left, top, left + side, top + side, fieldPaint)
            canvas.drawRect(left, top, left + side, top + side, borderPaint)
        }
        field(centreX - side, centreY - side, ChartPalette.NFPA_FIRE)
        field(centreX, centreY - side, ChartPalette.NFPA_REACTIVITY)
        field(centreX - side, centreY, ChartPalette.NFPA_HEALTH)
        field(centreX, centreY, ChartPalette.NFPA_SPECIAL)
        canvas.restore()

        fun value(text: String, x: Float, y: Float) = canvas.drawText(text, x, y + centred(valuePaint), valuePaint)
        value(data.fire, centreX, centreY - reach / 2)
        value(data.health, centreX - reach / 2, centreY)
        value(data.reactivity, centreX + reach / 2, centreY)
        value(data.special, centreX, centreY + reach / 2)
    }
}
