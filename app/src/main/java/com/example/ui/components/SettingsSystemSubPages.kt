package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.model.AdsPreferences
import com.example.model.DunePreferences
import com.example.model.SubscriptionPlan
import com.example.ui.theme.MomentumGreen
import com.example.ui.theme.MomentumGreenDark
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.roundToInt

// Parental Security UI has been completely redesigned into com.example.ui.components.parentsecurity.ParentSecurityRoot
// backed by real Firebase Auth, single trusted parent device registration, AndroidKeyStore ECDSA P-256 keys,
// and native Android BiometricPrompt (BIOMETRIC_STRONG). Zero plaintext PIN code remains.

internal fun planDisplayName(plan: SubscriptionPlan, isArabic: Boolean): String = when (plan) {
    SubscriptionPlan.FREE -> if (isArabic) "مجاني" else "Free"
    SubscriptionPlan.STUDENT -> if (isArabic) "طالب" else "Student"
    SubscriptionPlan.MEDIUM -> if (isArabic) "متوسط" else "Medium"
    SubscriptionPlan.PRO -> "Pro"
    SubscriptionPlan.MAX -> "Max"
}

// ============================================================================
// 5A) DAILY USAGE — Clean quota metrics only (offer cards removed)
// ============================================================================
@Composable
internal fun DailyUsageSubPage(
    preferences: DunePreferences,
    isArabic: Boolean,
    uiFont: FontFamily
) {
    val soft = rememberSoftPremiumTokens()
    val plan = preferences.plan
    val usage = preferences.usage
    val overallRatio = (usage.messagesToday.toFloat() / plan.dailyMessages.coerceAtLeast(1)).coerceIn(0f, 1f)
    val usedPct = (overallRatio * 100f).roundToInt()
    val filledBars = (overallRatio * 10f).roundToInt().coerceIn(if (usage.messagesToday > 0) 1 else 0, 10)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        ProgressInMotionCard(
            title = if (isArabic) "الاستهلاك اليومي" else "Progress in motion",
            badgeText = if (isArabic) "$usedPct% مستخدم" else "$usedPct% used",
            subtitleLabel = if (isArabic) "الزخم" else "Momentum",
            subtitleText = if (isArabic) {
                "${usage.streakDays} أيام متواصلة · ${planDisplayName(plan, true)}"
            } else {
                "You're on a roll! ${usage.streakDays} day${if (usage.streakDays == 1) "" else "s"} strong."
            },
            progressFraction = overallRatio,
            filledBars = filledBars
        )

        // 2-Column Bento Quota Metric Cards
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "تفاصيل الحصص اليومية" else "Daily quota breakdown",
                uiFont = uiFont
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuotaBentoCard(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    tint = soft.inkPrimary,
                    label = if (isArabic) "الرسائل" else "Messages",
                    used = usage.messagesToday,
                    limit = plan.dailyMessages,
                    uiFont = uiFont,
                    modifier = Modifier.weight(1f)
                )
                QuotaBentoCard(
                    icon = Icons.Outlined.Science,
                    tint = soft.inkPrimary,
                    label = if (isArabic) "الأبحاث" else "Research",
                    used = usage.researchToday,
                    limit = plan.dailyResearch,
                    uiFont = uiFont,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuotaBentoCard(
                    icon = Icons.Outlined.Code,
                    tint = soft.inkPrimary,
                    label = if (isArabic) "البرمجة" else "Dev builds",
                    used = usage.devBuildsToday,
                    limit = plan.dailyDevBuilds,
                    uiFont = uiFont,
                    modifier = Modifier.weight(1f)
                )
                QuotaBentoCard(
                    icon = Icons.Outlined.MicNone,
                    tint = soft.inkPrimary,
                    label = if (isArabic) "دقائق الصوت" else "Voice min",
                    used = usage.voiceMinutesToday,
                    limit = plan.dailyVoiceMinutes,
                    uiFont = uiFont,
                    modifier = Modifier.weight(1f)
                )
            }
            QuotaBentoCard(
                icon = Icons.Outlined.Image,
                tint = soft.inkPrimary,
                label = if (isArabic) "معاينات الصور" else "Image previews",
                used = usage.imagesToday,
                limit = plan.dailyImages,
                uiFont = uiFont,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ============================================================================
// 5B) SUBSCRIPTION PLANS — Vertical stacked menu list (tapping opens full detail page)
// ============================================================================
@Composable
internal fun PlansMenuSubPage(
    activePlan: SubscriptionPlan,
    isArabic: Boolean,
    uiFont: FontFamily,
    onOpenPlanDetail: (SubscriptionPlan) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "اختر خطة" else "Available plans",
                subtitle = if (isArabic) "اضغط على أي خطة لقراءة كافة التفاصيل والمزايا" else "Tap any plan to read full details and benefits",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                SubscriptionPlan.entries.forEachIndexed { idx, tier ->
                    val isCurrent = tier == activePlan
                    val title = planDisplayName(tier, isArabic)
                    val tagline = planShortTagline(tier, isArabic)
                    val priceText = if (tier.monthlyUsd == 0) {
                        if (isArabic) "مجاني" else "$0"
                    } else {
                        "$${tier.monthlyUsd}/mo"
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onOpenPlanDetail(tier) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("plan_card_${tier.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SoftPremiumIconWell(
                            size = 38.dp,
                            cornerRadius = 12.dp,
                            highlighted = isCurrent
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WorkspacePremium,
                                contentDescription = null,
                                tint = if (isCurrent) soft.primaryInk else soft.inkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        letterSpacing = 0.sp
                                    ),
                                    color = soft.inkPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (isCurrent) {
                                    SoftPremiumPill(
                                        text = if (isArabic) "الحالية" else "Active",
                                        fontFamily = uiFont,
                                        selected = true,
                                        fontSize = 10.sp,
                                        horizontalPadding = 8.dp,
                                        verticalPadding = 2.dp
                                    )
                                } else if (tier == SubscriptionPlan.STUDENT) {
                                    SoftPremiumPill(
                                        text = "EDU",
                                        fontFamily = fonts.mono,
                                        fontSize = 9.5.sp,
                                        horizontalPadding = 7.dp,
                                        verticalPadding = 2.dp,
                                        textDirection = TextDirection.Ltr
                                    )
                                }
                            }
                            Text(
                                text = tagline,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 12.5.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = priceText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = if (tier.monthlyUsd == 0 && isArabic) uiFont else fonts.mono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    textDirection = if (tier.monthlyUsd == 0 && isArabic) TextDirection.Rtl else TextDirection.Ltr
                                ),
                                color = soft.inkSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (idx < SubscriptionPlan.entries.lastIndex) {
                        SettingsInsetDivider()
                    }
                }
            }
        }

        Text(
            text = if (isArabic) {
                "جميع الباقات متاحة للمعاينة المحلية دون أي خصم أو فوترة فعلية."
            } else {
                "Local preview only — switching plans involves zero billing or charges."
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontSize = 12.sp,
                letterSpacing = 0.sp
            ),
            color = soft.inkMuted,
            modifier = Modifier.padding(horizontal = 6.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))
    }
}

