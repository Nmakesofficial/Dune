package com.example.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.rememberSoftPremiumTokens
import com.example.ui.theme.DuneTheme
import com.example.ui.theme.MomentumGreen

/**
 * Compact AI Memory management sub-page inside Settings:
 * - Enable / pause compact memory
 * - Live storage meter (count / 40 items and KB / 12 KB)
 * - Add, edit, delete individual memories (projects, names, preferences, goals)
 * - Clear all memories with confirmation
 */
@Composable
fun MemorySettingsSubPage(
    memoryState: AiMemoryState,
    isArabic: Boolean,
    uiFont: FontFamily,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveMemory: (text: String, category: MemoryCategory, importance: Int, editingId: String?) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DuneTheme.colors
    val soft = rememberSoftPremiumTokens()
    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<AiMemoryItem?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val usedRatio = (memoryState.totalBytes.toFloat() / memoryState.maxBytes.toFloat()).coerceIn(0f, 1f)
    val usedKbLabel = remember(memoryState.totalBytes) {
        String.format("%.1f KB", memoryState.totalBytes / 1024f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("settings_memory_subpage"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Master toggle card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(soft.cardSurface)
                .border(0.6.dp, soft.hairline, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (isArabic) "ذاكرة الذكاء الاصطناعي" else "AI Memory",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.headingInk
                    )
                    Text(
                        text = if (isArabic) {
                            "يحفظ فقط التفاصيل المهمة مثل المشاريع والأسماء والتفضيلات ضمن حجم صغير."
                        } else {
                            "Saves only key details like projects, names, and preferences in a compact cap."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = uiFont,
                            lineHeight = 18.sp
                        ),
                        color = colors.muted
                    )
                }
                Switch(
                    checked = memoryState.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = MomentumGreen),
                    modifier = Modifier.testTag("memory_enabled_switch")
                )
            }

            HorizontalDivider(color = colors.inputBorder.copy(alpha = 0.4f))

            // Compact storage indicator
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isArabic) {
                            "${memoryState.items.size} / ${memoryState.maxItems} عناصر"
                        } else {
                            "${memoryState.items.size} / ${memoryState.maxItems} items"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont),
                        color = colors.headingInk
                    )
                    Text(
                        text = "$usedKbLabel / ${memoryState.maxBytes / 1024} KB",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = DuneTheme.fonts.latin),
                        color = colors.muted
                    )
                }
                LinearProgressIndicator(
                    progress = { usedRatio },
                    color = colors.headingInk,
                    trackColor = colors.inputBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
            }
        }

        // Actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("memory_add_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isArabic) "إضافة ذاكرة" else "Add memory",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont)
                )
            }
            if (memoryState.items.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.testTag("memory_clear_all_button")
                ) {
                    Text(
                        text = if (isArabic) "مسح الكل" else "Clear all",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = uiFont)
                    )
                }
            }
        }

        // Saved memories list
        if (memoryState.items.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(soft.cardSurface)
                    .border(0.6.dp, soft.hairline, RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = if (isArabic) "لا توجد ذكريات محفوظة بعد" else "No memories saved yet",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.headingInk
                )
                Text(
                    text = if (isArabic) {
                        "سيقوم Dune تلقائياً بحفظ الأسماء والمشاريع المهمة من محادثاتك العادية، ويمكنك أيضاً البحث في المحادثات السابقة."
                    } else {
                        "Dune automatically saves important names and projects from regular chats, and can search past conversations anytime."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont),
                    color = colors.muted
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(soft.cardSurface)
                    .border(0.6.dp, soft.hairline, RoundedCornerShape(22.dp))
            ) {
                memoryState.items.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingItem = item
                                showEditor = true
                            }
                            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
                            .testTag("memory_item_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isArabic) item.category.labelAr else item.category.labelEn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = uiFont,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.headingInk,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.inputBg)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                                if (item.importance >= 3) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MomentumGreen)
                                    )
                                }
                            }
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont),
                                color = colors.headingInk,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                editingItem = item
                                showEditor = true
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = if (isArabic) "تعديل" else "Edit",
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteMemory(item.id) }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = if (isArabic) "حذف" else "Delete",
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < memoryState.items.lastIndex) {
                        HorizontalDivider(
                            color = colors.inputBorder.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }

        // Info note about past conversation search
        Text(
            text = if (isArabic) {
                "ملاحظة: لا يتم تضمين المحادثات المؤقتة (Ghost) أو كلمات المرور والمفاتيح السرية في الذاكرة. يمكن لـ Dune البحث في محادثاتك السابقة عند سؤاله «هل تكلمنا عن...» لتلخيصها وإكمال نفس المسار."
            } else {
                "Note: Ghost chats and secrets/tokens are never saved. When you ask \"did we talk about...\", Dune searches your previous chats, summarizes the closest match, and continues along that path."
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = uiFont, lineHeight = 18.sp),
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }

    if (showEditor) {
        MemoryEditorDialog(
            initial = editingItem,
            isArabic = isArabic,
            uiFont = uiFont,
            onDismiss = { showEditor = false },
            onSave = { text, category, importance ->
                onSaveMemory(text, category, importance, editingItem?.id)
                showEditor = false
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = {
                Text(
                    text = if (isArabic) "مسح كل الذكريات؟" else "Clear all memories?",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont)
                )
            },
            text = {
                Text(
                    text = if (isArabic) {
                        "سيتم حذف جميع المعلومات المحفوظة في ذاكرة الذكاء الاصطناعي لهذا الحساب."
                    } else {
                        "This removes all saved AI memory items for this account."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = uiFont)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearConfirm = false
                    }
                ) {
                    Text(if (isArabic) "مسح" else "Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: AiMemoryItem?,
    isArabic: Boolean,
    uiFont: FontFamily,
    onDismiss: () -> Unit,
    onSave: (String, MemoryCategory, Int) -> Unit
) {
    var draft by remember(initial?.id) { mutableStateOf(initial?.text.orEmpty()) }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: MemoryCategory.PROJECT) }
    val trimmed = draft.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial != null) {
                    if (isArabic) "تعديل الذاكرة" else "Edit memory"
                } else {
                    if (isArabic) "إضافة ذاكرة جديدة" else "Add memory"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = uiFont)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(AiMemoryLimits.MAX_ITEM_CHARS) },
                    label = {
                        Text(
                            if (isArabic) "معلومة مهمة (بحد أقصى ${AiMemoryLimits.MAX_ITEM_CHARS} حرفاً)"
                            else "Important detail (max ${AiMemoryLimits.MAX_ITEM_CHARS} chars)"
                        )
                    },
                    supportingText = {
                        Text("${draft.length}/${AiMemoryLimits.MAX_ITEM_CHARS}")
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_editor_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = {
                                Text(
                                    text = if (isArabic) cat.labelAr else cat.labelEn,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont)
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = trimmed.length >= 3,
                onClick = { onSave(trimmed, category, if (category == MemoryCategory.PROJECT || category == MemoryCategory.NAME) 3 else 2) },
                modifier = Modifier.testTag("memory_editor_save_button")
            ) {
                Text(if (isArabic) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}
