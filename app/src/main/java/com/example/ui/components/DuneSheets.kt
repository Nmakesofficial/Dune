package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArtifactCategory
import com.example.model.DunePreferences
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.DuneTheme

private data class FileUploadOption(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val subtitleEn: String,
    val subtitleAr: String,
    val badge: String,
    val icon: ImageVector,
    val mimeTypes: Array<String>
)

private val FileUploadOptions = listOf(
    FileUploadOption(
        id = "all",
        titleEn = "All files",
        titleAr = "جميع الملفات",
        subtitleEn = "Browse any file from device storage",
        subtitleAr = "اختر أي ملف من وحدة التخزين",
        badge = "ANY",
        icon = Icons.Outlined.AttachFile,
        mimeTypes = arrayOf("*/*")
    ),
    FileUploadOption(
        id = "zip",
        titleEn = "ZIP & archives",
        titleAr = "ملفات ZIP ومضغوطة",
        subtitleEn = ".zip, .gz, .rar, .7z project bundles",
        subtitleAr = "مشاريع مضغوطة zip و gz و rar",
        badge = "ZIP",
        icon = Icons.Outlined.FolderZip,
        mimeTypes = arrayOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/gzip",
            "application/x-7z-compressed",
            "application/x-rar-compressed",
            "application/octet-stream"
        )
    ),
    FileUploadOption(
        id = "text",
        titleEn = "Text & Markdown",
        titleAr = "ملفات نصية و Markdown",
        subtitleEn = ".txt, .md, .csv notes and logs",
        subtitleAr = "ملاحظات وسجلات txt و md و csv",
        badge = "TXT",
        icon = Icons.Outlined.Description,
        mimeTypes = arrayOf("text/plain", "text/markdown", "text/csv")
    ),
    FileUploadOption(
        id = "docs",
        titleEn = "Documents & PDF",
        titleAr = "المستندات و PDF",
        subtitleEn = ".pdf, .doc, .docx papers & reports",
        subtitleAr = "ملفات pdf و word والتقارير",
        badge = "PDF",
        icon = Icons.Outlined.PictureAsPdf,
        mimeTypes = arrayOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
    ),
    FileUploadOption(
        id = "code",
        titleEn = "Code & JSON",
        titleAr = "أكواد و JSON",
        subtitleEn = ".kt, .py, .js, .ts, .html, .json",
        subtitleAr = "ملفات برمجية و html و json",
        badge = "CODE",
        icon = Icons.Outlined.Code,
        mimeTypes = arrayOf(
            "application/json",
            "text/html",
            "text/javascript",
            "application/javascript",
            "text/css",
            "text/xml",
            "text/*"
        )
    )
)

private val SheetBalancedLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

@Composable
fun AttachmentSheetContent(
    onPickPhotos: () -> Unit,
    onPickFiles: (Array<String>) -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val noFontPad = PlatformTextStyle(includeFontPadding = false)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = if (isRtl) "إرفاق صور وملفات" else "Add photos & files",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = uiFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isRtl) 20.sp else 21.sp,
                    lineHeight = 26.sp,
                    letterSpacing = if (isRtl) 0.sp else (-0.3).sp,
                    platformStyle = noFontPad,
                    lineHeightStyle = SheetBalancedLineHeightStyle
                ),
                color = soft.inkPrimary
            )
            Text(
                text = if (isRtl) {
                    "يمكنك تحديد عدة صور أو ملفات في نفس الوقت"
                } else {
                    "Select one or multiple photos and files at once"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = uiFont,
                    fontSize = if (isRtl) 12.2.sp else 12.8.sp,
                    lineHeight = 17.sp,
                    platformStyle = noFontPad,
                    lineHeightStyle = SheetBalancedLineHeightStyle
                ),
                color = soft.inkMuted
            )
        }

        // Primary highlighted multi-photo picker row
        SoftPremiumSmallCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .testTag("pick_photo_option"),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            onClick = onPickPhotos
        ) {
            SoftPremiumIconWell(size = 42.dp, cornerRadius = 13.dp, highlighted = true) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = soft.primaryInk,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (isRtl) "الصور والمعرض" else "Photos & gallery",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (isRtl) 14.5.sp else 15.2.sp,
                        lineHeight = 19.sp,
                        platformStyle = noFontPad,
                        lineHeightStyle = SheetBalancedLineHeightStyle
                    ),
                    color = soft.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isRtl) "رفع صورة واحدة أو عدة صور بدون إطار" else "Upload up to 8 images side-by-side",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = uiFont,
                        fontSize = if (isRtl) 11.8.sp else 12.4.sp,
                        lineHeight = 16.sp,
                        platformStyle = noFontPad,
                        lineHeightStyle = SheetBalancedLineHeightStyle
                    ),
                    color = soft.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = soft.inkMuted,
                modifier = Modifier.size(19.dp)
            )
        }

        Text(
            text = if (isRtl) "رفع الملفات" else "Upload files",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                platformStyle = noFontPad,
                lineHeightStyle = SheetBalancedLineHeightStyle
            ),
            color = soft.inkMuted,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )

        SoftPremiumCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            FileUploadOptions.forEachIndexed { index, option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                        .clickable(role = Role.Button) { onPickFiles(option.mimeTypes) }
                        .padding(horizontal = 16.dp)
                        .testTag("upload_file_option_${option.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    SoftPremiumIconWell(size = 38.dp, cornerRadius = 12.dp) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isRtl) option.titleAr else option.titleEn,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (isRtl) 14.sp else 14.6.sp,
                                lineHeight = 18.sp,
                                platformStyle = noFontPad,
                                lineHeightStyle = SheetBalancedLineHeightStyle
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isRtl) option.subtitleAr else option.subtitleEn,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = uiFont,
                                fontSize = if (isRtl) 11.5.sp else 12.sp,
                                lineHeight = 15.sp,
                                platformStyle = noFontPad,
                                lineHeightStyle = SheetBalancedLineHeightStyle
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SoftPremiumPill(
                        text = option.badge,
                        fontFamily = InterFontFamily,
                        fontSize = 10.sp,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp,
                        textDirection = TextDirection.Ltr
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = soft.inkMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (index < FileUploadOptions.lastIndex) {
                    SoftPremiumDivider(insetStart = 67.dp)
                }
            }
        }
    }
}