// ============================================================================
// 5C) PLAN DETAIL PAGE — Complete written overview, perks, & quotas
// ============================================================================
@Composable
internal fun PlanDetailSubPage(
    plan: SubscriptionPlan,
    isActive: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    onSelectPlan: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val title = planDisplayName(plan, isArabic)
    val overviewParagraph = planLongDescription(plan, isArabic)
    val features = planDetailedFeatures(plan, isArabic)
    val idealFor = planIdealAudience(plan, isArabic)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .testTag("plan_detail_page_${plan.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Dual-tone hero summary card
        SoftPremiumDualCard(
            outerCorner = 26.dp,
            innerCorner = 21.dp,
            topPadding = PaddingValues(20.dp),
            bottomPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            topContent = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SoftPremiumIconWell(size = 44.dp, cornerRadius = 14.dp, highlighted = true) {
                        Icon(
                            imageVector = Icons.Outlined.WorkspacePremium,
                            contentDescription = null,
                            tint = soft.primaryInk,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    SoftPremiumPill(
                        text = when {
                            isActive && isArabic -> "خطتك الحالية"
                            isActive -> "Current plan"
                            plan == SubscriptionPlan.STUDENT -> "EDU"
                            plan == SubscriptionPlan.PRO && isArabic -> "الأكثر اختياراً"
                            plan == SubscriptionPlan.PRO -> "Most popular"
                            isArabic -> "معاينة محلية"
                            else -> "Local preview"
                        },
                        fontFamily = uiFont,
                        selected = isActive || plan == SubscriptionPlan.PRO,
                        fontSize = 11.sp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isArabic) "خطة $title" else "$title Plan",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 23.sp,
                            letterSpacing = 0.sp
                        ),
                        color = soft.inkPrimary
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$${plan.monthlyUsd}",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = if (isArabic) "/ شهرياً" else "/ month",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 13.sp
                                ),
                                color = soft.inkMuted,
                                modifier = Modifier.padding(bottom = 5.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Text(
                    text = overviewParagraph,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = uiFont,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkSecondary
                )
            },
            bottomContent = {
                SoftPremiumPrimaryButton(
                    onClick = onSelectPlan,
                    enabled = !isActive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("activate_plan_${plan.name.lowercase()}"),
                    height = 48.dp
                ) {
                    Text(
                        text = when {
                            isActive && isArabic -> "✓ هذه خطتك الحالية"
                            isActive -> "✓ Currently active"
                            plan.monthlyUsd == 0 && isArabic -> "تفعيل الخطة المجانية"
                            plan.monthlyUsd == 0 -> "Switch to Free"
                            isArabic -> "اشترك في $title"
                            else -> "Subscribe to $title"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            letterSpacing = 0.sp
                        ),
                        color = if (isActive) soft.inkMuted else soft.primaryInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )

        // Full written benefits & features list
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "المزايا الكاملة" else "What's included",
                uiFont = uiFont
            )
            SettingsGroupedCard {
                features.forEachIndexed { idx, (head, detail) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(soft.iconWell),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = soft.inkPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = head,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.inkPrimary
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = 12.5.sp,
                                    lineHeight = 19.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = soft.inkMuted
                            )
                        }
                    }
                    if (idx < features.lastIndex) {
                        SoftPremiumDivider(insetStart = 50.dp)
                    }
                }
            }
        }

        // Daily quota breakdown table card
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupLabel(
                text = if (isArabic) "الحصص اليومية" else "Daily limits",
                uiFont = uiFont
            )
            val quotaRows = listOf(
                (if (isArabic) "الرسائل اليومية" else "Daily messages") to "${plan.dailyMessages}",
                (if (isArabic) "الأوراق والأبحاث العلمية" else "Research & science papers") to "${plan.dailyResearch}",
                (if (isArabic) "جلسات وكيل البرمجة" else "Dev agent builds") to "${plan.dailyDevBuilds}",
                (if (isArabic) "دقائق المحادثة الصوتية" else "Voice conversation") to "${plan.dailyVoiceMinutes} min",
                (if (isArabic) "معاينات وإنشاء الصور" else "Image previews") to "${plan.dailyImages}"
            )
            SettingsGroupedCard {
                quotaRows.forEachIndexed { idx, (label, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontSize = 13.8.sp,
                                letterSpacing = 0.sp
                            ),
                            color = soft.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = fonts.mono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = soft.inkPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (idx < quotaRows.lastIndex) {
                        SoftPremiumDivider(insetStart = 16.dp)
                    }
                }
            }
        }

        // Ideal for note card
        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isArabic) "مناسبة لـ" else "Best suited for",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkPrimary
            )
            Text(
                text = idealFor,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkSecondary
            )
            SoftPremiumDashedDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = if (isArabic) {
                    "وضع المعاينة المحلية: لا يتم طلب بطاقة دفع ولا يُخصم أي مبلغ عند تبديل الباقة."
                } else {
                    "Local preview mode: no payment card is required and no real charges occur."
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkMuted
            )
        }

        Spacer(modifier = Modifier.height(22.dp))
    }
}

