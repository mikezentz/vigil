package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AgiProgressReport
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatDomain
import com.example.domain.util.UnitFormatter
import com.example.ui.components.HazardCard
import com.example.ui.components.icon

@Composable
fun HazardsFeedScreen(
    snapshot: SituationalSnapshot,
    useImperial: Boolean,
    selectedCategory: HazardCategory?,
    selectedDomain: ThreatDomain?,
    onSelectCategory: (HazardCategory?) -> Unit,
    onSelectDomain: (ThreatDomain?) -> Unit,
    onHazardClick: (HazardEvent) -> Unit,
    onOpenAgiWatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredHazards = remember(snapshot.hazards, selectedCategory, selectedDomain) {
        when {
            selectedDomain != null -> snapshot.hazards.filter { it.category in selectedDomain.categories }
            selectedCategory != null -> snapshot.hazards.filter { it.category == selectedCategory }
            else -> snapshot.hazards
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = selectedDomain?.title?.uppercase() ?: "MULTI-DOMAIN THREAT FEED",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${filteredHazards.size} signal${if (filteredHazards.size == 1) "" else "s"} near ${snapshot.location.displayName}",
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedDomain == null && selectedCategory == null,
                        onClick = {
                            onSelectDomain(null)
                            onSelectCategory(null)
                        },
                        label = { Text("All (${snapshot.hazards.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "All domains",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_all")
                    )
                }
                items(ThreatDomain.entries) { domain ->
                    val count = snapshot.hazards.count { it.category in domain.categories }
                    FilterChip(
                        selected = selectedDomain == domain,
                        onClick = { onSelectDomain(domain) },
                        label = { Text("${domain.title} ($count)") },
                        leadingIcon = {
                            Icon(
                                imageVector = domain.icon(),
                                contentDescription = domain.title,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_${domain.name}")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (selectedDomain == ThreatDomain.AGI_SI || (selectedDomain == null && selectedCategory == null && snapshot.agiProgress != null)) {
                    item(key = "agi_watch_banner") {
                        AgiThreatMonitorBanner(
                            agiProgress = snapshot.agiProgress,
                            onOpenAgiWatch = onOpenAgiWatch
                        )
                    }
                }

                if (filteredHazards.isEmpty() && selectedDomain != ThreatDomain.AGI_SI) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = "No hazards",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "No Active Signals in This Domain",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Monitored open-source feeds show 0 active advisories for this domain within ${UnitFormatter.formatDistanceKm(snapshot.radiusKm.toDouble(), useImperial)}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredHazards, key = { it.id }) { hazard ->
                        HazardCard(
                            hazard = hazard,
                            useImperial = useImperial,
                            onClick = { onHazardClick(hazard) }
                        )
                    }
                }

                item {
                    LocalSafetyPortalsCard()
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun LocalSafetyPortalsCard() {
    val context = LocalContext.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "PUBLIC SAFETY & REGISTRY PORTALS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Municipal crime blotters and statutory offender registries do not offer a universal unauthenticated open-source API. Open official public lookup portals directly:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PortalButton(
                    label = "AMBER Alerts",
                    url = "https://www.missingkids.org/gethelpnow/amber",
                    onOpen = { uri ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                    modifier = Modifier.weight(1f)
                )
                PortalButton(
                    label = "NSOPW Lookup",
                    url = "https://www.nsopw.gov/",
                    onOpen = { uri ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            PortalButton(
                label = "Local Crime Map (CrimeMapping)",
                url = "https://www.crimemapping.com/",
                onOpen = { uri ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PortalButton(
    label: String,
    url: String,
    onOpen: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = { onOpen(Uri.parse(url)) },
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = label,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun AgiThreatMonitorBanner(
    agiProgress: AgiProgressReport?,
    onOpenAgiWatch: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agi_threat_monitor_banner")
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = "AGI / SI Monitor",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "MONITORED THREAT • AGI / SI HORIZON",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = agiProgress?.summaryLabel ?: "Tracking frontier models, Manifold odds & arXiv",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onOpenAgiWatch,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Inspect")
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open AGI/SI breakdown",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
