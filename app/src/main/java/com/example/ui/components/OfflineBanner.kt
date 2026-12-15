package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AppError
import com.example.ui.theme.DuneTheme

@Composable
fun OfflineBanner(isArabic: Boolean, modifier: Modifier = Modifier) {
    val colors = DuneTheme.colors
    Text(
        text = AppError.OFFLINE.message(isArabic),
        style = MaterialTheme.typography.labelMedium,
        color = colors.headingInk,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(colors.inputBg, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("offline_banner")
    )
}