private fun planShortTagline(plan: SubscriptionPlan, isArabic: Boolean): String = when (plan) {
    SubscriptionPlan.FREE -> if (isArabic) "للتجربة والاستخدام اليومي الخفيف" else "Essential daily chat & search"
    SubscriptionPlan.STUDENT -> if (isArabic) "مخصصة للطلبة والأبحاث الجامعية" else "Built for study & science papers"
    SubscriptionPlan.MEDIUM -> if (isArabic) "توازن ممتاز للكتابة والعمل اليومي" else "Balanced power for daily work"
    SubscriptionPlan.PRO -> if (isArabic) "للمطورين والأعمال والبحث المكثّف" else "For developers, business & deep work"
    SubscriptionPlan.MAX -> if (isArabic) "أقصى سعة للفرق والمشاريع الضخمة" else "Maximum limits for heavy workflows"
}

private fun planLongDescription(plan: SubscriptionPlan, isArabic: Boolean): String = when (plan) {
    SubscriptionPlan.FREE -> if (isArabic) {
        "بداية هادئة ومجانية تتيح لك تجربة المحادثات اليومية، والبحث المعرفي السريع، ووضع الشبح، والملفات المحلية دون أي التزام."
    } else {
        "A calm, free starting tier for everyday conversations, quick knowledge lookups, ghost chats, and local file viewing with zero commitment."
    }
    SubscriptionPlan.STUDENT -> if (isArabic) {
        "مصمّمة خصيصاً للطلبة والباحثين؛ توسّع حصة الأوراق العلمية والملخصات الدراسية ودقائق الصوت لتسهيل المذاكرة وتنظيم المراجع."
    } else {
        "Tailored for students and learners with generous science paper lookups, editable study notes, and extended voice practice at an academic price."
    }
    SubscriptionPlan.MEDIUM -> if (isArabic) {
        "خيار عملي لمن يعتمد على التطبيق يومياً في صياغة النصوص، وتحليل الأسواق، ومقارنة عروض التسوق، وبناء مشاريع برمجية صغيرة."
    } else {
        "A smooth step up for daily writers, shoppers, and makers who want higher message caps, live market charts, and regular coding sessions."
    }
    SubscriptionPlan.PRO -> if (isArabic) {
        "الخطة المتكاملة للمحترفين والمطورين وروّاد الأعمال. تمنحك أولوية في الاستجابة، وحدوداً واسعة لوكيل البرمجة وتصدير ملفات ZIP، وتحليل الأسهم والمخططات المباشرة، وأدوات إدارة المتجر الإلكتروني."
    } else {
        "The flagship workspace for professionals, developers, and founders. Unlocks deep research volume, extended Dev Agent builds with ZIP exports, live market intelligence, and full e-commerce seller tools."
    }
    SubscriptionPlan.MAX -> if (isArabic) {
        "مصمّمة للاستخدام الكثيف طوال اليوم دون قلق من الحدود؛ مثالية للفرق الإبداعية، والمبرمجين بدوام كامل، والباحثين المتقدمين."
    } else {
        "Built for uninterrupted all-day throughput—ideal for full-time engineers, researchers, and creative studios running high-volume sessions."
    }
}