@Composable
fun SettingsSheetContent(
    isGhostMode: Boolean,
    preferences: DunePreferences,
    onOpenVoiceMode: () -> Unit,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    onLanguageChanged: (AppLanguage) -> Unit,
    onToggleGhostMode: () -> Unit,
    onAutoReadChanged: (Boolean) -> Unit,
    onAutoSendChanged: (Boolean) -> Unit
) {
    val colors = DuneTheme.colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.quick_settings_title),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 21.sp
            ),
            color = colors.headingInk
        )

        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.inputBg)
                .clickable(role = Role.Button, onClick = onOpenVoiceMode)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("sheet_voice_mode_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.sendEnabledBg),
                contentAlignment = Alignment.Center
            ) {
                VoiceWaveIcon(
                    tint = colors.sendEnabledInk,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.open_voice_mode_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont),
                    color = colors.headingInk
                )
                Text(
                    text = stringResource(R.string.open_voice_mode_subtitle),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                    color = colors.muted
                )
            }
        }

        // Appearance selector
        Text(
            text = stringResource(R.string.theme_section_title),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        ThemeModeSelectorRow(
            selectedMode = preferences.themeMode,
            onSelect = onThemeModeChanged
        )

        // Language selector (English / العربية)
        Text(
            text = stringResource(R.string.language_section_title),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        LanguageSelectorRow(
            selectedLanguage = preferences.language,
            onSelect = onLanguageChanged
        )

        HorizontalDivider(
            color = colors.inputBorder.copy(alpha = 0.35f),
            modifier = Modifier.padding(vertical = 2.dp)
        )

        PreferenceToggleRow(
            label = stringResource(R.string.ghost_mode_toggle_label),
            checked = isGhostMode,
            onCheckedChange = { onToggleGhostMode() },
            tag = "sheet_ghost_switch"
        )
        PreferenceToggleRow(
            label = stringResource(R.string.pref_auto_read),
            checked = preferences.autoReadVoiceReplies,
            onCheckedChange = onAutoReadChanged,
            tag = "sheet_auto_read_switch"
        )
        PreferenceToggleRow(
            label = stringResource(R.string.pref_auto_send),
            checked = preferences.autoSendDictation,
            onCheckedChange = onAutoSendChanged,
            tag = "sheet_auto_send_switch"
        )

        // Honest preview mode notice
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.inputBg)
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.accentSand,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(17.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.preview_mode_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                    color = colors.headingInk
                )
                Text(
                    text = stringResource(R.string.preview_mode_body),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = colors.muted
                )
            }
        }
    }
}

