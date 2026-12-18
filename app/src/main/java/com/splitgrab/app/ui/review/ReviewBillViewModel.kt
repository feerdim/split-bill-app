package com.splitgrab.app.ui.review

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.splitgrab.app.AppContainer
import com.splitgrab.app.domain.calculator.SplitBillCalculator
import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.Participant
import com.splitgrab.app.domain.model.RoundingMode
import com.splitgrab.app.domain.model.SplitBillSummary
import com.splitgrab.app.domain.model.SplitStrategy
import com.splitgrab.app.domain.parser.OcrPage
import com.splitgrab.app.domain.parser.PageGap
import com.splitgrab.app.domain.parser.ReceiptReconciler
import com.splitgrab.app.domain.parser.ReconciliationReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

data class ReviewUiState(
    val isLoading: Boolean = true,
    val progressMessage: String = "Mempersiapkan gambar...",
    val errorMessage: String? = null,
    val tilesProcessed: Int = 0,
    val pagesScanned: Int = 0,
    val canAppendScreenshots: Boolean = false,
    val hasManualEdits: Boolean = false,
    val bill: ParsedBill? = null,
    val reconciliation: ReconciliationReport = ReconciliationReport(emptyList()),
    val previewSummary: SplitBillSummary? = null,
    val isSaving: Boolean = false
)

class ReviewBillViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private var initializedKey: String? = null
    private var scannedPages: List<OcrPage> = emptyList()
    private var currentPageGaps: List<PageGap> = emptyList()
    private var isScanSession: Boolean = false

    fun initialize(scanSessionId: String?, existingBillId: String?) {
        val key = "${scanSessionId.orEmpty()}|${existingBillId.orEmpty()}"
        if (initializedKey == key) return
        initializedKey = key

        viewModelScope.launch {
            if (existingBillId != null) {
                loadExistingBill(existingBillId)
            } else if (scanSessionId != null) {
                val uris = container.getScanSession(scanSessionId)
                if (uris.isNullOrEmpty()) {
                    _uiState.value = ReviewUiState(
                        isLoading = false,
                        errorMessage = "Tidak ada screenshot yang dipilih."
                    )
                } else {
                    scanImages(uris)
                }
            } else {
                _uiState.value = ReviewUiState(
                    isLoading = false,
                    errorMessage = "Tidak ada gambar atau bill yang dipilih."
                )
            }
        }
    }

    private suspend fun loadExistingBill(billId: String) {
        isScanSession = false
        scannedPages = emptyList()
        currentPageGaps = emptyList()
        _uiState.value = ReviewUiState(isLoading = true, progressMessage = "Memuat tagihan...")
        val bill = container.billRepository.getBill(billId)
        if (bill == null) {
            _uiState.value = ReviewUiState(isLoading = false, errorMessage = "Tagihan tidak ditemukan.")
        } else {
            publishBill(
                bill = bill,
                tilesProcessed = 0,
                pagesScanned = 0,
                hasManualEdits = false
            )
        }
    }

    private suspend fun scanImages(uris: List<Uri>) {
        isScanSession = true
        _uiState.value = ReviewUiState(
            isLoading = true,
            progressMessage = if (uris.size == 1) {
                "Membaca screenshot..."
            } else {
                "Mengurutkan & membaca ${uris.size} screenshot..."
            }
        )
        try {
            val sortedUris = container.screenshotMetadataSorter.sortChronologically(uris)
            val pages = container.ocrEngine.recognizeMultipleFromUris(sortedUris) { currentImage, totalImages, currentTile, totalTiles ->
                val message = if (totalImages == 1) {
                    "Membaca teks bagian $currentTile dari $totalTiles (100% offline)..."
                } else {
                    "Membaca screenshot $currentImage dari $totalImages (100% offline)..."
                }
                _uiState.update { it.copy(progressMessage = message) }
            }
            scannedPages = pages
            mergeAndPublishScannedPages()
        } catch (e: Exception) {
            _uiState.value = ReviewUiState(
                isLoading = false,
                errorMessage = "Gagal memproses screenshot: ${e.message ?: "Kesalahan tidak diketahui"}"
            )
        }
    }

    fun appendImages(newUris: List<Uri>) {
        if (!isScanSession || newUris.isEmpty()) return
        val existingIds = scannedPages.map { it.pageId }.toSet()
        val remainingSlots = (AppContainer.MAX_SCREENSHOTS - scannedPages.size).coerceAtLeast(0)
        if (remainingSlots == 0) return

        val filteredUris = newUris
            .distinctBy { it.toString() }
            .filterNot { it.toString() in existingIds }
            .take(remainingSlots)
        if (filteredUris.isEmpty()) return

        val previousState = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    progressMessage = "Menambahkan ${filteredUris.size} screenshot..."
                )
            }
            try {
                val sortedNew = container.screenshotMetadataSorter.sortChronologically(filteredUris)
                val newPages = container.ocrEngine.recognizeMultipleFromUris(
                    uris = sortedNew,
                    startIndex = scannedPages.size
                ) { currentImage, totalImages, _, _ ->
                    _uiState.update {
                        it.copy(progressMessage = "Menambahkan screenshot $currentImage dari $totalImages (100% offline)...")
                    }
                }
                scannedPages = scannedPages + newPages
                mergeAndPublishScannedPages()
            } catch (e: Exception) {
                _uiState.value = previousState.copy(
                    isLoading = false,
                    errorMessage = "Gagal menambahkan screenshot: ${e.message ?: "Kesalahan tidak diketahui"}"
                )
            }
        }
    }

    private suspend fun mergeAndPublishScannedPages() {
        val profile = container.paymentProfileStore.profileFlow.first()
        val mergeResult = container.multiPageMerger.merge(scannedPages)
        scannedPages = mergeResult.orderedPages
        currentPageGaps = mergeResult.gaps

        val parsed = container.parser.parse(
            rawLines = mergeResult.mergedLines,
            selfDisplayName = profile.userDisplayName
        ).copy(
            roundingMode = profile.defaultRoundingMode,
            roundUpFractions = profile.defaultRoundUpFractions
        )
        publishBill(
            bill = parsed,
            tilesProcessed = mergeResult.orderedPages.size,
            pagesScanned = mergeResult.orderedPages.size,
            hasManualEdits = false
        )
    }

    private fun publishBill(
        bill: ParsedBill,
        tilesProcessed: Int = _uiState.value.tilesProcessed,
        pagesScanned: Int = _uiState.value.pagesScanned,
        hasManualEdits: Boolean = _uiState.value.hasManualEdits
    ) {
        val report = ReceiptReconciler.reconcile(bill, currentPageGaps)
        val summary = SplitBillCalculator.calculate(bill)
        _uiState.value = ReviewUiState(
            isLoading = false,
            errorMessage = null,
            tilesProcessed = tilesProcessed,
            pagesScanned = pagesScanned,
            canAppendScreenshots = isScanSession && scannedPages.size < AppContainer.MAX_SCREENSHOTS,
            hasManualEdits = hasManualEdits,
            bill = bill,
            reconciliation = report,
            previewSummary = summary
        )
    }

    private fun updateBill(transform: (ParsedBill) -> ParsedBill) {
        val current = _uiState.value.bill ?: return
        publishBill(transform(current), hasManualEdits = true)
    }

    fun updateMerchantName(name: String) {
        _uiState.update { state ->
            val currentBill = state.bill ?: return@update state
            val updatedBill = currentBill.copy(merchantName = name)
            state.copy(
                bill = updatedBill,
                hasManualEdits = true,
                previewSummary = state.previewSummary?.copy(bill = updatedBill)
            )
        }
    }

    fun updateRoundingMode(mode: RoundingMode) {
        updateBill { it.copy(roundingMode = mode) }
    }

    fun updateRoundUpFractions(enabled: Boolean) {
        updateBill { it.copy(roundUpFractions = enabled) }
    }

    fun addParticipant(name: String, isHost: Boolean = false) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val newParticipant = Participant(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            isHost = isHost,
            isPaid = isHost
        )
        updateBill { bill ->
            val updatedList = if (isHost) {
                bill.participants.map { it.copy(isHost = false) } + newParticipant
            } else {
                bill.participants + newParticipant
            }
            bill.copy(participants = updatedList)
        }
    }

    fun updateParticipant(participantId: String, newName: String, isHost: Boolean) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        updateBill { bill ->
            val updated = bill.participants.map { p ->
                when {
                    p.id == participantId -> p.copy(
                        name = trimmed,
                        isHost = isHost,
                        isPaid = if (isHost) true else p.isPaid
                    )
                    isHost -> p.copy(isHost = false)
                    else -> p
                }
            }
            bill.copy(participants = updated)
        }
    }

    fun deleteParticipant(participantId: String) {
        updateBill { bill ->
            val remainingParticipants = bill.participants.filterNot { it.id == participantId }
            val updatedItems = bill.items.mapNotNull { item ->
                val remainingOwners = item.assignedParticipantIds.filterNot { it == participantId }
                if (remainingOwners.isEmpty()) null else item.copy(assignedParticipantIds = remainingOwners)
            }
            bill.copy(participants = remainingParticipants, items = updatedItems)
        }
    }

    fun upsertItem(
        itemId: String?,
        name: String,
        quantity: Int,
        totalPrice: Long,
        assignedParticipantIds: List<String>
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || totalPrice < 0L || assignedParticipantIds.isEmpty()) return

        updateBill { bill ->
            if (itemId == null) {
                val newItem = BillItem(
                    id = UUID.randomUUID().toString(),
                    name = trimmed,
                    quantity = quantity.coerceAtLeast(1),
                    totalPrice = totalPrice,
                    assignedParticipantIds = assignedParticipantIds.distinct()
                )
                bill.copy(items = bill.items + newItem)
            } else {
                bill.copy(
                    items = bill.items.map { item ->
                        if (item.id == itemId) {
                            item.copy(
                                name = trimmed,
                                quantity = quantity.coerceAtLeast(1),
                                totalPrice = totalPrice,
                                assignedParticipantIds = assignedParticipantIds.distinct()
                            )
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    fun deleteItem(itemId: String) {
        updateBill { bill ->
            bill.copy(items = bill.items.filterNot { it.id == itemId })
        }
    }

    fun toggleAdjustmentStrategy(adjustmentId: String) {
        updateBill { bill ->
            bill.copy(
                adjustments = bill.adjustments.map { adj ->
                    if (adj.id == adjustmentId) {
                        val next = if (adj.splitStrategy == SplitStrategy.EQUAL) {
                            SplitStrategy.PROPORTIONAL
                        } else {
                            SplitStrategy.EQUAL
                        }
                        adj.copy(splitStrategy = next)
                    } else {
                        adj
                    }
                }
            )
        }
    }

    fun upsertAdjustment(
        adjustmentId: String?,
        label: String,
        rawAmount: Long,
        type: AdjustmentType,
        strategy: SplitStrategy
    ) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        val signedAmount = if (type.isDiscount) -abs(rawAmount) else abs(rawAmount)

        updateBill { bill ->
            if (adjustmentId == null) {
                val newAdj = BillAdjustment(
                    id = UUID.randomUUID().toString(),
                    label = trimmed,
                    amount = signedAmount,
                    type = type,
                    splitStrategy = strategy
                )
                bill.copy(adjustments = bill.adjustments + newAdj)
            } else {
                bill.copy(
                    adjustments = bill.adjustments.map { adj ->
                        if (adj.id == adjustmentId) {
                            adj.copy(
                                label = trimmed,
                                amount = signedAmount,
                                type = type,
                                splitStrategy = strategy
                            )
                        } else {
                            adj
                        }
                    }
                )
            }
        }
    }

    fun deleteAdjustment(adjustmentId: String) {
        updateBill { bill ->
            bill.copy(adjustments = bill.adjustments.filterNot { it.id == adjustmentId })
        }
    }

    fun saveAndContinue(onSaved: (String) -> Unit) {
        val bill = _uiState.value.bill ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            container.billRepository.saveBill(bill)
            _uiState.update { it.copy(isSaving = false) }
            onSaved(bill.id)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReviewBillViewModel(container) as T
        }
    }
}