private fun planDetailedFeatures(plan: SubscriptionPlan, isArabic: Boolean): List<Pair<String, String>> = when (plan) {
    SubscriptionPlan.FREE -> if (isArabic) listOf(
        "محادثات يومية منظمة" to "حتى ${plan.dailyMessages} رسالة يومياً مع دعم كامل للغة العربية والإنجليزية وتنسيق Markdown.",
        "بطاقات المعرفة والبحث" to "استعراض معلومات الشخصيات والأماكن والمطاعم والفنادق بشكل فوري.",
        "الخصوصية المحلية" to "وضع الشبح المؤقت وحفظ المحادثات على جهازك مع إمكانية التصدير."
    ) else listOf(
        "Clean daily chat" to "Up to ${plan.dailyMessages} messages per day with bilingual Arabic & English Markdown formatting.",
        "Knowledge panels" to "Instant structured cards for famous people, places, restaurants, and hotels.",
        "Local-first privacy" to "Ghost chat mode, on-device storage, and one-tap conversation export."
    )
    SubscriptionPlan.STUDENT -> if (isArabic) listOf(
        "أوراق علمية موسّعة" to "حتى ${plan.dailyResearch} ورقة علمية يومياً مع نقاط تفاعلية ومصادر ويكيبيديا.",
        "محرر أوراق ومذكرات" to "تحويل أي رد إلى ورقة قراءة قابلة للتعديل والاستماع الصوتي.",
        "خصم تعليمي دائم" to "سعر مخفّض مخصص للطلبة والمعلمين مع ${plan.dailyVoiceMinutes} دقيقة صوت يومياً.",
        "مشاريع برمجية دراسية" to "حتى ${plan.dailyDevBuilds} جلسات بناء كود يومياً وتنزيل الملفات بصيغة ZIP."
    ) else listOf(
        "Expanded science papers" to "Up to ${plan.dailyResearch} interactive research cards per day with live source citations.",
        "Editable study papers" to "Turn any answer into a clean reading paper with highlights and audio playback.",
        "Academic pricing" to "Discounted monthly rate with ${plan.dailyVoiceMinutes} daily voice minutes.",
        "Coursework coding" to "Up to ${plan.dailyDevBuilds} Dev Agent builds daily with full ZIP downloads."
    )
    SubscriptionPlan.MEDIUM -> if (isArabic) listOf(
        "حدود مريحة للعمل اليومي" to "${plan.dailyMessages} رسالة و${plan.dailyResearch} بحثاً يومياً دون انقطاع.",
        "مخططات السوق المباشرة" to "متابعة الأسهم الأمريكية والسعودية والإماراتية والمصرية والعملات الرقمية.",
        "رفع ملفات وصور متعددة" to "إرفاق صور متعددة وملفات ZIP وPDF ونصوص وكود مباشرة في المحادثة.",
        "تخصيص كامل للواجهة" to "6 مظاهر احترافية وخطوط عربية وإنجليزية متعددة."
    ) else listOf(
        "Comfortable daily volume" to "${plan.dailyMessages} messages and ${plan.dailyResearch} research papers every day.",
        "Live market charts" to "Seamless inline charts with timeframe filters and buy/hold guidance.",
        "Multi-file & photo uploads" to "Attach multiple photos, ZIP archives, PDFs, text, and source code files.",
        "Full visual customization" to "All 6 themes plus curated English and Arabic typography presets."
    )
    SubscriptionPlan.PRO -> if (isArabic) listOf(
        "وكيل البرمجة المتقدم" to "حتى ${plan.dailyDevBuilds} جلسات بناء وتعديل كود يومياً مع عارض ملفات كامل وتصدير ZIP.",
        "أبحاث وتحليلات مكثّفة" to "${plan.dailyResearch} ورقة بحثية يومياً مع شريط التفكير العميق القابل للطي.",
        "استوديو التجارة الإلكترونية" to "مقارنة العروض، روابط المتاجر المباشرة، وإنشاء قوائم منتجات الدروبشيبينغ وتصدير JSON.",
        "محادثة صوتية ممتدة" to "${plan.dailyVoiceMinutes} دقيقة يومياً بـ 9 لغات مع دعم أصوات الجهاز TTS.",
        "إنشاء ومعاينة الصور" to "حتى ${plan.dailyImages} معاينة صورة يومياً مع حفظ عالي الجودة بصيغة PNG.",
        "دمج ونقل المحادثات" to "دمج محادثات متعددة أو تصديرها بسهولة بصيغة Markdown."
    ) else listOf(
        "Advanced Dev Agent" to "Up to ${plan.dailyDevBuilds} builds daily with full-screen code viewer, inline editing, and ZIP export.",
        "Deep research capacity" to "${plan.dailyResearch} daily science and market analyses with collapsible thinking notes.",
        "Commerce & seller studio" to "Multi-store offer comparisons, direct retailer links, and dropshipping JSON exports.",
        "Extended voice studio" to "${plan.dailyVoiceMinutes} daily voice minutes across 9 languages and installed TTS voices.",
        "High-volume image previews" to "Up to ${plan.dailyImages} daily previews with one-tap PNG saving.",
        "Thread merge & handoff" to "Merge multiple chats together or export clean transcripts in Markdown."
    )
    SubscriptionPlan.MAX -> if (isArabic) listOf(
        "سعة شبه مفتوحة" to "حتى ${plan.dailyMessages} رسالة و${plan.dailyResearch} بحثاً يومياً لأكبر أحجام العمل.",
        "إنتاجية برمجية قصوى" to "${plan.dailyDevBuilds} جلسة تطوير يومياً للمشاريع المتعددة والمعقدة.",
        "صوت وصور بلا قيود عملية" to "${plan.dailyVoiceMinutes} دقيقة صوت و${plan.dailyImages} معاينة صورة يومياً.",
        "كل مزايا Pro وأدوات الموصّلات" to "تفعيل جميع الموصّلات وإدارة المتجر وأمان الوالدين الكامل."
    ) else listOf(
        "Near-unlimited throughput" to "Up to ${plan.dailyMessages} messages and ${plan.dailyResearch} research queries every day.",
        "Heavy engineering quota" to "${plan.dailyDevBuilds} daily Dev Agent builds for multi-repo workflows.",
        "Abundant voice & imagery" to "${plan.dailyVoiceMinutes} voice minutes and ${plan.dailyImages} image previews daily.",
        "Every Pro feature included" to "All connectors, seller tools, thread merging, and parental safety controls."
    )
}

