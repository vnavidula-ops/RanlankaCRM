package com.example.callcrm.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CustomFieldConfig
import com.example.callcrm.model.CustomFieldTarget
import com.example.callcrm.model.CustomerHistoryTag
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
import com.example.callcrm.ui.motion.pressScale
import com.example.callcrm.ui.theme.GlassBorderBottomDark
import com.example.callcrm.ui.theme.GlassBorderBottomLight
import com.example.callcrm.ui.theme.GlassBorderHighlightDark
import com.example.callcrm.ui.theme.GlassBorderHighlightLight
import com.example.callcrm.ui.theme.GlassBorderMidDark
import com.example.callcrm.ui.theme.GlassBorderMidLight
import com.example.callcrm.ui.theme.GlassFillBottomDark
import com.example.callcrm.ui.theme.GlassFillBottomLight
import com.example.callcrm.ui.theme.GlassFillTopDark
import com.example.callcrm.ui.theme.GlassFillTopLight
import com.example.callcrm.ui.theme.GlassInnerSheenDark
import com.example.callcrm.ui.theme.GlassInnerSheenLight
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBorderBottomDark
import com.example.callcrm.ui.theme.GoldBorderBottomLight
import com.example.callcrm.ui.theme.GoldBorderTopDark
import com.example.callcrm.ui.theme.GoldBorderTopLight
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.LocalIsDarkTheme
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonHeaderEnd
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.MaroonShadowTint
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusGreenBright
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.util.SriLankaLocations
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun dialPhoneNumber(context: Context, phone: String) {
    if (phone.isBlank()) return
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    runCatching { context.startActivity(intent) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallCrmTopBar(
    syncStatus: SyncStatusState,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncBadgeClick: () -> Unit,
    dueFollowUpCount: Int = 0,
    onBellClick: (() -> Unit)? = null
) {
    val isSyncing = syncStatus.type == SyncStatusType.SYNCING
    val syncTransition = rememberInfiniteTransition(label = "topBarSyncSpin")
    val syncAngle by syncTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "syncSpinAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(
                    colors = listOf(MaroonDark, Color(0xFF660B2F), MaroonPrimary)
                )
            )
    ) {
        // Subtle diagonal sheen across the deep burgundy header
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                            GoldAccent.copy(alpha = 0.07f)
                        )
                    )
                )
        )
        Column(modifier = Modifier.fillMaxWidth()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                titleContentColor = Color.White,
                actionIconContentColor = GoldBright
            ),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ranlanka_logo),
                        contentDescription = "Ran Lanka Gem & Jewellery Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldBright, CircleShape)
                    )
                    Column {
                        Text(
                            text = "Ran Lanka CRM",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SyncStatusPill(
                            syncStatus = syncStatus,
                            onClick = onSyncBadgeClick,
                            onDarkHeader = true
                        )
                    }
                }
            },
            actions = {
                if (onBellClick != null) {
                    PulsingBellButton(
                        dueCount = dueFollowUpCount,
                        onClick = onBellClick,
                        tint = GoldBright
                    )
                }
                Surface(
                    onClick = onSyncNow,
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(0.9.dp, GoldBright.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .pressScale()
                        .padding(end = 2.dp)
                        .testTag("sync_now_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Sync now",
                            tint = GoldBright,
                            modifier = Modifier
                                .size(15.dp)
                                .rotate(if (isSyncing) syncAngle else 0f)
                        )
                        Text(
                            text = if (isSyncing) "Syncing" else "Sync",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = GoldBright
                    )
                }
            }
        )
        // Thin refined gold hairline underneath header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            GoldAccent.copy(alpha = 0.18f),
                            GoldAccent.copy(alpha = 0.85f),
                            GoldAccent.copy(alpha = 0.18f)
                        )
                    )
                )
        )
        }
    }
}

