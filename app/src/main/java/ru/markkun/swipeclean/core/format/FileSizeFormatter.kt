package ru.markkun.swipeclean.core.format

import java.util.Locale

object FileSizeFormatter {

    private val russianLocale: Locale = Locale.forLanguageTag("ru-RU")

    private const val KIB = 1024.0
    private const val MIB = 1024.0 * 1024.0
    private const val GIB = 1024.0 * 1024.0 * 1024.0

    fun format(sizeBytes: Long): String {
        if (sizeBytes <= 0L) return "0 Б"
        val value = sizeBytes.toDouble()
        return when {
            value < KIB -> "$sizeBytes Б"
            value < MIB -> {
                val kb = value / KIB
                if (kb < 10.0) {
                    String.format(russianLocale, "%.1f КБ", kb)
                } else {
                    String.format(russianLocale, "%.0f КБ", kb)
                }
            }
            value < GIB -> {
                val mb = value / MIB
                if (mb < 10.0) {
                    String.format(russianLocale, "%.1f МБ", mb)
                } else {
                    String.format(russianLocale, "%.0f МБ", mb)
                }
            }
            else -> String.format(russianLocale, "%.2f ГБ", value / GIB)
        }
    }
}
