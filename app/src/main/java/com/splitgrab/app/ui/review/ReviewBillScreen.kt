package com.splitgrab.app.ui.review

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.splitgrab.app.AppContainer
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.Participant
import com.splitgrab.app.domain.model.RoundingMode
import com.splitgrab.app.domain.model.RupiahFormatter
import com.splitgrab.app.domain.model.SplitStrategy
import com.splitgrab.app.domain.parser.ReconciliationWarning
import com.splitgrab.app.ui.theme.DiscountGreen
import com.splitgrab.app.ui.theme.WarningAmberBg
import com.splitgrab.app.ui.theme.WarningAmberBorder
import com.splitgrab.app.ui.theme.WarningAmberText

private data class ItemDialogRequest(
    val existingItem: BillItem?,
    val defaultParticipantId: String?
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReviewBillScreen(
    container: AppContainer,
    scanSessionId: String?,
    existingBillId: String?,
    onBack: () -> Unit,
    onSavedAndContinue: (String) -> Unit
) {
    val vm: ReviewBillViewModel = viewModel(factory = ReviewBillViewModel.Factory(container))
    val state by vm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(scanSessionId, existingBillId) {
        vm.initialize(scanSessionId, existingBillId)
    }

    var itemDialogRequest by remember { mutableStateOf<ItemDialogRequest?>(null) }
    var editingParticipant by remember { mutableStateOf<Participant?>(null) }
    var showAddParticipantDialog by remember { mutableStateOf(false) }
    var editingAdjustment by remember { mutableStateOf<BillAdjustment?>(null) }
    var showAddAdjustmentDialog by remember { mutableStateOf(false) }
    var showAppendConfirmDialog by remember { mutableStateOf(false) }

    val appendPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = AppContainer.MAX_SCREENSHOTS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.appendImages(uris)
        }
    }

    val requestAppendScreenshots = {
        if (state.hasManualEdits) {
            showAppendConfirmDialog = true
        } else {
            appendPhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review & Koreksi Struk") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (state.canAppendScreenshots && !state.isLoading && state.bill != null) {
                        IconButton(onClick = requestAppendScreenshots) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Tambah Screenshot"
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            val bill = state.bill
            if (bill != null && !state.isLoading) {
                Surface(
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Total Split (${bill.participants.size} orang)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = RupiahFormatter.format(bill.calculatedGrandTotal),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            enabled = !state.isSaving && bill.participants.isNotEmpty(),
                            onClick = { vm.saveAndContinue(onSavedAndContinue) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (state.isSaving) "Menyimpan..." else "Hitung & Bagikan")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(state.progressMessage, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Diproses lokal dengan ML Kit — 100% gratis tanpa internet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            state.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(state.errorMessage!!, color = MaterialTheme.colorScheme.error)
                        Button(onClick = onBack) { Text("Kembali") }
                    }
                }
            }

            state.bill != null -> {
                val bill = state.bill!!
                val previewByParticipant = state.previewSummary?.breakdowns
                    ?.associateBy { it.participant.id }
                    .orEmpty()
                val mismatchParticipantIds = state.reconciliation.warnings
                    .filterIsInstance<ReconciliationWarning.ParticipantCountMismatch>()
                    .map { it.participantId }
                    .toSet()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Banner Validasi Matematis
                    item {
                        ReconciliationBanner(
                            warnings = state.reconciliation.warnings,
                            grandTotal = bill.calculatedGrandTotal,
                            canAppendScreenshots = state.canAppendScreenshots,
                            onAppendScreenshots = requestAppendScreenshots,
                            onQuickAddItem = {
                                itemDialogRequest = ItemDialogRequest(
                                    existingItem = null,
                                    defaultParticipantId = bill.participants.firstOrNull()?.id
                                )
                            }
                        )
                    }

                    // 2. Metadata Restoran
                    item {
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
                                OutlinedTextField(
                                    value = bill.merchantName,
                                    onValueChange = vm::updateMerchantName,
                                    label = { Text("Nama Restoran") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (bill.orderDateText.isNotBlank() || !bill.orderCode.isNullOrBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            bill.orderDateText.takeIf { it.isNotBlank() },
                                            bill.orderCode
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 3. Header Seksi Peserta & Pesanan
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Peserta & Pesanan (${bill.participants.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(onClick = { showAddParticipantDialog = true }) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah Orang")
                            }
                        }
                    }

                    // 4. Kartu per Peserta
                    items(bill.participants, key = { it.id }) { participant ->
                        val itemsForPerson = bill.items.filter { participant.id in it.assignedParticipantIds }
                        val previewTotal = previewByParticipant[participant.id]?.finalTotal ?: 0L
                        ParticipantReviewCard(
                            participant = participant,
                            items = itemsForPerson,
                            previewTotal = previewTotal,
                            hasCountWarning = participant.id in mismatchParticipantIds,
                            onEditParticipant = { editingParticipant = participant },
                            onAddItemForParticipant = {
                                itemDialogRequest = ItemDialogRequest(
                                    existingItem = null,
                                    defaultParticipantId = participant.id
                                )
                            },
                            onClickItem = { item ->
                                itemDialogRequest = ItemDialogRequest(
                                    existingItem = item,
                                    defaultParticipantId = participant.id
                                )
                            }
                        )
                    }

                    // 5. Seksi Biaya & Diskon (dengan 1-tap toggle Bagi Rata / Proporsional)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Diskon, Ongkir & Biaya",
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(onClick = { showAddAdjustmentDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah")
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Subtotal Item", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = RupiahFormatter.format(bill.calculatedSubtotal),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }

                                if (bill.adjustments.isEmpty()) {
                                    Text(
                                        text = "Tidak ada biaya tambahan atau diskon.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                    bill.adjustments.forEach { adj ->
                                        AdjustmentRow(
                                            adjustment = adj,
                                            onToggleStrategy = { vm.toggleAdjustmentStrategy(adj.id) },
                                            onEdit = { editingAdjustment = adj }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. Pembulatan Nominal
                    item {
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
                                Text("Pembulatan per Orang", style = MaterialTheme.typography.titleMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "Samakan harga (bulatkan ke atas)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Angka berkoma dibulatkan ke atas (+Rp1) agar pesanan sama dapat harga sama & Total Struk disembunyikan",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = bill.roundUpFractions,
                                        onCheckedChange = vm::updateRoundUpFractions
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RoundingMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = bill.roundingMode == mode,
                                            onClick = { vm.updateRoundingMode(mode) },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    // Dialog Konfirmasi Tambah Screenshot jika sudah ada edit manual
    if (showAppendConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showAppendConfirmDialog = false },
            title = { Text("Tambah Screenshot?") },
            text = {
                Text("Menambah screenshot akan memproses ulang hasil scan dan mengganti editan manual. Lanjutkan?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAppendConfirmDialog = false
                        appendPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Text("Lanjutkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAppendConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Dialog Edit / Tambah Item (termasuk pindah peserta & Shared Item!)
    itemDialogRequest?.let { req ->
        val bill = state.bill
        if (bill != null) {
            ItemEditorDialog(
                existingItem = req.existingItem,
                defaultParticipantId = req.defaultParticipantId,
                participants = bill.participants,
                onDismiss = { itemDialogRequest = null },
                onSave = { name, qty, price, selectedIds ->
                    vm.upsertItem(req.existingItem?.id, name, qty, price, selectedIds)
                    itemDialogRequest = null
                },
                onDelete = req.existingItem?.let { item ->
                    {
                        vm.deleteItem(item.id)
                        itemDialogRequest = null
                    }
                }
            )
        }
    }

    // Dialog Tambah Peserta
    if (showAddParticipantDialog) {
        ParticipantEditorDialog(
            initialName = "",
            initialIsHost = false,
            title = "Tambah Peserta",
            onDismiss = { showAddParticipantDialog = false },
            onSave = { name, isHost ->
                vm.addParticipant(name, isHost)
                showAddParticipantDialog = false
            },
            onDelete = null
        )
    }

    // Dialog Edit Peserta
    editingParticipant?.let { target ->
        ParticipantEditorDialog(
            initialName = target.name,
            initialIsHost = target.isHost,
            title = "Edit Peserta",
            onDismiss = { editingParticipant = null },
            onSave = { name, isHost ->
                vm.updateParticipant(target.id, name, isHost)
                editingParticipant = null
            },
            onDelete = {
                vm.deleteParticipant(target.id)
                editingParticipant = null
            }
        )
    }

    // Dialog Tambah Adjustment
    if (showAddAdjustmentDialog) {
        AdjustmentEditorDialog(
            existing = null,
            onDismiss = { showAddAdjustmentDialog = false },
            onSave = { label, amount, type, strategy ->
                vm.upsertAdjustment(null, label, amount, type, strategy)
                showAddAdjustmentDialog = false
            },
            onDelete = null
        )
    }

    // Dialog Edit Adjustment
    editingAdjustment?.let { target ->
        AdjustmentEditorDialog(
            existing = target,
            onDismiss = { editingAdjustment = null },
            onSave = { label, amount, type, strategy ->
                vm.upsertAdjustment(target.id, label, amount, type, strategy)
                editingAdjustment = null
            },
            onDelete = {
                vm.deleteAdjustment(target.id)
                editingAdjustment = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReconciliationBanner(
    warnings: List<ReconciliationWarning>,
    grandTotal: Long,
    canAppendScreenshots: Boolean,
    onAppendScreenshots: () -> Unit,
    onQuickAddItem: () -> Unit
) {
    if (warnings.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Cocok 100% dengan Subtotal & Total struk (${RupiahFormatter.format(grandTotal)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = WarningAmberBg,
            border = BorderStroke(1.dp, WarningAmberBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = WarningAmberText
                    )
                    Text(
                        text = "Perlu dicek sebelum dibagikan (${warnings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = WarningAmberText
                    )
                }
                warnings.forEach { w ->
                    Text(
                        text = "• ${w.detail}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarningAmberText
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canAppendScreenshots) {
                        Button(
                            onClick = onAppendScreenshots,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah Screenshot")
                        }
                    }
                    OutlinedButton(
                        onClick = onQuickAddItem,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah Item yang Terlewat")
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantReviewCard(
    participant: Participant,
    items: List<BillItem>,
    previewTotal: Long,
    hasCountWarning: Boolean,
    onEditParticipant: () -> Unit,
    onAddItemForParticipant: () -> Unit,
    onClickItem: (BillItem) -> Unit
) {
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
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(participant.name, style = MaterialTheme.typography.titleMedium)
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
                        if (hasCountWarning) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Jumlah hidangan berbeda",
                                tint = WarningAmberBorder,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "Estimasi bayar: ${RupiahFormatter.format(previewTotal)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(onClick = onEditParticipant) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Peserta", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onAddItemForParticipant) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Item", modifier = Modifier.size(20.dp))
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "Belum ada item — tap + untuk menambahkan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClickItem(item) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.quantity}x ${item.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (item.modifiers.isNotEmpty()) {
                                Text(
                                    text = item.modifiers.joinToString(", "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.isShared) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Shared (${item.assignedParticipantIds.size} orang)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = RupiahFormatter.format(item.totalPrice),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustmentRow(
    adjustment: BillAdjustment,
    onToggleStrategy: () -> Unit,
    onEdit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = adjustment.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            AssistChip(
                onClick = onToggleStrategy,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(adjustment.splitStrategy.label) }
            )
        }
        Text(
            text = RupiahFormatter.format(adjustment.amount),
            style = MaterialTheme.typography.titleMedium,
            color = if (adjustment.amount < 0L) DiscountGreen else MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemEditorDialog(
    existingItem: BillItem?,
    defaultParticipantId: String?,
    participants: List<Participant>,
    onDismiss: () -> Unit,
    onSave: (name: String, qty: Int, totalPrice: Long, assignedIds: List<String>) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(existingItem?.name.orEmpty()) }
    var qtyText by remember { mutableStateOf((existingItem?.quantity ?: 1).toString()) }
    var priceText by remember { mutableStateOf(existingItem?.totalPrice?.toString().orEmpty()) }
    var selectedIds by remember {
        mutableStateOf(
            existingItem?.assignedParticipantIds?.toSet()
                ?: setOfNotNull(defaultParticipantId ?: participants.firstOrNull()?.id)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingItem == null) "Tambah Item" else "Edit Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Menu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter(Char::isDigit) },
                        label = { Text("Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(84.dp)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit) },
                        label = { Text("Harga Baris (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Pemilik Item (pilih >1 orang untuk Shared Item):",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    participants.forEach { p ->
                        val isSelected = p.id in selectedIds
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedIds = if (isSelected) {
                                    if (selectedIds.size > 1) selectedIds - p.id else selectedIds
                                } else {
                                    selectedIds + p.id
                                }
                            },
                            label = { Text(p.name) }
                        )
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Hapus Item", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            val parsedPrice = priceText.toLongOrNull()
            val parsedQty = qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1
            TextButton(
                enabled = name.isNotBlank() && parsedPrice != null && selectedIds.isNotEmpty(),
                onClick = { onSave(name, parsedQty, parsedPrice!!, selectedIds.toList()) }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ParticipantEditorDialog(
    initialName: String,
    initialIsHost: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onSave: (name: String, isHost: Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initialName) }
    var isHost by remember { mutableStateOf(initialIsHost) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Peserta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isHost, onCheckedChange = { isHost = it })
                    Text("Tandai sebagai Ketua Grup (Host)")
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Hapus Peserta", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name, isHost) }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdjustmentEditorDialog(
    existing: BillAdjustment?,
    onDismiss: () -> Unit,
    onSave: (label: String, rawAmount: Long, type: AdjustmentType, strategy: SplitStrategy) -> Unit,
    onDelete: (() -> Unit)?
) {
    var label by remember { mutableStateOf(existing?.label.orEmpty()) }
    var amountText by remember {
        mutableStateOf(existing?.amount?.let { kotlin.math.abs(it).toString() }.orEmpty())
    }
    var type by remember { mutableStateOf(existing?.type ?: AdjustmentType.SERVICE_FEE) }
    var strategy by remember { mutableStateOf(existing?.splitStrategy ?: type.defaultSplitStrategy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Biaya / Diskon" else "Edit Biaya / Diskon") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nama (mis. Ongkir, Tip, Promo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text("Nominal (Rp, tanpa tanda minus)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Jenis:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdjustmentType.entries.forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = {
                                type = option
                                if (existing == null) strategy = option.defaultSplitStrategy
                            },
                            label = { Text(option.displayLabel) }
                        )
                    }
                }
                Text("Cara Pembagian:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SplitStrategy.entries.forEach { s ->
                        FilterChip(
                            selected = strategy == s,
                            onClick = { strategy = s },
                            label = { Text(s.label) }
                        )
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Hapus Komponen", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            val parsedAmount = amountText.toLongOrNull()
            TextButton(
                enabled = label.isNotBlank() && parsedAmount != null && parsedAmount > 0L,
                onClick = { onSave(label, parsedAmount!!, type, strategy) }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