private fun planIdealAudience(plan: SubscriptionPlan, isArabic: Boolean): String = when (plan) {
    SubscriptionPlan.FREE -> if (isArabic) "المستخدمين الجدد والأسئلة السريعة والملاحظات اليومية القصيرة." else "New users, quick questions, and light everyday note-taking."
    SubscriptionPlan.STUDENT -> if (isArabic) "طلبة الجامعات والمدارس والباحثين عن ملخصات وأوراق علمية منظمة." else "University and high-school students preparing study notes and papers."
    SubscriptionPlan.MEDIUM -> if (isArabic) "الكتّاب وصنّاع المحتوى والاستخدام الشخصي المنتظم." else "Writers, creators, and regular personal productivity."
    SubscriptionPlan.PRO -> if (isArabic) "المطورين، محللي الأعمال، وأصحاب المتاجر الإلكترونية الباحثين عن أداة متكاملة." else "Software developers, analysts, and online store owners."
    SubscriptionPlan.MAX -> if (isArabic) "الفرق النشطة، الباحثين المتقدمين، والمستخدمين ذوي الجلسات الطويلة يومياً." else "Power users, researchers, and heavy all-day production workloads."
}

@Composable
private fun QuotaBentoCard(
    icon: ImageVector,
    tint: Color,
    label: String,
    used: Int,
    limit: Int,
    uiFont: FontFamily,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val ratio = (used.toFloat() / limit.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.cardShadow
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftPremiumIconWell(size = 36.dp, cornerRadius = 11.dp) {
                Icon(icon, contentDescription = null, tint = soft.inkPrimary, modifier = Modifier.size(17.dp))
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "$used / $limit",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = fonts.mono,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                letterSpacing = 0.sp
            ),
            color = soft.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        LinearProgressIndicator(
            progress = { ratio },
            color = soft.primaryBg,
            trackColor = soft.subtleFill,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
        )
    }
}

