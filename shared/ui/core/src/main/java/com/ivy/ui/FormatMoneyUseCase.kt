package com.ivy.ui

import android.content.Context
import com.ivy.base.numberformat.NumberFormatPreferences
import com.ivy.domain.features.Features
import com.ivy.ui.time.DevicePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.DecimalFormat
import javax.inject.Inject
import kotlin.math.abs

const val THOUSAND = 1_000
const val MILLION = 1_000_000
const val BILLION = 1_000_000_000

class FormatMoneyUseCase @Inject constructor(
    private val features: Features,
    private val devicePreferences: DevicePreferences,
    @ApplicationContext private val context: Context
) {

    private val locale = devicePreferences.locale()

    private fun formatter(pattern: String): DecimalFormat =
        DecimalFormat(pattern, NumberFormatPreferences.mode.symbols(locale))

    suspend fun format(value: Double, shortenAmount: Boolean): String {
        if (abs(value) >= THOUSAND && shortenAmount) {
            val shortenFormatter = formatter("###,###.##")
            val result = if (abs(value) >= BILLION) {
                "${shortenFormatter.format(value / BILLION)}b"
            } else if (abs(value) >= MILLION) {
                "${shortenFormatter.format(value / MILLION)}m"
            } else {
                "${shortenFormatter.format(value / THOUSAND)}k"
            }
            return result
        } else {
            val showDecimalPoint = features.showDecimalNumber.isEnabled(context)

            val pattern = if (showDecimalPoint) "###,###.00" else "###,###"
            return formatter(pattern).format(value)
        }
    }
}