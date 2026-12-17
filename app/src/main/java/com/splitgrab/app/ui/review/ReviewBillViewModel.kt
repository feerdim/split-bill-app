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

    fun initialize(imageUri: Uri?, existingBillId: String?) {
        val key = "${imageUri?.toString().orEmpty()}|${existingBillId.orEmpty()}"
        if (initializedKey == key) return
        initializedKey = key

        viewModelScope.launch {
            if (existingBillId != null) {
                loadExistingBill(existingBillId)
            } else if (imageUri != null) {
                scanImage(imageUri)
            } else {
                _uiState.value = ReviewUiState(
                    isLoading = false,
                    errorMessage = "Tidak ada gambar atau bill yang dipilih."
                )
            }
        }
    }

    private suspend fun loadExistingBill(billId: String) {
        _uiState.value = ReviewUiState(isLoading = true, progressMessage = "Memuat tagihan...")
        val bill = container.billRepository.getBill(billId)
        if (bill == null) {
            _uiState.value = ReviewUiState(isLoading = false, errorMessage = "Tagihan tidak ditemukan.")
        } else {
            publishBill(bill, tilesProcessed = 0)
        }
    }

    private suspend fun scanImage(imageUri: Uri) {
        _uiState.value = ReviewUiState(isLoading = true, progressMessage = "Membaca long screenshot...")
        try {
            val profile = container.paymentProfileStore.profileFlow.first()
            val ocrResult = container.ocrEngine.recognizeFromUri(imageUri) { current, total ->
                _uiState.update {
                    it.copy(progressMessage = "Membaca teks bagian $current dari $total (100% offline)...")
                }
            }
            val parsed = container.parser.parse(
                rawLines = ocrResult.lines,
                selfDisplayName = profile.userDisplayName
            ).copy(
                roundingMode = profile.defaultRoundingMode,
                roundUpFractions = profile.defaultRoundUpFractions
            )
            publishBill(parsed, tilesProcessed = ocrResult.tilesProcessed)
        } catch (e: Exception) {
            _uiState.value = ReviewUiState(
                isLoading = false,
                errorMessage = "Gagal memproses screenshot: ${e.message ?: "Kesalahan tidak diketahui"}"
            )
        }
    }

    private fun publishBill(bill: ParsedBill, tilesProcessed: Int = _uiState.value.tilesProcessed) {
        val report = ReceiptReconciler.reconcile(bill)
        val summary = SplitBillCalculator.calculate(bill)
        _uiState.value = ReviewUiState(
            isLoading = false,
            errorMessage = null,
            tilesProcessed = tilesProcessed,
            bill = bill,
            reconciliation = report,
            previewSummary = summary
        )
    }

    private fun updateBill(transform: (ParsedBill) -> ParsedBill) {
        val current = _uiState.value.bill ?: return
        publishBill(transform(current))
    }

    fun updateMerchantName(name: String) {
        _uiState.update { state ->
            val currentBill = state.bill ?: return@update state
            val updatedBill = currentBill.copy(merchantName = name)
            state.copy(
                bill = updatedBill,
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
