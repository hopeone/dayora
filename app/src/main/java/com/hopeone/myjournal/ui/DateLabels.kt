package com.hopeone.myjournal.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

internal fun formatMonth(month: YearMonth): String {
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "yMMMM")
    return month.format(DateTimeFormatter.ofPattern(pattern, locale))
}

internal fun formatDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault()))

@Composable
internal fun formatTime(instant: Instant): String {
    // Android의 12·24시간 설정과 현지 시간대를 반영한다.
    return DateFormat.getTimeFormat(LocalContext.current).format(Date.from(instant))
}

@Composable
internal fun formatTimestamp(instant: Instant): String {
    val date = instant.atZone(ZoneId.systemDefault()).toLocalDate()
    val label = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return "$label ${formatTime(instant)}"
}

// 목록 카드에서는 날짜 제목 아래에 현지 시간대와 오전·오후를 표시한다.
internal fun formatEntryTime(instant: Instant): String {
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "ahm")
    return DateTimeFormatter.ofPattern(pattern, locale).withZone(ZoneId.systemDefault()).format(instant)
}