@Composable
private fun PlanBullet(text: String, ink: Color, accent: Color, isCurrent: Boolean) {
    val fonts = DuneTheme.fonts
    val colors = DuneTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = if (isCurrent) accent.copy(alpha = 0.9f) else ink,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fonts.mono,
                fontSize = 11.sp,
                textDirection = TextDirection.Ltr
            ),
            color = ink,
            maxLines = 1,
            softWrap = false
        )
    }
}

// ============================================================================
// 6) PERMISSIONS — Individual rounded status cards + privacy shield banner
// ============================================================================
@Composable
internal fun PermissionsSubPage(
    hasMic: Boolean,
    hasNotif: Boolean,
    isArabic: Boolean,
    uiFont: FontFamily,
    onRequestMic: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val colors = DuneTheme.colors
    val activeAccent = if (colors.isDark) MomentumGreen else MomentumGreenDark
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Privacy summary banner card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(activeAccent.copy(alpha = if (colors.isDark) 0.13f else 0.1f))
                .border(0.8.dp, activeAccent.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(activeAccent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.GppGood, contentDescription = null, tint = activeAccent, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "أذونات بأقل حد ممكن" else "Least-privilege design",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = colors.headingInk
                )
                Text(
                    text = if (isArabic) "لا نطلب صلاحية الوصول لملفات جهازك؛ نستخدم منتقي الصور وSAF فقط." else "Zero broad storage permissions — uses Android Photo Picker & SAF.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        lineHeight = 16.sp,
                        letterSpacing = 0.sp
                    ),
                    color = colors.muted
                )
            }
        }

        PermissionCard(
            icon = Icons.Outlined.MicNone,
            title = if (isArabic) "الميكروفون" else "Microphone",
            subtitle = if (isArabic) "للوضع الصوتي والإملاء الفوري" else "Used for Voice mode & inline dictation",
            granted = hasMic,
            actionLabel = if (hasMic) (if (isArabic) "إدارة" else "Manage") else (if (isArabic) "سماح" else "Allow"),
            isPrimaryAction = !hasMic,
            onAction = { if (hasMic) onOpenAppSettings() else onRequestMic() },
            uiFont = uiFont,
            cardBg = cardBg,
            cardBorder = cardBorder,
            activeAccent = activeAccent
        )
        PermissionCard(
            icon = Icons.Outlined.Public,
            title = if (isArabic) "الإنترنت" else "Internet",
            subtitle = if (isArabic) "للأبحاث العلمية وأسعار الأسواق المباشرة" else "Live Wikipedia lookup & Yahoo Finance charts",
            granted = true,
            actionLabel = if (isArabic) "مفعّل" else "Active",
            isPrimaryAction = false,
            onAction = onOpenAppSettings,
            uiFont = uiFont,
            cardBg = cardBg,
            cardBorder = cardBorder,
            activeAccent = activeAccent
        )
        PermissionCard(
            icon = Icons.Outlined.PhotoLibrary,
            title = if (isArabic) "منتقي الصور" else "Android Photo Picker",
            subtitle = if (isArabic) "يشارك فقط الصور التي تختارها بنفسك" else "Shares only the exact image you pick",
            granted = true,
            actionLabel = if (isArabic) "آمن" else "Zero-perm",
            isPrimaryAction = false,
            onAction = {},
            uiFont = uiFont,
            cardBg = cardBg,
            cardBorder = cardBorder,
            activeAccent = activeAccent
        )
        PermissionCard(
            icon = Icons.Outlined.NotificationsNone,
            title = if (isArabic) "الإشعارات" else "Notifications",
            subtitle = if (isArabic) "تنبيهات اختيارية من إعدادات النظام" else "Optional system notification control",
            granted = hasNotif,
            actionLabel = if (isArabic) "النظام" else "System",
            isPrimaryAction = false,
            onAction = onOpenAppSettings,
            uiFont = uiFont,
            cardBg = cardBg,
            cardBorder = cardBorder,
            activeAccent = activeAccent
        )

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    isPrimaryAction: Boolean,
    onAction: () -> Unit,
    uiFont: FontFamily,
    cardBg: Color,
    cardBorder: Color,
    activeAccent: Color
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.cardShadow
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        SoftPremiumIconWell(
            size = 42.dp,
            cornerRadius = 13.dp,
            highlighted = granted
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (granted) soft.primaryInk else soft.inkPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (granted) soft.inkPrimary else soft.inkMuted.copy(alpha = 0.45f))
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = uiFont,
                    fontSize = 11.8.sp,
                    letterSpacing = 0.sp
                ),
                color = soft.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        SoftPremiumPill(
            text = actionLabel,
            fontFamily = uiFont,
            selected = isPrimaryAction,
            fontSize = 11.5.sp,
            horizontalPadding = 14.dp,
            verticalPadding = 8.dp,
            onClick = onAction
        )
    }
}

