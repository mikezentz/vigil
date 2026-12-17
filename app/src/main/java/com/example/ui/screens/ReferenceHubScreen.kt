package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.reference.FieldReferenceData
import com.example.domain.model.AemtMedication
import com.example.domain.model.AemtProcedure
import com.example.domain.model.FieldReferenceEntry
import com.example.domain.model.KnotGuide
import com.example.domain.model.ReferenceSection
import com.example.domain.util.UnitFormatter
import com.example.ui.theme.TelemetryMonoStyle
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private sealed interface ReferenceSheetTarget {
    val parentSection: ReferenceSection
    val title: String

    data class Med(val med: AemtMedication) : ReferenceSheetTarget {
        override val parentSection = ReferenceSection.MEDICAL_AEMT
        override val title = med.name
    }

    data class Proc(val proc: AemtProcedure) : ReferenceSheetTarget {
        override val parentSection = ReferenceSection.MEDICAL_AEMT
        override val title = proc.title
    }

    data class Knot(val knot: KnotGuide) : ReferenceSheetTarget {
        override val parentSection = ReferenceSection.SAR_KNOTS
        override val title = knot.name
    }

    data class Guide(val entry: FieldReferenceEntry) : ReferenceSheetTarget {
        override val parentSection = entry.section
        override val title = entry.title
    }
}

private data class SearchResultRow(
    val id: String,
    val badge: String,
    val title: String,
    val quickLine: String,
    val target: ReferenceSheetTarget
)

