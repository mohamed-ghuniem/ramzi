package com.ramzi.design.android

import android.content.Context
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * The app's two voices, loaded from assets so this module needs no androidx, no R
 * class and no minSdk bump. Every Typeface is created once and cached: creating a
 * Typeface per TextView is the single most expensive mistake available here.
 *
 *  - text    IBM Plex Sans Arabic, four weights. Every row, every body line, the wordmark.
 *  - display Noto Naskh Arabic. Only D1/D2/D3 and headings. Never a row, never a body line.
 *
 * The naskh/sans split is a rule, not a preference: naskh carries the display voice,
 * sans carries everything that has to be read at speed.
 */
object RamziFonts {

    /* الملفات في res/font مرة واحدة، مش في assets كمان: نفس الخط بنسختين كان بياخد
       نص ميجا زيادة في التطبيق. */
    private val cache = ConcurrentHashMap<Int, Typeface>()

    private fun load(context: Context, id: Int): Typeface = cache.getOrPut(id) {
        androidx.core.content.res.ResourcesCompat.getFont(context, id)
            ?: Typeface.DEFAULT
    }

    /** IBM Plex Sans Arabic Regular. Body and rows. */
    fun regular(context: Context): Typeface = load(context, eg.masaad.app.R.font.plex_regular)

    /** IBM Plex Sans Arabic Medium. The action word, the wordmark. */
    fun medium(context: Context): Typeface = load(context, eg.masaad.app.R.font.plex_medium)

    /** IBM Plex Sans Arabic SemiBold. Row titles. */
    fun semibold(context: Context): Typeface = load(context, eg.masaad.app.R.font.plex_semibold)

    /** IBM Plex Sans Arabic Bold. Reserved: nothing in the current pages needs it. */
    fun bold(context: Context): Typeface = load(context, eg.masaad.app.R.font.plex_bold)

    /**
     * The display voice, by the user's decision of 14 Dec: Plex semibold, everywhere at once.
     * Measured after that decision (font units, no rendering involved): both faces do put the
     * hamza on its own alef, so the choice is weight and width, not a defect. Plex draws the
     * hamza 1.8x wider than the naskh cut (228 vs 128 units) and its marks sit looser, which is
     * what reads as clean at 44 and 60. Kept behind this name so the face is one line.
     */
    fun display(context: Context): Typeface = load(context, eg.masaad.app.R.font.plex_semibold)
}