// ============================================================================
// 7) ADS CONTROLS — Spacious calm toggle cards
// ============================================================================
@Composable
internal fun AdsSubPage(
    preferences: DunePreferences,
    isArabic: Boolean,
    uiFont: FontFamily,
    onUpdateAds: (AdsPreferences) -> Unit
) {
    val colors = DuneTheme.colors
    val activeAccent = if (colors.isDark) MomentumGreen else MomentumGreenDark
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val soft = rememberSoftPremiumTokens()
        val private = !preferences.ads.personalizedAds
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 26.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = soft.cardShadow
                )
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SoftPremiumIconWell(
                size = 44.dp,
                cornerRadius = 14.dp,
                highlighted = private
            ) {
                Icon(
                    Icons.Outlined.PrivacyTip,
                    contentDescription = null,
                    tint = if (private) soft.primaryInk else soft.inkPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (private) {
                        if (isArabic) "التتبّع الإعلاني متوقف" else "Ad personalization off"
                    } else {
                        if (isArabic) "التخصيص الإعلاني مفعّل" else "Ad personalization on"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkPrimary
                )
                Text(
                    text = if (isArabic) "تحكّم كامل فيما يظهر داخل نتائج التسوق." else "You stay in full control of shopping promotions.",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont, letterSpacing = 0.sp),
                    color = soft.inkMuted
                )
            }
        }

        AdsToggleCard(
            icon = Icons.Outlined.Campaign,
            tint = Color(0xFF60A5FA),
            title = if (isArabic) "إعلانات مخصّصة" else "Personalized ads",
            subtitle = if (isArabic) "مغلق افتراضياً — يمنع بناء ملف اهتمامات إعلاني من محادثاتك." else "Off by default — prevents ad profiling from your sessions.",
            checked = preferences.ads.personalizedAds,
            onCheckedChange = { onUpdateAds(preferences.ads.copy(personalizedAds = it)) },
            uiFont = uiFont,
            tag = "settings_personalized_ads_switch",
            cardBg = cardBg,
            cardBorder = cardBorder
        )

        AdsToggleCard(
            icon = Icons.Outlined.ShoppingBag,
            tint = colors.accentSand,
            title = if (isArabic) "عروض المتاجر المروّجة" else "Sponsored shopping offers",
            subtitle = if (isArabic) "إظهار عروض المتاجر الشريكة المميّزة بوضوح عند البحث عن منتجات." else "Show clearly labeled store offers inside shopping lookups.",
            checked = preferences.ads.sponsoredOffers,
            onCheckedChange = { onUpdateAds(preferences.ads.copy(sponsoredOffers = it)) },
            uiFont = uiFont,
            tag = "settings_sponsored_offers_switch",
            cardBg = cardBg,
            cardBorder = cardBorder
        )
    }
}

