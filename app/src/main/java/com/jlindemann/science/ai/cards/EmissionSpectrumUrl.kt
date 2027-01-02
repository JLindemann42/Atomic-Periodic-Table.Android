package com.jlindemann.science.ai.cards

import android.content.Context

/**
 * Where an element's emission-spectrum image lives.
 *
 * The app holds no spectral data — no wavelengths, no intensities — only a pre-rendered image per
 * element. That matters for what the agent is allowed to say: it can show the spectrum, but it
 * cannot name a line, because it does not have one.
 *
 * The images ship with the app, in `assets/emission_lines`, so they show without a connection. The
 * heaviest elements have none.
 */
object EmissionSpectrumUrl {

    private const val FOLDER = "emission_lines"
    private const val EXTENSION = ".gif"

    /** @param symbol the element symbol as authored, e.g. `Fe` */
    fun of(symbol: String): String = "file:///android_asset/$FOLDER/" + fileName(symbol)

    /** Whether there is an image for the element. */
    fun exists(context: Context, symbol: String): Boolean =
        runCatching { context.assets.open("$FOLDER/${fileName(symbol)}").close() }.isSuccess

    private fun fileName(symbol: String) = symbol.trim() + EXTENSION
}
