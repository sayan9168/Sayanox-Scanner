package com.sayanox.scanner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sayanox.scanner.domain.ScanHistoryEntry
import com.sayanox.scanner.ui.ScannerViewModel
import com.sayanox.scanner.ui.components.NeonCard
import com.sayanox.scanner.ui.components.SectionHeader
import com.sayanox.scanner.ui.components.StatChip
import com.sayanox.scanner.ui.theme.DarkBackground
import com.sayanox.scanner.ui.theme.NeonCyan
import com.sayanox.scanner.ui.theme.NeonGreen
import com.sayanox.scanner.ui.theme.NeonMagenta
import com.sayanox.scanner.ui.theme.TextMuted
import com.sayanox.scanner.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: ScannerViewModel = viewModel()
) {
    val history by viewModel.history.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "SCAN HISTORY",
                        style = MaterialTheme.typography.titleLarge,
                        color = NeonMagenta,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearHistory() }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear history",
                                tint = TextSecondary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (history.isEmpty()) {
                Spacer(Modifier.height(48.dp))
                Text(
                    text = "NO SCANS YET",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextMuted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Finished scans are saved here automatically — tap an entry to reload its target and profile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(32.dp))
                return@Column
            }

            Spacer(Modifier.height(8.dp))
            SectionHeader("RECENT SCANS (${history.size})")
            Text(
                text = "Kept for the last 20 scans. Tap to restore.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            history.forEach { entry ->
                HistoryRow(entry) { viewModel.applyHistoryEntry(entry) }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun HistoryRow(
    entry: ScanHistoryEntry,
    onClick: () -> Unit
) {
    NeonCard(
        borderColor = NeonMagenta.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.target,
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = entry.formattedTime(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(label = "PROFILE", value = entry.profileName, accent = NeonMagenta, modifier = Modifier.weight(1.4f))
                StatChip(label = "OPEN", value = "${entry.openCount}", accent = NeonGreen, modifier = Modifier.weight(0.8f))
                StatChip(label = "PORTS", value = "${entry.totalPorts}", accent = NeonCyan, modifier = Modifier.weight(0.8f))
            }

            if (entry.openPorts.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.openPortsPreview(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
