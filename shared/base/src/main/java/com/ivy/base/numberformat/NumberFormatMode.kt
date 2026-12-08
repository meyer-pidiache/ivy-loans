package com.ivy.base.numberformat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * How amounts are displayed and parsed.
 *
 * [SYSTEM] keeps the device locale behavior. The other options exist because the
 * phone language and the local number convention do not always match.
 */
enum class NumberFormatMode {
    SYSTEM,
    COMMA_DECIMAL,
    DOT_DECIMAL;

    fun decimalSeparator(locale: Locale = Locale.getDefault()): Char = when (this) {
        SYSTEM -> DecimalFormatSymbols.getInstance(locale).decimalSeparator
        COMMA_DECIMAL -> '.'
        DOT_DECIMAL -> ','
    }

    fun groupingSeparator(locale: Locale = Locale.getDefault()): Char = when (this) {
        SYSTEM -> DecimalFormatSymbols.getInstance(locale).groupingSeparator
        COMMA_DECIMAL -> ','
        DOT_DECIMAL -> '.'
    }

    fun symbols(locale: Locale = Locale.getDefault()): DecimalFormatSymbols =
        DecimalFormatSymbols.getInstance(locale).apply {
            decimalSeparator = this@NumberFormatMode.decimalSeparator(locale)
            groupingSeparator = this@NumberFormatMode.groupingSeparator(locale)
        }

    fun example(locale: Locale = Locale.getDefault()): String =
        DecimalFormat("#,##0.00", symbols(locale)).format(EXAMPLE_AMOUNT)

    companion object {
        private const val EXAMPLE_AMOUNT = 1234.56

        val DEFAULT = SYSTEM

        fun from(value: String?): NumberFormatMode =
            values().firstOrNull { it.name == value } ?: DEFAULT
    }
}

/**
 * App-wide number format. It is initialized at startup from shared preferences
 * and updated when the user changes the setting.
 */
object NumberFormatPreferences {
    var mode: NumberFormatMode by mutableStateOf(NumberFormatMode.DEFAULT)
}
