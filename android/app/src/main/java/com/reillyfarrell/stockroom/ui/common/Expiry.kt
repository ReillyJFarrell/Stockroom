package com.reillyfarrell.stockroom.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.reillyfarrell.stockroom.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** Counts days while they're close enough to matter, then switches to the date. */
@Composable
fun expiryText(expiresOn: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, expiresOn).toInt()
    return when (days) {
        0 -> stringResource(R.string.expires_today)
        1 -> stringResource(R.string.expires_tomorrow)
        -1 -> stringResource(R.string.expired_yesterday)
        in 2..30 -> pluralStringResource(R.plurals.expires_in_days, days, days)
        in Int.MIN_VALUE..-2 -> pluralStringResource(R.plurals.expired_days_ago, -days, -days)
        else -> stringResource(R.string.expires_on, formatDate(expiresOn))
    }
}

fun formatDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
