package com.jlindemann.science.utils

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.core.view.drawToBitmap
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R
import java.io.File

/** A stretch of an answer's text as shown, and the cards on screen that stand after it. */
class SharedPiece(val text: CharSequence, val cards: List<View>)

/**
 * An answer as a branded image (roadmap 2.10): the question, the answer and its cards, under the
 * Atomic mark, shared through the system sheet.
 *
 * Drawn from `share_answer_image.xml` off screen, at a fixed width in dp, so an image looks the same
 * whichever screen shared it. A card is a snapshot of the one in the conversation, so it is exactly
 * what the user saw. Cards that stand together are drawn two to a line.
 */
object AnswerShareImage {

    /** The width the image is laid out at; about a phone's, so the card snapshot is not scaled much. */
    private const val WIDTH_DP = 400

    /** Where shared images are written, and the name the FileProvider path declares. */
    private const val DIRECTORY = "shared"

    /**
     * @param answer the answer in the order it is read. The caller leaves locked cards out, so a share
     *   never shows what the paywall hides.
     */
    fun render(activity: Activity, question: String?, answer: List<SharedPiece>): Bitmap {
        val root = LayoutInflater.from(activity).inflate(R.layout.share_answer_image, null, false)
        root.findViewById<TextView>(R.id.share_question).apply {
            text = question.orEmpty()
            visibility = if (question.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val body = root.findViewById<LinearLayout>(R.id.share_answer)
        for (piece in answer) {
            if (piece.text.isNotBlank()) body.addView(text(activity, piece.text))
            val snapshots = piece.cards.filter { it.isLaidOut && it.width > 0 && it.height > 0 }.map { it.drawToBitmap() }
            snapshots.chunked(2).forEach { body.addView(line(activity, it, half = snapshots.size > 1 && it.size == 1)) }
        }

        val width = (WIDTH_DP * activity.resources.displayMetrics.density).toInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        val bitmap = Bitmap.createBitmap(root.measuredWidth, root.measuredHeight, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        return bitmap
    }

    private fun text(activity: Activity, shown: CharSequence) = TextView(activity).apply {
        text = shown
        textSize = 16f
        setLineSpacing(0f, 1.15f)
        setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK))
        layoutParams = below(activity, 12)
    }

    private fun line(activity: Activity, cards: List<Bitmap>, half: Boolean) = LinearLayout(activity).apply {
        layoutParams = below(activity, 16)
        for ((i, card) in cards.withIndex()) {
            addView(ImageView(activity).apply {
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(card)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i > 0) marginStart = (8 * resources.displayMetrics.density).toInt()
                }
            })
        }
        // The last of an odd number is as wide as the ones above it.
        if (half) addView(Space(activity), LinearLayout.LayoutParams(0, 0, 1f).apply {
            marginStart = (8 * resources.displayMetrics.density).toInt()
        })
    }

    private fun below(activity: Activity, gapDp: Int) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (gapDp * activity.resources.displayMetrics.density).toInt()
        }

    /** Write [bitmap] to the cache and open the share sheet with it. */
    fun share(activity: Activity, bitmap: Bitmap) {
        val directory = File(activity.cacheDir, DIRECTORY).apply { mkdirs() }
        // One file, overwritten: the cache holds the latest share only.
        val file = File(directory, "atomic_answer.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            // The ClipData is what lets the sheet show a preview of the image.
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(send, activity.getString(R.string.share)))
    }
}
