package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChatMessage

/** One place for service logos. A new connector or service only needs one line here. */
class Brand(val name: String, pattern: String, val icon: Int, val monochrome: Boolean = false) {
    val regex = Regex("(?<![A-Za-z])(?:$pattern)(?![A-Za-z])", RegexOption.IGNORE_CASE)
}

val brands = listOf(
    Brand("Stripe", "stripe|سترايب", R.drawable.ic_svg_stripe, true),
    Brand("PayPal", "paypal|باي ?بال", R.drawable.ic_svg_paypal, true),
    Brand("Google Pay", "google ?pay|gpay", R.drawable.ic_svg_google_pay),
    Brand("Google Play", "google ?play|جوجل بلاي", R.drawable.ic_svg_google_play),
    Brand("AdSense", "adsense|أدسنس", R.drawable.ic_svg_adsense),
    Brand("Google Forms", "google ?forms", R.drawable.ic_svg_google_forms),
    Brand("Google Cloud", "google ?cloud|gcloud", R.drawable.ic_svg_google_cloud),
    Brand("MongoDB", "mongodb|mongoose|مونجو", R.drawable.ic_svg_mongodb),
    Brand("Amazon", "amazon|أمازون", R.drawable.ic_svg_amazon, true),
    Brand("GitHub", "github|جيت ?هب", R.drawable.ic_svg_github, true),
    Brand("npm", "npm", R.drawable.ic_svg_npm, true),
    Brand("Vite", "vite", R.drawable.ic_svg_vite, true)
)

fun brandsIn(text: String): List<Brand> = brands.filter { it.regex.containsMatchIn(text) }

@Composable
fun BrandStrip(message: ChatMessage) {
    val found = remember(message.text, message.devProject) {
        val code = message.devProject?.files.orEmpty().joinToString("\n") { it.content.take(4000) }
        brandsIn(message.text + "\n" + code).take(6)
    }
    if (found.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        found.forEach { brand ->
            AssistChip(
                onClick = {},
                label = { Text(brand.name) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(brand.icon),
                        contentDescription = null,
                        tint = if (brand.monochrome) LocalContentColor.current else Color.Unspecified,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
    }
}
