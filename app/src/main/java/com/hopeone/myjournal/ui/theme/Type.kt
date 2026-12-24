package com.hopeone.myjournal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.hopeone.myjournal.R

// 기본 글꼴을 바꿀 때 굵기별 리소스를 함께 교체한다.
private val pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

// Material의 크기와 행간은 유지하고 날짜·시간·개수의 숫자 폭을 통일한다.
private val defaults = Typography()
val Typography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    displayMedium = defaults.displayMedium.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    displaySmall = defaults.displaySmall.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    headlineLarge = defaults.headlineLarge.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    headlineMedium = defaults.headlineMedium.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    headlineSmall = defaults.headlineSmall.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    titleLarge = defaults.titleLarge.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    titleMedium = defaults.titleMedium.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    titleSmall = defaults.titleSmall.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    bodyLarge = defaults.bodyLarge.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    bodyMedium = defaults.bodyMedium.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    bodySmall = defaults.bodySmall.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    labelLarge = defaults.labelLarge.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    labelMedium = defaults.labelMedium.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
    labelSmall = defaults.labelSmall.copy(fontFamily = pretendard, fontFeatureSettings = "tnum"),
)