@Composable
fun SyncStatusPill(
    syncStatus: SyncStatusState,
    onClick: () -> Unit,
    onDarkHeader: Boolean = false
) {
    val (label, color, icon) = when (syncStatus.type) {
        SyncStatusType.LIVE_SYNCED -> Triple(
            if (syncStatus.lastSyncedAt.isNotBlank()) "Live synced • ${syncStatus.lastSyncedAt}" else "Live synced",
            if (onDarkHeader) Color(0xFF86EFAC) else StatusGreen,
            Icons.Rounded.CloudDone
        )
        SyncStatusType.SYNCING -> Triple(
            "Syncing...",
            if (onDarkHeader) GoldBright else GoldAccent,
            Icons.Rounded.CloudSync
        )
        SyncStatusType.OFFLINE_QUEUED -> Triple(
            if (syncStatus.pendingQueueCount > 0) "Offline - will sync (${syncStatus.pendingQueueCount})" else "Offline - will sync",
            if (onDarkHeader) Color(0xFFFDE68A) else StatusAmber,
            Icons.Rounded.CloudOff
        )
        SyncStatusType.ERROR -> Triple(
            syncStatus.errorMessage?.take(32) ?: "Sync error",
            if (onDarkHeader) Color(0xFFFCA5A5) else StatusRed,
            Icons.Rounded.ErrorOutline
        )
        SyncStatusType.IDLE -> Triple(
            if (syncStatus.pendingQueueCount > 0) "Queued (${syncStatus.pendingQueueCount})" else "Ready",
            if (onDarkHeader) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.CloudDone
        )
    }

    val animatedColor by animateColorAsState(targetValue = color, label = "syncColor")

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedColor,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = animatedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SearchBarField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = { onQueryChange(FormatUtils.capitalizeFirst(it)) },
        placeholder = {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = GoldAccent
            )
        },
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (LocalIsDarkTheme.current) GoldBright else GoldAccent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            cursorColor = MaroonPrimary
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownSelector(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun SearchableLocationField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Location (Sri Lanka)",
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(FormatUtils.capitalizeWordsStart(it)) },
        label = { Text(label) },
        placeholder = { Text("Tap icon or type town") },
        leadingIcon = {
            Icon(Icons.Rounded.LocationOn, contentDescription = null)
        },
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pick Sri Lankan location")
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )

    if (showPicker) {
        var search by remember { mutableStateOf(value) }
        val filtered = remember(search) {
            if (search.isBlank()) SriLankaLocations.allLocations
            else SriLankaLocations.allLocations.filter {
                it.contains(search, ignoreCase = true)
            }
        }

        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Select Sri Lankan Location") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = FormatUtils.capitalizeWordsStart(it) },
                        placeholder = { Text("Search city, town, Colombo 01-15...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        if (search.isNotBlank() && filtered.none { it.equals(search, ignoreCase = true) }) {
                            item {
                                Surface(
                                    onClick = {
                                        onValueChange(FormatUtils.capitalizeWordsStart(search.trim()))
                                        showPicker = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Use custom: \"${search.trim()}\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                        items(filtered) { loc ->
                            Surface(
                                onClick = {
                                    onValueChange(loc)
                                    showPicker = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = loc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("yyyy-MM-dd") },
        trailingIcon = {
            IconButton(onClick = { showDatePicker = true }) {
                Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick date")
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )

    if (showDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = state.selectedDateMillis
                        if (millis != null) {
                            val formatted = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                            onValueChange(formatted)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTimePicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("HH:mm (e.g. 14:30)") },
        trailingIcon = {
            IconButton(onClick = { showTimePicker = true }) {
                Icon(Icons.Rounded.AccessTime, contentDescription = "Pick time")
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )

    if (showTimePicker) {
        val parts = value.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 10
        val initMin = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val pickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMin,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onValueChange("%02d:%02d".format(pickerState.hour, pickerState.minute))
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun CustomFieldsSection(
    configs: List<CustomFieldConfig>,
    targetForm: CustomFieldTarget,
    values: Map<String, String>,
    onValueChange: (String, String) -> Unit
) {
    val matching = remember(configs, targetForm) {
        configs.filter { it.target.matches(targetForm) }
    }
    if (matching.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "✨ Extra CRM Fields",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        matching.forEach { field ->
            val currentVal = values[field.key].orEmpty()
            when {
                field.type == "checkbox" || field.type == "boolean" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(field.label, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = currentVal.equals("true", ignoreCase = true),
                            onCheckedChange = { checked ->
                                onValueChange(field.key, checked.toString())
                            }
                        )
                    }
                }
                field.options.isNotEmpty() -> {
                    DropdownSelector(
                        label = field.label,
                        selected = currentVal,
                        options = field.options,
                        onSelect = { onValueChange(field.key, it) }
                    )
                }
                else -> {
                    OutlinedTextField(
                        value = currentVal,
                        onValueChange = {
                            val next = if (field.type == "number") it else FormatUtils.capitalizeFirst(it)
                            onValueChange(field.key, next)
                        },
                        label = { Text(field.label) },
                        placeholder = if (field.placeholder.isNotBlank()) {
                            { Text(field.placeholder) }
                        } else null,
                        keyboardOptions = if (field.type == "number") {
                            KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        } else {
                            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                        },
                        singleLine = field.type != "textarea",
                        minLines = if (field.type == "textarea") 2 else 1,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerHistoryBanner(
    phone: String,
    records: List<CrmRecord>,
    targetDate: String = FormatUtils.todayDate(),
    pendingRecordIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val info = remember(phone, records, targetDate) {
        CrmRepository.customerHistoryInfo(phone = phone, records = records, targetDate = targetDate)
    }
    if (info.tag == CustomerHistoryTag.NONE) return

    val isTodayPending = remember(phone, records, targetDate, pendingRecordIds) {
        val key = FormatUtils.normalizePhoneKey(phone)
        val day = FormatUtils.normalizeIsoDate(targetDate).ifBlank { FormatUtils.todayDate() }
        key.length >= 7 && pendingRecordIds.isNotEmpty() && records.any {
            FormatUtils.normalizePhoneKey(it.phone) == key &&
                CrmRepository.recordCallDateIso(it) == day &&
                it.id in pendingRecordIds
        }
    }

    val accent = when (info.tag) {
        CustomerHistoryTag.REGULAR_CUSTOMER -> GoldAccent
        CustomerHistoryTag.NEW_CUSTOMER -> StatusGreen
        CustomerHistoryTag.REGULAR_CALLER -> StatusBlue
        CustomerHistoryTag.NEW_CALLER -> StatusAmber
        CustomerHistoryTag.NONE -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InfoChip(
                text = when (info.tag) {
                    CustomerHistoryTag.REGULAR_CUSTOMER -> "★ Regular Customer (${info.closedDealCount} closed)"
                    CustomerHistoryTag.NEW_CUSTOMER -> "New Customer (1 closed)"
                    CustomerHistoryTag.REGULAR_CALLER -> "Regular Caller (${info.priorRecordCount} prior)"
                    CustomerHistoryTag.NEW_CALLER -> "New Caller"
                    CustomerHistoryTag.NONE -> ""
                },
                tint = accent
            )
            when {
                isTodayPending -> InfoChip(text = "⏳ Pending Sync", tint = StatusAmber)
                info.savedOnTargetDate -> InfoChip(text = "✓ Saved Today", tint = StatusGreen)
                else -> InfoChip(text = "Not Saved Today", tint = StatusAmber)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrmRecordCard(
    record: CrmRecord,
    isRegular: Boolean,
    isNewCustomer: Boolean = false,
    isRegularCaller: Boolean = false,
    isManualRegular: Boolean = false,
    isPendingSync: Boolean = false,
    showFollowUpCheckbox: Boolean = false,
    onToggleFollowUp: ((Boolean) -> Unit)? = null,
    onToggleRegularCustomer: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit,
    trailingMenuContent: @Composable (() -> Unit)? = null,
    actionContent: @Composable (() -> Unit)? = null
) {
    val context = LocalContext.current
    val today = remember { FormatUtils.todayDate() }
    val effectiveDueDate = record.apptDate.trim().take(10).ifBlank {
        if (!record.isClosedBusiness() && !record.followUpDone && CrmRepository.isFollowUpEligible(record)) {
            record.callDate.trim().take(10)
        } else ""
    }
    val isOverdue = !record.isCancelledStatus() && !record.followUpDone && !record.isClosedBusiness() &&
        effectiveDueDate.isNotBlank() && FormatUtils.isDateOverdue(effectiveDueDate, today)

    val isDark = LocalIsDarkTheme.current
    val cardShape = RoundedCornerShape(22.dp)
    val fillBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(GlassFillTopDark, GlassFillBottomDark)
        } else {
            listOf(GlassFillTopLight, GlassFillBottomLight)
        }
    )
    val borderBrush = if (isOverdue) {
        Brush.linearGradient(
            listOf(
                if (isDark) GlassBorderHighlightDark else Color.White.copy(alpha = 0.85f),
                StatusRed.copy(alpha = 0.72f),
                StatusRed.copy(alpha = 0.35f)
            )
        )
    } else if (isDark) {
        Brush.linearGradient(listOf(GlassBorderHighlightDark, GlassBorderMidDark, GlassBorderBottomDark))
    } else {
        Brush.linearGradient(listOf(GlassBorderHighlightLight, GlassBorderMidLight, GlassBorderBottomLight))
    }
    val innerSheenColor = if (isOverdue) {
        StatusRed.copy(alpha = 0.25f)
    } else if (isDark) {
        GlassInnerSheenDark
    } else {
        GlassInnerSheenLight
    }
    val initials = remember(record.customerName) {
        record.customerName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "?" }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 6.dp else 4.dp,
                shape = cardShape,
                ambientColor = MaroonShadowTint,
                spotColor = MaroonShadowTint
            )
            .clip(cardShape)
            .background(fillBrush)
            .border(width = 0.9.dp, brush = borderBrush, shape = cardShape)
            .pressScale()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, innerSheenColor, Color.Transparent)
                    )
                )
        )
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showFollowUpCheckbox && onToggleFollowUp != null) {
                    Checkbox(
                        checked = record.followUpDone,
                        onCheckedChange = onToggleFollowUp,
                        colors = CheckboxDefaults.colors(
                            checkedColor = StatusGreen,
                            uncheckedColor = GoldAccent
                        ),
                        modifier = Modifier.size(48.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaroonPrimary.copy(alpha = if (isDark) 0.45f else 0.12f),
                                        GoldAccent.copy(alpha = if (isDark) 0.30f else 0.16f)
                                    )
                                )
                            )
                            .border(1.dp, GoldAccent.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) GoldBright else MaroonPrimary
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = record.customerName.ifBlank { "Unnamed Customer" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isRegular) {
                            val canSwitchBack = isManualRegular && onToggleRegularCustomer != null
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = if (canSwitchBack) {
                                    Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onToggleRegularCustomer?.invoke(false) }
                                        .testTag("toggle_regular_badge_${record.id}")
                                } else {
                                    Modifier
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Regular customer",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (canSwitchBack) "Regular ★" else "Regular Customer",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    if (canSwitchBack) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "Switch back to New Customer",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        } else if (isNewCustomer) {
                            if (onToggleRegularCustomer != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = StatusGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { onToggleRegularCustomer(true) }
                                        .testTag("toggle_new_to_regular_${record.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "New Customer",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDark) StatusGreenBright else StatusGreen
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = "Switch to Regular Customer",
                                            tint = if (isDark) StatusGreenBright else StatusGreen,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            } else {
                                InfoChip(text = "New Customer", tint = if (isDark) StatusGreenBright else StatusGreen)
                            }
                        } else if (isRegularCaller) {
                            InfoChip(text = "Regular Caller", tint = StatusBlue)
                        } else {
                            InfoChip(text = "New Caller", tint = StatusAmber)
                        }
                    }

                    if (record.phone.isNotBlank()) {
                        Text(
                            text = record.phone,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = if (isDark) GoldBright else MaroonPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (record.phone.isNotBlank()) {
                    Surface(
                        onClick = { dialPhoneNumber(context, record.phone) },
                        shape = CircleShape,
                        color = MaroonPrimary,
                        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call ${record.customerName}",
                                tint = GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (trailingMenuContent != null) {
                    trailingMenuContent()
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadgeChip(status = record.status)
                if (isPendingSync) {
                    InfoChip(text = "Pending Sync", tint = StatusAmber)
                }
                if (record.isClosedBusiness()) {
                    InfoChip(text = "Closed", tint = StatusGreen)
                }
                if (record.isWalkIn) {
                    InfoChip(text = "Walk-In", tint = GoldAccent)
                } else if (record.callType.isNotBlank()) {
                    InfoChip(text = record.callType, tint = MaterialTheme.colorScheme.primary)
                }
                if (record.company.isNotBlank()) {
                    InfoChip(text = record.company, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (record.branch.isNotBlank()) {
                    InfoChip(text = record.branch, tint = StatusBlue)
                }
                if (record.location.isNotBlank()) {
                    InfoChip(text = record.location, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (record.apptDate.isNotBlank()) {
                    val timePart = if (record.apptTime.isNotBlank()) " ${record.apptTime}" else ""
                    InfoChip(
                        text = if (isOverdue) "Overdue • ${record.apptDate}$timePart" else "Appt • ${record.apptDate}$timePart",
                        tint = if (isOverdue) StatusRed else StatusAmber
                    )
                } else if (isOverdue && record.callDate.isNotBlank()) {
                    InfoChip(
                        text = "Past Day • ${record.callDate}",
                        tint = StatusRed
                    )
                }
                if (record.callDuration.isNotBlank()) {
                    InfoChip(text = "Dur: ${record.callDuration}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (record.dealValue > 0.0) {
                    InfoChip(
                        text = FormatUtils.formatLkr(record.dealValue),
                        tint = StatusGreen
                    )
                }
            }

            if (record.note.isNotBlank()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (record.isCancelledStatus() && record.cancelReason.isNotBlank()) {
                Text(
                    text = "Outcome: ${record.cancelReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusRed
                )
            } else if (record.status.equals("Visited Only", ignoreCase = true) && record.cancelReason.isNotBlank()) {
                Text(
                    text = "Reason: ${record.cancelReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GoldAccent
                )
            }

            if (actionContent != null) {
                actionContent()
            }
        }
    }
}

@Composable
fun StatusBadgeChip(status: String) {
    val norm = status.trim().lowercase()
    val color = when {
        norm == "closed" || norm == "business closed" || norm == "closed business" -> StatusGreen
        norm == "appointment" || norm == "will come" || norm == "positive" -> StatusBlue
        norm == "visited only" -> GoldAccent
        norm == "cancelled" || norm == "appointment cancelled" || norm == "wrong" -> StatusRed
        norm == "price asking" || norm == "price asking only" || norm == "follow-up" -> StatusGreen
        else -> StatusAmber
    }
    InfoChip(text = status.ifBlank { "Logged" }, tint = color)
}

@Composable
fun InfoChip(text: String, tint: Color) {
    val isDark = LocalIsDarkTheme.current
    val resolvedTextColor = if (isDark && tint == MaroonPrimary) GoldBright else tint
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = if (isDark) 0.22f else 0.12f),
        border = BorderStroke(0.6.dp, tint.copy(alpha = 0.26f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = resolvedTextColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