@Composable
fun AccountSheetContent(
    sessionCount: Int,
    onClearAllSessions: () -> Unit
) {
    val colors = DuneTheme.colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val statsLabel = if (sessionCount == 1) {
        stringResource(R.string.account_session_stats_one)
    } else {
        stringResource(R.string.account_session_stats_many, sessionCount)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stringResource(R.string.account_title),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = uiFont,
                fontWeight = FontWeight.Medium,
                fontSize = 21.sp
            ),
            color = colors.headingInk
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.inputBg)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.accentSand.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                ThinAccountIcon(
                    tint = colors.primaryInk,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.account_guest_name),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont),
                    color = colors.headingInk
                )
                Text(
                    text = stringResource(R.string.account_guest_status),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                    color = colors.muted
                )
                Text(
                    text = statsLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                    color = colors.accentSand
                )
            }
        }

        Text(
            text = stringResource(R.string.account_privacy_body),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = uiFont,
                lineHeight = 20.sp
            ),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        if (sessionCount > 0) {
            TextButton(
                onClick = onClearAllSessions,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("account_clear_sessions_button")
            ) {
                Text(
                    text = stringResource(R.string.account_clear_all),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont),
                    color = colors.danger
                )
            }
        }
    }
}

private data class ArtifactMeta(
    val category: ArtifactCategory,
    val titleRes: Int,
    val descRes: Int,
    val promptRes: Int
)

private val ArtifactCatalog = listOf(
    ArtifactMeta(
        ArtifactCategory.OFFICE,
        R.string.artifact_office,
        R.string.artifact_office_desc,
        R.string.artifact_office_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.AUTOMATION,
        R.string.artifact_automation,
        R.string.artifact_automation_desc,
        R.string.artifact_automation_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.DESIGN_3D,
        R.string.artifact_3d_design,
        R.string.artifact_3d_design_desc,
        R.string.artifact_3d_design_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.LIBRARY,
        R.string.artifact_library,
        R.string.artifact_library_desc,
        R.string.artifact_library_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.FRAMEWORK,
        R.string.artifact_framework,
        R.string.artifact_framework_desc,
        R.string.artifact_framework_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.PROJECTS,
        R.string.artifact_projects,
        R.string.artifact_projects_desc,
        R.string.artifact_projects_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.CONNECTORS,
        R.string.artifact_connectors,
        R.string.artifact_connectors_desc,
        R.string.artifact_connectors_prompt
    ),
    ArtifactMeta(
        ArtifactCategory.MERGERS,
        R.string.artifact_mergers,
        R.string.artifact_mergers_desc,
        R.string.artifact_mergers_prompt
    )
)

