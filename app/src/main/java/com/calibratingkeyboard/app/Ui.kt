package com.calibratingkeyboard.app

import android.graphics.Color
import android.text.Spannable
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan

/** A phrase with already-typed text greyed and the next character highlighted. */
fun highlightedPhrase(phrase: String, position: Int): CharSequence {
    val s = SpannableString(phrase)
    val i = position.coerceIn(0, phrase.length - 1)
    s.setSpan(ForegroundColorSpan(Color.parseColor("#888888")), 0, i, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    s.setSpan(BackgroundColorSpan(Color.parseColor("#FFC857")), i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    return s
}
