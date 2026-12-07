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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sayanox.scanner.ui.ScannerViewModel
import com.sayanox.scanner.ui.components.NeonCard
import com.sayanox.scanner.ui.components.NeonProgressBar
import com.sayanox.scanner.ui.components.SectionHeader
import com.sayanox.scanner.ui.components.StatChip
import com.sayanox.scanner.ui.theme.DarkBackground
import com.sayanox.scanner.ui.theme.NeonCyan
import com.sayanox.scanner.ui.theme.NeonGreen
import com.sayanox.scanner.ui.theme.NeonMagenta
import com.sayanox.scanner.ui.theme.TextMuted
import com.sayanox.scanner.ui.theme.TextPrimary
import com.sayanox.scanner.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanScreen(
    viewModel: ScannerViewModel = viewModel()
) {
    val lan by viewModel.lan.collectAsState()
    val localIp by viewModel.localIp.collectAsState()
    val session by viewModel.session.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "LAN DISCOVERY",
                        style = MaterialTheme.typography.titleLarge,
                        color = NeonGreen,
                        fontWeight = FontWeight.Bold
                    )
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
            NeonCard(
                borderColor = NeonCyan.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    SectionHeader("THIS DEVICE")
                    Text(
                        text = localIp ?: "detecting…",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "TCP ping sweep of your /24 subnet — no root, no ICMP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            SectionHeader("SWEEP")
            Text(
                text = "Probes ports 80, 443, 22, 445, 3389 on every host (1–254) with 400 ms timeout. Hosts that answer at least one probe are listed as alive.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.startLanDiscovery() },
                    enabled = !lan.isRunning,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonGreen,
                        contentColor = DarkBackground,
                        disabledContainerColor = NeonGreen.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text(" START SWEEP", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { viewModel.stopLanDiscovery() },
                    enabled = lan.isRunning,
                    modifier = Modifier.weight(0.7f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonMagenta,
                        contentColor = Color.White,
                        disabledContainerColor = NeonMagenta.copy(alpha = 0.25f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Text(" STOP")
                }
            }

            if (lan.isRunning || lan.hosts.isNotEmpty() || lan.error != null) {
                Spacer(Modifier.height(20.dp))
                SectionHeader("SWEEP STATUS")
                NeonProgressBar(
                    progress = if (lan.isRunning || lan.hosts.isNotEmpty()) lan.checked / 253f else 0f,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatChip(label = "CHECKED", value = "${lan.checked}/253", accent = NeonCyan, modifier = Modifier.weight(1f))
                    StatChip(label = "ALIVE", value = "${lan.alive}", accent = NeonGreen, modifier = Modifier.weight(1f))
                }
            }

            lan.error?.let { err ->
                Spacer(Modifier.height(12.dp))
                Text("⚠ $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            if (lan.hosts.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                SectionHeader("ALIVE HOSTS (${lan.hosts.size})")

                lan.hosts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { host ->
                            HostChip(
                                ip = host,
                                isTarget = session.target == host,
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.updateTarget(host) }
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tap a host to load it as the scan target on the SCAN tab.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun HostChip(
    ip: String,
    isTarget: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NeonCard(
        borderColor = if (isTarget) NeonCyan else NeonGreen.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = ip,
                style = MaterialTheme.typography.titleMedium,
                color = if (isTarget) NeonCyan else TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isTarget) "TARGET" else "TAP TO TARGET",
                style = MaterialTheme.typography.labelSmall,
                color = if (isTarget) NeonCyan else TextMuted
            )
        }
    }
}