@Composable
fun ReferenceHubScreen(
    selectedSection: ReferenceSection?,
    useImperial: Boolean = false,
    onSelectSection: (ReferenceSection?) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var patientWeightText by remember { mutableStateOf(if (useImperial) "154" else "70") }
    var lastWeightModeImperial by remember { mutableStateOf(useImperial) }
    if (lastWeightModeImperial != useImperial) {
        val currentVal = patientWeightText.toDoubleOrNull()
        if (currentVal != null) {
            val converted = if (useImperial) {
                UnitFormatter.kgToLbs(currentVal)
            } else {
                UnitFormatter.lbsToKg(currentVal)
            }
            patientWeightText = converted.roundToInt().toString()
        } else {
            patientWeightText = if (useImperial) "154" else "70"
        }
        lastWeightModeImperial = useImperial
    }
    var selectedSubGroup by remember(selectedSection) { mutableStateOf<String?>(null) }
    var selectedSheet by remember(selectedSection) { mutableStateOf<ReferenceSheetTarget?>(null) }

    val patientWeightKg = patientWeightText.toDoubleOrNull()?.let { raw ->
        if (useImperial) UnitFormatter.lbsToKg(raw) else raw
    }?.coerceIn(2.0, 220.0)

    val navigateUp: () -> Unit = {
        when {
            selectedSheet != null -> selectedSheet = null
            selectedSubGroup != null -> selectedSubGroup = null
            selectedSection != null -> onSelectSection(null)
        }
    }

    BackHandler(enabled = selectedSheet != null || selectedSubGroup != null || selectedSection != null) {
        navigateUp()
    }

    val activeSheet = selectedSheet
    if (activeSheet != null) {
        val crumbs = listOfNotNull(
            "Reference",
            activeSheet.parentSection.label,
            selectedSubGroup,
            activeSheet.title
        )
        Column(modifier = modifier.fillMaxSize()) {
            BreadcrumbBar(crumbs = crumbs, onBack = { selectedSheet = null })
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                CheatsheetDetailView(
                    target = activeSheet,
                    useImperial = useImperial,
                    patientWeightKg = patientWeightKg,
                    patientWeightText = patientWeightText,
                    onWeightChange = { patientWeightText = it },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxSize()
                )
            }
        }
        return
    }

    val query = searchQuery.trim().lowercase(Locale.US)
    val searchResults = remember(query, selectedSection, patientWeightKg) {
        if (query.isNotBlank()) buildSearchResults(query, selectedSection, patientWeightKg) else emptyList()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("reference_hub_list"),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedSection != null) {
                item {
                    BreadcrumbBar(
                        crumbs = listOfNotNull("Reference", selectedSection.label, selectedSubGroup),
                        onBack = navigateUp
                    )
                }
            } else {
                item {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                        Text(
                            text = "POCKET FIELD CHEATSHEETS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Tactical Reference Directory",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                }
            }

            // Search bar at Root or inside a Section
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            if (selectedSection == null) {
                                "Jump to dose, knot, LCES, bleach, plant..."
                            } else {
                                "Filter ${selectedSection.label}..."
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("reference_search_input")
                )
            }

            if (query.isNotBlank()) {
                item {
                    Text(
                        text = "MATCHES (${searchResults.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
                if (searchResults.isEmpty()) {
                    item {
                        Text(
                            text = "No cheatsheets match \"$searchQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    items(searchResults, key = { it.id }) { row ->
                        CheatsheetNavRow(
                            badge = row.badge,
                            title = row.title,
                            quickLine = row.quickLine,
                            onClick = { selectedSheet = row.target },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else if (selectedSection == null) {
                // LEVEL 0: Clickable Category Hierarchy Root
                item {
                    Text(
                        text = "OFFLINE TACTICAL & MEDICAL",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)
                    )
                }

                items(ReferenceSection.entries, key = { it.name }) { section ->
                    HierarchyCategoryCard(
                        icon = sectionIcon(section),
                        title = section.label,
                        subtitle = section.subtitle,
                        tag = when (section) {
                            ReferenceSection.MEDICAL_AEMT -> "20 SHEETS"
                            ReferenceSection.FIRE_HAZMAT -> "5 SHEETS"
                            ReferenceSection.SAR_KNOTS -> "11 SHEETS"
                            ReferenceSection.SURVIVAL -> "6 SHEETS"
                        },
                        onClick = { onSelectSection(section) },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .testTag("ref_dir_${section.name}")
                    )
                }
            } else {
                // LEVEL 1 & 2: Inside selected offline section
                when (selectedSection) {
                    ReferenceSection.MEDICAL_AEMT -> {
                        if (selectedSubGroup == null) {
                            item {
                                WeightCalculatorBar(
                                    weightText = patientWeightText,
                                    computedKg = patientWeightKg,
                                    useImperial = useImperial,
                                    onWeightChange = { patientWeightText = it },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            item {
                                HierarchyFolderRow(
                                    icon = Icons.Rounded.MedicalServices,
                                    title = "Trauma & Airway Procedures",
                                    subtitle = "Airway/SGA • Chest D • IO • MARCH • Burns • GCS",
                                    countLabel = "${FieldReferenceData.aemtProcedures.size} sheets",
                                    onClick = { selectedSubGroup = "Procedures" },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            val medGroups = FieldReferenceData.aemtMedications.groupBy { it.subGroup }
                            item {
                                Text(
                                    text = "DRUG FORMULARY BY USE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
                                )
                            }
                            medGroups.forEach { (groupName, meds) ->
                                item(key = "med_grp_$groupName") {
                                    HierarchyFolderRow(
                                        icon = Icons.Rounded.Medication,
                                        title = groupName,
                                        subtitle = meds.joinToString(" • ") { it.name.substringBefore(" (") },
                                        countLabel = "${meds.size} meds",
                                        onClick = { selectedSubGroup = groupName },
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        } else if (selectedSubGroup == "Procedures") {
                            val groupedProcs = FieldReferenceData.aemtProcedures.groupBy { it.subGroup }
                            groupedProcs.forEach { (sub, procs) ->
                                item(key = "proc_hdr_$sub") {
                                    SubGroupHeader(sub)
                                }
                                items(procs, key = { it.id }) { proc ->
                                    CheatsheetNavRow(
                                        badge = proc.category.uppercase(Locale.US),
                                        title = proc.title,
                                        quickLine = proc.indications,
                                        onClick = { selectedSheet = ReferenceSheetTarget.Proc(proc) },
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        } else {
                            item {
                                WeightCalculatorBar(
                                    weightText = patientWeightText,
                                    computedKg = patientWeightKg,
                                    useImperial = useImperial,
                                    onWeightChange = { patientWeightText = it },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            val meds = FieldReferenceData.aemtMedications.filter { it.subGroup == selectedSubGroup }
                            items(meds, key = { it.id }) { med ->
                                val calc = formatWeightDose(med, patientWeightKg)
                                CheatsheetNavRow(
                                    badge = calc?.let { "CALC $it" } ?: med.drugClass.uppercase(Locale.US),
                                    title = med.name,
                                    quickLine = "Adult: ${med.adultDose}",
                                    onClick = { selectedSheet = ReferenceSheetTarget.Med(med) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    ReferenceSection.FIRE_HAZMAT -> {
                        val grouped = FieldReferenceData.fireHazmatEntries.groupBy { it.subGroup }
                        grouped.forEach { (sub, entries) ->
                            item(key = "fire_hdr_$sub") {
                                SubGroupHeader(sub)
                            }
                            items(entries, key = { it.id }) { entry ->
                                CheatsheetNavRow(
                                    badge = entry.categoryTag.uppercase(Locale.US),
                                    title = entry.title,
                                    quickLine = entry.summary,
                                    onClick = { selectedSheet = ReferenceSheetTarget.Guide(entry) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    ReferenceSection.SAR_KNOTS -> {
                        if (selectedSubGroup == null) {
                            item {
                                HierarchyFolderRow(
                                    icon = Icons.Rounded.Route,
                                    title = "Rescue Knots & Hitches",
                                    subtitle = "Anchor Loops • Friction Hitches • Rope & Webbing Bends",
                                    countLabel = "${FieldReferenceData.knots.size} knots",
                                    onClick = { selectedSubGroup = "Rescue Knots & Hitches" },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            item {
                                SubGroupHeader("Rigging, Search & Aviation Signals")
                            }
                            items(FieldReferenceData.sarOpsEntries, key = { it.id }) { entry ->
                                CheatsheetNavRow(
                                    badge = entry.categoryTag.uppercase(Locale.US),
                                    title = entry.title,
                                    quickLine = entry.summary,
                                    onClick = { selectedSheet = ReferenceSheetTarget.Guide(entry) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else {
                            val knotGroups = FieldReferenceData.knots.groupBy { it.subGroup }
                            knotGroups.forEach { (sub, knots) ->
                                item(key = "knot_hdr_$sub") {
                                    SubGroupHeader(sub)
                                }
                                items(knots, key = { it.id }) { knot ->
                                    CheatsheetNavRow(
                                        badge = knot.strengthRetention,
                                        title = knot.name,
                                        quickLine = knot.primaryUses,
                                        onClick = { selectedSheet = ReferenceSheetTarget.Knot(knot) },
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                            }
                        }
                    }

                    ReferenceSection.SURVIVAL -> {
                        val grouped = FieldReferenceData.survivalEntries.groupBy { it.subGroup }
                        grouped.forEach { (sub, entries) ->
                            item(key = "surv_hdr_$sub") {
                                SubGroupHeader(sub)
                            }
                            items(entries, key = { it.id }) { entry ->
                                CheatsheetNavRow(
                                    badge = entry.categoryTag.uppercase(Locale.US),
                                    title = entry.title,
                                    quickLine = entry.summary,
                                    onClick = { selectedSheet = ReferenceSheetTarget.Guide(entry) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BreadcrumbBar(
    crumbs: List<String>,
    onBack: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("ref_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back in reference hierarchy"
                )
            }
            Text(
                text = crumbs.joinToString(" › "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp)
            )
        }
    }
}

@Composable
private fun HierarchyCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tag,
                    style = TelemetryMonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HierarchyFolderRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    countLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.medium
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = countLabel,
                        style = TelemetryMonoStyle.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CheatsheetNavRow(
    badge: String,
    title: String,
    quickLine: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.medium
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    style = TelemetryMonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = quickLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SubGroupHeader(title: String) {
    Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheatsheetDetailView(
    target: ReferenceSheetTarget,
    useImperial: Boolean,
    patientWeightKg: Double?,
    patientWeightText: String,
    onWeightChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (target) {
            is ReferenceSheetTarget.Med -> {
                val med = target.med
                item {
                    Column {
                        Text(
                            text = "${med.subGroup.uppercase(Locale.US)} • ${med.drugClass.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(text = med.name, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                if (med.weightBasedMgPerKg != null) {
                    item {
                        WeightCalculatorBar(
                            weightText = patientWeightText,
                            computedKg = patientWeightKg,
                            useImperial = useImperial,
                            onWeightChange = onWeightChange
                        )
                    }
                }
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    MaterialTheme.shapes.large
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyValueSheetBox("ADULT DOSE", med.adultDose, highlight = true)
                            KeyValueSheetBox("PEDIATRIC DOSE", med.pediatricDoseLabel)
                            formatWeightDose(med, patientWeightKg)?.let { calc ->
                                val weightLabel = if (useImperial && patientWeightKg != null) {
                                    val lbs = patientWeightText.toDoubleOrNull()?.roundToInt()
                                        ?: UnitFormatter.kgToLbs(patientWeightKg).roundToInt()
                                    "WEIGHT DOSE @ $lbs LBS (${String.format(Locale.US, "%.1f", patientWeightKg)} KG)"
                                } else {
                                    "WEIGHT DOSE @ ${patientWeightKg?.roundToInt()} KG"
                                }
                                KeyValueSheetBox(
                                    label = weightLabel,
                                    value = calc,
                                    highlight = true
                                )
                            }
                            HorizontalDivider()
                            KeyValueSheetBox("ROUTES", med.routes)
                            KeyValueSheetBox("GIVE FOR", med.indications)
                            KeyValueSheetBox("HOLD / CONTRA", med.contraindications)
                        }
                    }
                }
                item {
                    WarningBanner("FIELD RULE: ${med.criticalNotes}")
                }
            }

            is ReferenceSheetTarget.Proc -> {
                val proc = target.proc
                item {
                    Column {
                        Text(
                            text = "${proc.subGroup.uppercase(Locale.US)} • ${proc.category.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(text = proc.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = proc.indications,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                proc.imageResId?.let { resId ->
                    item {
                        Image(
                            painter = painterResource(id = resId),
                            contentDescription = proc.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(MaterialTheme.shapes.large)
                        )
                    }
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        proc.equipment.forEach { eq ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = eq,
                                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                item {
                    NumberedChecklistCard(
                        title = "EXECUTION STEPS",
                        steps = proc.steps
                    )
                }
                item {
                    WarningBanner("RED FLAG: ${proc.criticalWarnings}")
                }
            }

            is ReferenceSheetTarget.Knot -> {
                val knot = target.knot
                item {
                    Column {
                        Text(
                            text = "${knot.subGroup.uppercase(Locale.US)} • ${knot.strengthRetention}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(text = knot.name, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${knot.role}: ${knot.primaryUses}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                knot.imageResId?.let { resId ->
                    item {
                        Image(
                            painter = painterResource(id = resId),
                            contentDescription = knot.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(MaterialTheme.shapes.large)
                        )
                    }
                }
                item {
                    NumberedChecklistCard(
                        title = "TIE SEQUENCE",
                        steps = knot.tieSteps
                    )
                }
                item {
                    WarningBanner("SAFETY CHECK: ${knot.safetyCheck}")
                }
            }

            is ReferenceSheetTarget.Guide -> {
                val entry = target.entry
                item {
                    Column {
                        Text(
                            text = "${entry.subGroup.uppercase(Locale.US)} • ${entry.categoryTag.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(text = entry.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = entry.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                entry.imageResId?.let { resId ->
                    item {
                        Image(
                            painter = painterResource(id = resId),
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(MaterialTheme.shapes.large)
                        )
                    }
                }
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    MaterialTheme.shapes.large
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "FIELD CHEATSHEET",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            entry.keyPoints.forEach { pt ->
                                CheatsheetBulletRow(pt)
                            }
                        }
                    }
                }
                entry.warningNote?.let { warn ->
                    item { WarningBanner(warn) }
                }
            }
        }
    }
}

@Composable
private fun KeyValueSheetBox(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlight) {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                } else {
                    Modifier
                }
            )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = if (highlight) {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodySmall
            }
        )
    }
}

@Composable
private fun NumberedChecklistCard(
    title: String,
    steps: List<String>
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    MaterialTheme.shapes.large
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            steps.forEachIndexed { idx, step ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = TelemetryMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    CheatsheetBulletRow(step, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CheatsheetBulletRow(
    text: String,
    modifier: Modifier = Modifier
) {
    val colonIdx = text.indexOf(':')
    val hasPrefix = colonIdx in 2..28
    val primaryColor = MaterialTheme.colorScheme.primary

    val annotated = buildAnnotatedString {
        if (hasPrefix) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)) {
                append(text.substring(0, colonIdx + 1))
            }
            append(text.substring(colonIdx + 1))
        } else {
            append(text)
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier
    )
}

@Composable
private fun WeightCalculatorBar(
    weightText: String,
    computedKg: Double?,
    useImperial: Boolean,
    onWeightChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (useImperial) "LIVE LBS DOSE CALCULATOR" else "LIVE KG DOSE CALCULATOR",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                val subText = if (useImperial) {
                    val kgNote = computedKg?.let { String.format(Locale.US, "%.1f kg • ", it) }.orEmpty()
                    "${kgNote}Updates all weight-based & bolus doses."
                } else {
                    "Updates all mg/kg & bolus doses automatically."
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = weightText,
                onValueChange = { if (it.length <= 6) onWeightChange(it) },
                label = { Text(if (useImperial) "lbs" else "kg") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .width(96.dp)
                    .testTag("aemt_weight_input")
            )
        }
    }
}

@Composable
private fun WarningBanner(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(Color(0x33FF5252))
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Safety warning",
            tint = Color(0xFFFF8A80),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFFFCDD2)
        )
    }
}

private fun sectionIcon(section: ReferenceSection): ImageVector = when (section) {
    ReferenceSection.MEDICAL_AEMT -> Icons.Rounded.MedicalServices
    ReferenceSection.FIRE_HAZMAT -> Icons.Rounded.LocalFireDepartment
    ReferenceSection.SAR_KNOTS -> Icons.Rounded.Route
    ReferenceSection.SURVIVAL -> Icons.Rounded.Forest
}

private fun formatWeightDose(med: AemtMedication, patientWeightKg: Double?): String? {
    val perKg = med.weightBasedMgPerKg ?: return null
    val kg = patientWeightKg ?: return null
    val raw = perKg * kg
    val capped = med.weightBasedMaxMg?.let { min(raw, it) } ?: raw
    val formatted = if (capped >= 10) String.format(Locale.US, "%.0f", capped)
    else String.format(Locale.US, "%.2f", capped)
    return "$formatted ${med.weightBasedUnit}"
}

private fun buildSearchResults(
    query: String,
    scopeSection: ReferenceSection?,
    patientWeightKg: Double?
): List<SearchResultRow> {
    val out = mutableListOf<SearchResultRow>()

    if (scopeSection == null || scopeSection == ReferenceSection.MEDICAL_AEMT) {
        FieldReferenceData.aemtMedications.filter {
            it.name.lowercase(Locale.US).contains(query) ||
                it.drugClass.lowercase(Locale.US).contains(query) ||
                it.indications.lowercase(Locale.US).contains(query) ||
                it.adultDose.lowercase(Locale.US).contains(query)
        }.forEach { med ->
            val calc = formatWeightDose(med, patientWeightKg)
            out += SearchResultRow(
                id = med.id,
                badge = calc?.let { "MED • $it" } ?: "AEMT MED",
                title = med.name,
                quickLine = med.adultDose,
                target = ReferenceSheetTarget.Med(med)
            )
        }
        FieldReferenceData.aemtProcedures.filter {
            it.title.lowercase(Locale.US).contains(query) ||
                it.indications.lowercase(Locale.US).contains(query) ||
                it.steps.any { s -> s.lowercase(Locale.US).contains(query) }
        }.forEach { proc ->
            out += SearchResultRow(
                id = proc.id,
                badge = "PROC • ${proc.category.uppercase(Locale.US)}",
                title = proc.title,
                quickLine = proc.indications,
                target = ReferenceSheetTarget.Proc(proc)
            )
        }
    }

    if (scopeSection == null || scopeSection == ReferenceSection.FIRE_HAZMAT) {
        FieldReferenceData.fireHazmatEntries.filter {
            it.title.lowercase(Locale.US).contains(query) ||
                it.summary.lowercase(Locale.US).contains(query) ||
                it.keyPoints.any { p -> p.lowercase(Locale.US).contains(query) }
        }.forEach { entry ->
            out += SearchResultRow(
                id = entry.id,
                badge = "FIRE/OPS • ${entry.categoryTag.uppercase(Locale.US)}",
                title = entry.title,
                quickLine = entry.summary,
                target = ReferenceSheetTarget.Guide(entry)
            )
        }
    }

    if (scopeSection == null || scopeSection == ReferenceSection.SAR_KNOTS) {
        FieldReferenceData.knots.filter {
            it.name.lowercase(Locale.US).contains(query) ||
                it.primaryUses.lowercase(Locale.US).contains(query) ||
                it.role.lowercase(Locale.US).contains(query)
        }.forEach { knot ->
            out += SearchResultRow(
                id = knot.id,
                badge = "KNOT • ${knot.strengthRetention}",
                title = knot.name,
                quickLine = knot.primaryUses,
                target = ReferenceSheetTarget.Knot(knot)
            )
        }
        FieldReferenceData.sarOpsEntries.filter {
            it.title.lowercase(Locale.US).contains(query) ||
                it.summary.lowercase(Locale.US).contains(query) ||
                it.keyPoints.any { p -> p.lowercase(Locale.US).contains(query) }
        }.forEach { entry ->
            out += SearchResultRow(
                id = entry.id,
                badge = "SAR • ${entry.categoryTag.uppercase(Locale.US)}",
                title = entry.title,
                quickLine = entry.summary,
                target = ReferenceSheetTarget.Guide(entry)
            )
        }
    }

    if (scopeSection == null || scopeSection == ReferenceSection.SURVIVAL) {
        FieldReferenceData.survivalEntries.filter {
            it.title.lowercase(Locale.US).contains(query) ||
                it.summary.lowercase(Locale.US).contains(query) ||
                it.keyPoints.any { p -> p.lowercase(Locale.US).contains(query) }
        }.forEach { entry ->
            out += SearchResultRow(
                id = entry.id,
                badge = "SURVIVAL • ${entry.categoryTag.uppercase(Locale.US)}",
                title = entry.title,
                quickLine = entry.summary,
                target = ReferenceSheetTarget.Guide(entry)
            )
        }
    }

    return out
}
