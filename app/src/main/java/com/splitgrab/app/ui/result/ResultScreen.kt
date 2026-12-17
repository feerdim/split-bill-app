package com.splitgrab.app.ui.result

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splitgrab.app.AppContainer
import com.splitgrab.app.domain.calculator.SplitBillCalculator
import com.splitgrab.app.domain.model.ParticipantSplitBreakdown
import com.splitgrab.app.domain.model.PaymentProfile
import com.splitgrab.app.domain.model.RupiahFormatter
import com.splitgrab.app.export.WhatsAppTextFormatter
import com.splitgrab.app.ui.theme.DiscountGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    container: AppContainer,
    billId: String,
    onBack: () -> Unit,
    onEditBill: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val bill by container.billRepository.observeBill(billId).collectAsStateWithLifecycle(initialValue = null)
    val profile by container.paymentProfileStore.profileFlow.collectAsStateWithLifecycle(initialValue = PaymentProfile())

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var detailedMode by remember { mutableStateOf(false) }
    var initializedDetailPref by remember { mutableStateOf(false) }
    var isExportingPng by remember { mutableStateOf(false) }

    LaunchedEffect(profile.defaultDetailedShare) {
        if (!initializedDetailPref) {
            detailedMode = profile.defaultDetailedShare
            initializedDetailPref = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Hasil Split Bill") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onEditBill(billId) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit Bill")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = "Info Rekening")
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentBill = bill
        if (currentBill == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val summary = remember(currentBill) { SplitBillCalculator.calculate(currentBill) }
        val paidCount = summary.breakdowns.count { it.participant.isPaid }
        val totalCount = summary.breakdowns.size

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = currentBill.merchantName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (currentBill.orderDateText.isNotBlank()) {
                            Text(
                                text = currentBill.orderDateText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (!currentBill.roundUpFractions) {
                                Column {
                                    Text(
                                        text = "Total Struk",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                    )
                                    Text(
                                        text = RupiahFormatter.format(summary.calculatedGrandTotal),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            } else {
                                Text(
                                    text = "${currentBill.participants.size} Peserta",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Text(
                                    text = "$paidCount / $totalCount Lunas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (!currentBill.roundUpFractions && summary.roundingDelta != 0L) {
                            Text(
                                text = "Pembulatan ${currentBill.roundingMode.label}: Total tagihan ${RupiahFormatter.format(summary.totalBilled)} (${RupiahFormatter.format(summary.roundingDelta, showPlusSign = true)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Toggle cepat Samakan Harga (bulatkan ke atas) & Sembunyikan Total Struk
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Samakan harga (bulatkan ke atas)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Bulatkan koma ke atas (+Rp1) & sembunyikan Total Struk",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentBill.roundUpFractions,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    container.billRepository.updateRoundUpFractions(currentBill.id, checked)
                                }
                            }
                        )
                    }
                }
            }

            // Action Buttons (Copy WA, Share WA, Export PNG)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Format Teks:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = !detailedMode,
                            onClick = { detailedMode = false },
                            label = { Text("Ringkas") }
                        )
                        FilterChip(
                            selected = detailedMode,
                            onClick = { detailedMode = true },
                            label = { Text("Detail Menu") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = WhatsAppTextFormatter.format(summary, profile, detailedMode)
                                copyToClipboard(context, text)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Teks tagihan disalin ke clipboard")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }

                        Button(
                            onClick = {
                                val text = WhatsAppTextFormatter.format(summary, profile, detailedMode)
                                sharePlainText(context, text)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share WA")
                        }
                    }

                    OutlinedButton(
                        enabled = !isExportingPng,
                        onClick = {
                            scope.launch {
                                isExportingPng = true
                                try {
                                    val uri = container.receiptImageExporter.exportToShareUri(
                                        summary = summary,
                                        paymentProfile = profile,
                                        includeQris = true
                                    )
                                    shareImageUri(context, uri)
                                } catch (e: Exception) {
                                    snackbarHostState.showSnackbar("Gagal export gambar: ${e.message}")
                                } finally {
                                    isExportingPng = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isExportingPng) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (profile.qrisImagePath != null) {
                                "Export & Share Kartu Gambar (+ QRIS)"
                            } else {
                                "Export & Share Kartu Gambar (PNG)"
                            }
                        )
                    }
                }
            }

            // Checklist Peserta
            item {
                Text(
                    text = "Rincian & Status Pembayaran",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(summary.breakdowns, key = { it.participant.id }) { breakdown ->
                ParticipantResultCard(
                    breakdown = breakdown,
                    onTogglePaid = { checked ->
                        scope.launch {
                            container.billRepository.toggleParticipantPaid(
                                participantId = breakdown.participant.id,
                                isPaid = checked
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ParticipantResultCard(
    breakdown: ParticipantSplitBreakdown,
    onTogglePaid: (Boolean) -> Unit
) {
    val participant = breakdown.participant
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = participant.isPaid,
                    onCheckedChange = onTogglePaid
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = participant.name,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (participant.isHost) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Ketua Grup",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (participant.isPaid) "Sudah bayar" else "Belum bayar",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (participant.isPaid) DiscountGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = RupiahFormatter.format(breakdown.finalTotal),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            for (itemShare in breakdown.itemShares) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val qtyPrefix = if (itemShare.item.quantity > 1) "${itemShare.item.quantity}x " else ""
                    val sharedTag = if (itemShare.sharedWithCount > 1) " (bagi ${itemShare.sharedWithCount})" else ""
                    Text(
                        text = "$qtyPrefix${itemShare.item.name}$sharedTag",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = RupiahFormatter.format(itemShare.shareAmount),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (breakdown.discountTotal < 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Diskon / Promo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DiscountGreen
                    )
                    Text(
                        text = RupiahFormatter.format(breakdown.discountTotal),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DiscountGreen
                    )
                }
            }

            if (breakdown.feeTotal > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Ongkir & Biaya Lainnya",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = RupiahFormatter.format(breakdown.feeTotal, showPlusSign = true),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("SplitGrab Tagihan", text))
}

private fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan tagihan ke..."))
}

private fun shareImageUri(context: Context, uri: android.net.Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan kartu tagihan..."))
}