@Composable
private fun AdsToggleCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    uiFont: FontFamily,
    tag: String,
    cardBg: Color,
    cardBorder: Color
) {
    val soft = rememberSoftPremiumTokens()
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 24.dp,
                backgroundColor = soft.cardSurface,
                elevation = soft.cardShadow
            )
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        SoftPremiumIconWell(size = 42.dp, cornerRadius = 13.dp) {
            Icon(icon, contentDescription = null, tint = soft.inkPrimary, modifier = Modifier.size(20.dp))
        }
        Box(modifier = Modifier.weight(1f)) {
            SettingsToggleItem(
                title = title,
                subtitle = subtitle,
                checked = checked,
                onCheckedChange = onCheckedChange,
                uiFont = uiFont,
                tag = tag
            )
        }
    }
}

// ============================================================================
// 8) ABOUT DUNE — Brand medallion hero card + Nmakes signature footer
// ============================================================================
@Composable
internal fun AboutSubPage(
    isArabic: Boolean,
    uiFont: FontFamily,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val colors = DuneTheme.colors
    val fonts = DuneTheme.fonts
    val cardBg = if (colors.isDark) colors.surface else colors.surfaceLow
    val cardBorder = colors.inputBorder.copy(alpha = if (colors.isDark) 0.28f else 0.42f)
    val sandBg = colorResource(id = R.color.dune_sand)
    val sandInk = Color(0xFF35281B)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val softAbout = rememberSoftPremiumTokens()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = softAbout,
                    cornerRadius = 30.dp,
                    backgroundColor = softAbout.cardSurface,
                    elevation = softAbout.cardShadow
                )
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Matching warm sand medallion with geometric camel logo
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(sandBg),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_camel_logo),
                    contentDescription = "Dune logo",
                    colorFilter = ColorFilter.tint(sandInk),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 62.dp, height = 46.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Dune",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    ),
                    color = colors.headingInk
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceHigh)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontWeight = FontWeight.SemiBold,
                                textDirection = TextDirection.Ltr
                            ),
                            color = colors.muted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Text(
                text = if (isArabic) {
                    "مساحة عمل ذكية محلية أولاً: محادثات، أوراق علمية مباشرة، رسوم بيانية للأسواق، ووكيل برمجة مع تصدير آمن."
                } else {
                    "Local-first intelligent workspace with live science papers, market charts, Dev IDE & secure SAF exports."
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    lineHeight = 20.sp,
                    letterSpacing = 0.sp
                ),
                color = colors.muted,
                textAlign = TextAlign.Center
            )

            // Source pills
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Wikipedia", "Yahoo Finance", "SAF").forEach { src ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surfaceHigh)
                                .border(0.5.dp, cardBorder, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = src,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = fonts.mono,
                                    fontSize = 10.sp,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = colors.bodyInk,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        SettingsGroupedCard {
            SettingsNavRow(
                icon = Icons.Outlined.Description,
                title = if (isArabic) "شروط الخدمة" else "Terms of Service",
                uiFont = uiFont,
                onClick = onOpenTerms
            )
            SettingsInsetDivider()
            SettingsNavRow(
                icon = Icons.Outlined.PrivacyTip,
                title = if (isArabic) "سياسة الخصوصية" else "Privacy Policy",
                uiFont = uiFont,
                onClick = onOpenPrivacy
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Nmakes signature mark
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_nmakes_logo),
                    contentDescription = "Nmakes logo",
                    colorFilter = ColorFilter.tint(colors.muted),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 18.dp, height = 19.dp)
                )
                Text(
                    text = "Nmakes",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        letterSpacing = (-0.1).sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = colors.muted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