@Composable
fun ArtifactsSheetContent(
    selectedCategory: ArtifactCategory?,
    onSelectCategory: (ArtifactCategory?) -> Unit,
    onStartPrompt: (String) -> Unit,
    recentOfficeDocuments: List<Pair<String, com.example.model.OfficeWorkspaceDocument>> = emptyList(),
    onCreateBlankOffice: (com.example.model.OfficeDocType) -> Unit = {},
    onSelectOfficeTemplate: (com.example.model.OfficeTemplatePreset) -> Unit = {},
    onOpenRecentOfficeDoc: (String) -> Unit = {}
) {
    val soft = rememberSoftPremiumTokens()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val noFontPad = PlatformTextStyle(includeFontPadding = false)

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
        label = "artifacts_sheet_content"
    ) { active ->
        if (active == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.artifacts_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isRtl) 20.sp else 21.5.sp,
                            lineHeight = 26.sp,
                            letterSpacing = if (isRtl) 0.sp else (-0.35).sp,
                            platformStyle = noFontPad,
                            lineHeightStyle = SheetBalancedLineHeightStyle
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.artifacts_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            fontSize = if (isRtl) 12.2.sp else 12.8.sp,
                            lineHeight = 17.sp,
                            platformStyle = noFontPad,
                            lineHeightStyle = SheetBalancedLineHeightStyle
                        ),
                        color = soft.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SoftPremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    ArtifactCatalog.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clickable(role = Role.Button) { onSelectCategory(item.category) }
                                .padding(horizontal = 16.dp)
                                .testTag("artifact_item_${item.category.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SoftPremiumIconWell(size = 40.dp, cornerRadius = 12.dp) {
                                ThinArtifactCategoryIcon(
                                    category = item.category,
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(18.5.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(item.titleRes),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (isRtl) 14.2.sp else 14.8.sp,
                                        lineHeight = 18.sp,
                                        platformStyle = noFontPad,
                                        lineHeightStyle = SheetBalancedLineHeightStyle
                                    ),
                                    color = soft.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(item.descRes),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = uiFont,
                                        fontSize = if (isRtl) 11.8.sp else 12.3.sp,
                                        lineHeight = 15.5.sp,
                                        platformStyle = noFontPad,
                                        lineHeightStyle = SheetBalancedLineHeightStyle
                                    ),
                                    color = soft.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = soft.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (idx < ArtifactCatalog.lastIndex) {
                            SoftPremiumDivider(insetStart = 70.dp)
                        }
                    }
                }
            }
        } else if (active == ArtifactCategory.OFFICE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("artifact_office_detail")
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 8.dp)
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .minimumInteractiveComponentSize()
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 21.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.smallShadow
                            )
                            .clickable(role = Role.Button) { onSelectCategory(null) }
                            .testTag("artifact_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.close),
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.artifact_office),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isRtl) 19.sp else 20.sp,
                            lineHeight = 24.sp,
                            platformStyle = noFontPad,
                            lineHeightStyle = SheetBalancedLineHeightStyle
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OfficeStudioHubSheetContent(
                    isArabic = isRtl,
                    recentDocuments = recentOfficeDocuments,
                    onCreateBlank = onCreateBlankOffice,
                    onSelectTemplate = onSelectOfficeTemplate,
                    onOpenRecentMessageDoc = onOpenRecentOfficeDoc,
                    showHeader = false
                )
            }
        } else {
            val meta = ArtifactCatalog.first { it.category == active }
            val title = stringResource(meta.titleRes)
            val prompt = stringResource(meta.promptRes)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .minimumInteractiveComponentSize()
                            .softPremiumSurface(
                                tokens = soft,
                                cornerRadius = 21.dp,
                                backgroundColor = soft.cardSurface,
                                elevation = soft.smallShadow
                            )
                            .clickable(role = Role.Button) { onSelectCategory(null) }
                            .testTag("artifact_back_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.close),
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (isRtl) 19.sp else 20.sp,
                            lineHeight = 24.sp,
                            platformStyle = noFontPad,
                            lineHeightStyle = SheetBalancedLineHeightStyle
                        ),
                        color = soft.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SoftPremiumDualCard(
                    outerCorner = 24.dp,
                    innerCorner = 19.dp,
                    topPadding = PaddingValues(18.dp),
                    bottomPadding = PaddingValues(12.dp),
                    topContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 138.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SoftPremiumIconWell(size = 42.dp, cornerRadius = 13.dp) {
                                ThinArtifactCategoryIcon(
                                    category = meta.category,
                                    tint = soft.inkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(meta.descRes),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = if (isRtl) 15.sp else 15.8.sp,
                                    lineHeight = 21.sp,
                                    platformStyle = noFontPad,
                                    lineHeightStyle = SheetBalancedLineHeightStyle
                                ),
                                color = soft.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.artifacts_empty_detail, title),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = uiFont,
                                    fontSize = if (isRtl) 12.6.sp else 13.2.sp,
                                    lineHeight = 19.5.sp,
                                    platformStyle = noFontPad,
                                    lineHeightStyle = SheetBalancedLineHeightStyle
                                ),
                                color = soft.inkMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    bottomContent = {
                        SoftPremiumPrimaryButton(
                            onClick = { onStartPrompt(prompt) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("artifact_draft_button"),
                            height = 48.dp,
                            cornerRadius = 999.dp
                        ) {
                            Text(
                                text = stringResource(R.string.artifacts_start_chat),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = uiFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = if (isRtl) 13.8.sp else 14.2.sp,
                                    lineHeight = 18.sp,
                                    platformStyle = noFontPad,
                                    lineHeightStyle = SheetBalancedLineHeightStyle
                                ),
                                color = soft.primaryInk,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ThemeModeSelectorRow(
    selectedMode: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily
    val options = listOf(
        Triple(AppThemeMode.DARK, R.string.theme_dark, Icons.Outlined.DarkMode),
        Triple(AppThemeMode.LIGHT, R.string.theme_light, Icons.Outlined.LightMode),
        Triple(AppThemeMode.SYSTEM, R.string.theme_system, Icons.Outlined.BrightnessAuto)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.inputBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (mode, labelRes, icon: ImageVector) ->
            val isSelected = mode == selectedMode
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (isSelected) colors.sendEnabledBg else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(mode) }
                    .testTag("theme_mode_${mode.name.lowercase()}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) colors.sendEnabledInk else colors.muted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                    color = if (isSelected) colors.sendEnabledInk else colors.bodyInk,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val options = listOf(
        Triple(AppLanguage.ENGLISH, R.string.language_english, InterFontFamily),
        Triple(AppLanguage.ARABIC, R.string.language_arabic, CairoFontFamily)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.inputBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (lang, labelRes, font) ->
            val isSelected = lang == selectedLanguage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (isSelected) colors.sendEnabledBg else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(lang) }
                    .testTag("language_${lang.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = font,
                        fontSize = 13.5.sp
                    ),
                    color = if (isSelected) colors.sendEnabledInk else colors.bodyInk,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun PreferenceToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    val colors = DuneTheme.colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val uiFont = if (isRtl) CairoFontFamily else InterFontFamily

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont),
            color = colors.bodyInk,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.accentSandOn,
                checkedTrackColor = colors.accentSand,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.controlFill,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
