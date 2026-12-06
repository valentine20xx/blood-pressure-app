package dev.bplog.app.fakes

import dev.bplog.app.domain.report.ReportTextStyle
import dev.bplog.app.domain.report.TextMeasurer

/** Every character is half the font size wide, so line breaks are easy to predict in tests. */
class FixedWidthMeasurer : TextMeasurer {
    override fun width(text: String, style: ReportTextStyle): Float = text.length * charWidth(style)

    fun charWidth(style: ReportTextStyle): Float = style.size / 2f
}
