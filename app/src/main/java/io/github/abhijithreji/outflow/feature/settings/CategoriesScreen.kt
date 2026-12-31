package io.github.abhijithreji.outflow.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.abhijithreji.outflow.core.designsystem.CategoryIcons
import io.github.abhijithreji.outflow.core.designsystem.LocalOutflowColors
import io.github.abhijithreji.outflow.core.designsystem.OutflowCard
import io.github.abhijithreji.outflow.core.designsystem.OutflowEmptyState
import io.github.abhijithreji.outflow.core.designsystem.SecureDialog
import io.github.abhijithreji.outflow.core.designsystem.tabularNums
import io.github.abhijithreji.outflow.core.money.Money
import io.github.abhijithreji.outflow.core.money.MoneyParseError
import io.github.abhijithreji.outflow.core.money.MoneyParseResult
import io.github.abhijithreji.outflow.domain.model.Category
import io.github.abhijithreji.outflow.domain.model.CategoryType
import io.github.abhijithreji.outflow.domain.repository.CategoryWriteResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    categories: List<Category>,
    onBack: () -> Unit,
    loadReferencedIds: suspend () -> Set<Long>,
    checkDuplicateActive: suspend (CategoryType, String, Long?) -> Boolean,
    onSave: suspend (
        id: Long?,
        name: String,
        type: CategoryType,
        malayalamLabel: String?,
        iconKey: String,
        colorHex: Long,
        capPaise: Long?,
    ) -> CategoryWriteResult,
    onSetArchived: (Long, Boolean) -> Unit,
    onSwapOrder: (Long, Long) -> Unit,
    onDeleteUnused: (Long) -> Unit,
) {
    var showArchived by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var referencedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    LaunchedEffect(categories) {
        referencedIds = loadReferencedIds()
    }

    val visible = remember(categories, showArchived) {
        categories.filter { it.isArchived == showArchived }
    }

    if (showEditor) {
        CategoryEditorDialog(
            editing = editingCategory,
            isTypeLocked = editingCategory?.id in referencedIds,
            checkDuplicateActive = checkDuplicateActive,
            onDismiss = {
                showEditor = false
                editingCategory = null
            },
            onSave = onSave,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Categories") },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCategory = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add category")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                FilterChip(
                    selected = !showArchived,
                    onClick = { showArchived = false },
                    label = { Text("Active (${categories.count { !it.isArchived }})") },
                )
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = true },
                    label = { Text("Archived (${categories.count { it.isArchived }})") },
                )
            }

            if (visible.isEmpty()) {
                OutflowEmptyState(
                    title = if (showArchived) "No archived categories" else "No active categories",
                    body = if (showArchived) {
                        "Archived categories keep their ledger history and stay hidden from Quick Add."
                    } else {
                        "Tap + to add a category."
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CategoryType.entries.forEach { type ->
                        val group = visible.filter { it.type == type }
                        if (group.isNotEmpty()) {
                            item(key = "header_${type.name}") {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            itemsIndexed(group, key = { _, cat -> cat.id }) { index, category ->
                                val isReferenced = category.id in referencedIds
                                OutflowCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = CategoryIcons.resolve(category.iconKey),
                                            contentDescription = null,
                                            tint = Color(category.colorHex),
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp),
                                        ) {
                                            Text(
                                                text = category.name,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            )
                                            val details = buildList {
                                                category.malayalamLabel?.let { add(it) }
                                                category.capPaise?.let { add("Cap ${Money.formatInr(it)}") }
                                                if (isReferenced) add("In use")
                                            }.joinToString(" · ")
                                            if (details.isNotEmpty()) {
                                                Text(
                                                    text = details,
                                                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (!showArchived && group.size > 1) {
                                            IconButton(
                                                onClick = { onSwapOrder(category.id, group[index - 1].id) },
                                                enabled = index > 0,
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = { onSwapOrder(category.id, group[index + 1].id) },
                                                enabled = index < group.lastIndex,
                                            ) {
                                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = {
                                                editingCategory = category
                                                showEditor = true
                                            },
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Edit")
                                        }
                                        TextButton(onClick = { onSetArchived(category.id, !category.isArchived) }) {
                                            Icon(
                                                imageVector = if (category.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.size(4.dp))
                                            Text(if (category.isArchived) "Unarchive" else "Archive")
                                        }
                                        // Delete only on unreferenced categories (PRD §3).
                                        if (!isReferenced) {
                                            TextButton(onClick = { onDeleteUnused(category.id) }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.size(4.dp))
                                                Text("Delete", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorDialog(
    editing: Category?,
    isTypeLocked: Boolean,
    checkDuplicateActive: suspend (CategoryType, String, Long?) -> Boolean,
    onDismiss: () -> Unit,
    onSave: suspend (
        id: Long?,
        name: String,
        type: CategoryType,
        malayalamLabel: String?,
        iconKey: String,
        colorHex: Long,
        capPaise: Long?,
    ) -> CategoryWriteResult,
) {
    val semantic = LocalOutflowColors.current
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var type by remember { mutableStateOf(editing?.type ?: CategoryType.EXPENSE) }
    var malayalam by remember { mutableStateOf(editing?.malayalamLabel ?: "") }
    var capText by remember { mutableStateOf(editing?.capPaise?.let(Money::formatEditableRupees) ?: "") }
    var iconKey by remember { mutableStateOf(editing?.iconKey ?: CategoryIcons.presets.first().first) }
    var colorHex by remember { mutableStateOf(editing?.colorHex ?: CategoryIcons.colorPresets.first().second) }
    var duplicateWarning by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(name, type) {
        duplicateWarning = checkDuplicateActive(type, name, editing?.id)
    }

    var saveTrigger by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(saveTrigger) {
        val trigger = saveTrigger ?: return@LaunchedEffect
        val parsedCap = if (capText.isBlank()) {
            null
        } else {
            when (val res = Money.parseRupeesToPaise(capText, allowZero = false)) {
                is MoneyParseResult.Success -> res.paise
                is MoneyParseResult.Error -> {
                    errorText = when (res.reason) {
                        MoneyParseError.TOO_MANY_DECIMALS -> "Cap allows up to 2 decimal places."
                        MoneyParseError.OVERFLOW -> "Cap amount is too large."
                        else -> "Monthly cap must be greater than ₹0."
                    }
                    saveTrigger = null
                    return@LaunchedEffect
                }
            }
        }
        saving = true
        val result = onSave(editing?.id, name, type, malayalam.ifBlank { null }, iconKey, colorHex, parsedCap)
        saving = false
        saveTrigger = null
        when (result) {
            is CategoryWriteResult.Success -> onDismiss()
            is CategoryWriteResult.Error -> errorText = result.message
        }
        @Suppress("UNUSED_EXPRESSION")
        trigger
    }

    SecureDialog(onDismissRequest = onDismiss, usePlatformDefaultWidth = false) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (editing == null) "New category" else "Edit category",
                    style = MaterialTheme.typography.titleLarge,
                )

                if (duplicateWarning) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = semantic.warningContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(18.dp))
                            Text(
                                text = "An active category with this name already exists in ${type.label}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.warning,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = { Text("Category name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = if (isTypeLocked) "Type (locked because category is in use)" else "Type",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryType.entries.forEach { candidate ->
                        FilterChip(
                            selected = type == candidate,
                            onClick = { if (!isTypeLocked) type = candidate },
                            enabled = !isTypeLocked || type == candidate,
                            label = { Text(candidate.label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = capText,
                    onValueChange = {
                        capText = it
                        errorText = null
                    },
                    label = { Text("Monthly cap in ₹ (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = malayalam,
                    onValueChange = { malayalam = it },
                    label = { Text("Malayalam label (optional)") },
                    placeholder = { Text("പലചരക്ക്") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategoryIcons.colorPresets.forEach { (label, hex) ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (colorHex == hex) 2.dp else 0.dp,
                                    color = if (colorHex == hex) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .semantics { contentDescription = label }
                                .clickable { colorHex = hex },
                        )
                    }
                }

                Text("Icon", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CategoryIcons.presets.forEach { (key, icon) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (iconKey == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { iconKey = key },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = key,
                                    tint = if (iconKey == key) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        enabled = !saving && name.isNotBlank(),
                        onClick = { saveTrigger = System.nanoTime() },
                    ) {
                        Text(if (saving) "Saving..." else "Save")
                    }
                }
            }
        }
    }
}
