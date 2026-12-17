package com.splitgrab.app.domain.parser

import com.splitgrab.app.domain.model.AdjustmentType
import com.splitgrab.app.domain.model.BillAdjustment
import com.splitgrab.app.domain.model.BillItem
import com.splitgrab.app.domain.model.ParsedBill
import com.splitgrab.app.domain.model.Participant
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

/**
 * Spatial state-machine parser khusus long screenshot GrabFood Group Order (ID & EN).
 *
 * Mampu menangani:
 * - Pengelompokan otomatis peserta dari header `<Nama>: <N> hidangan` / `<Nama> (Ketua grup): <N> hidangan`
 * - Tata letak 3 kolom (qty kiri, nama menu + modifier tengah, harga kanan)
 * - Duplikasi sticky header tanggal akibat Android scrolling screenshot
 * - Multiple stacked promos (membedakan Diskon Ongkir vs Diskon Pesanan/Grup)
 * - Sanitasi ikon dompet/pembayaran di sebelah `Total Harga` (mis. `O Rp187.260`)
 */
class GrabFoodGroupOrderParser(
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private enum class Section { HEADER, ITEMS, SUMMARY, DONE }

    private data class VisualRow(
        val cells: List<OcrLine>
    ) {
        val fullText: String = cells.joinToString(" ") { it.text.trim() }.trim()
        val top: Float = cells.minOf { it.top }
        val bottom: Float = cells.maxOf { it.bottom }
        val centerY: Float = (top + bottom) / 2f
        val leftMost: Float = cells.minOf { it.left }
        val rightMost: Float = cells.maxOf { it.right }
    }

    fun parse(rawLines: List<OcrLine>, selfDisplayName: String = ""): ParsedBill {
        val trimmedSelfName = selfDisplayName.trim()
        val mergedLines = OcrLineMerger.mergeAndDeduplicate(rawLines)
        val rows = groupIntoVisualRows(mergedLines)

        var section = Section.HEADER
        var merchantName = ""
        var orderDateText = ""
        var orderCode: String? = null
        var ocrSubtotal: Long? = null
        var ocrGrandTotal: Long? = null

        val participants = mutableListOf<Participant>()
        val items = mutableListOf<BillItem>()
        val adjustments = mutableListOf<BillAdjustment>()

        var currentParticipant: Participant? = null
        var lastItemIndex: Int = -1

        for (index in rows.indices) {
            if (section == Section.DONE) break
            val row = rows[index]
            val text = row.fullText
            if (text.isBlank()) continue

            // Tangkap tanggal pertama lalu abaikan duplikasi sticky header di tengah screenshot
            if (DATE_HEADER_REGEX.matches(text)) {
                if (orderDateText.isEmpty()) {
                    orderDateText = text
                }
                continue
            }

            if (isGlobalNoiseRow(text, row)) {
                continue
            }

            // Deteksi batas berhenti di bawah Total Harga
            if (isStopFooter(text)) {
                section = Section.DONE
                break
            }

            // Deteksi metadata di bagian HEADER
            if (section == Section.HEADER) {
                val code = extractOrderCode(text)
                if (code != null) {
                    orderCode = code
                    continue
                }

                if (merchantName.isEmpty() && isOrderStatusBadge(text) && index > 0) {
                    val prevText = rows[index - 1].fullText
                    if (!DATE_HEADER_REGEX.matches(prevText) &&
                        !prevText.contains("No. Order", ignoreCase = true) &&
                        !prevText.contains("Booking ID", ignoreCase = true)
                    ) {
                        merchantName = prevText
                    }
                    continue
                }
            }

            // Deteksi batas masuk ke SUMMARY
            if (isSummaryDelimiter(text)) {
                section = Section.SUMMARY
                lastItemIndex = -1
                continue
            }

            if (isSubtotalRow(text)) {
                section = Section.SUMMARY
                lastItemIndex = -1
                extractRightPrice(row)?.let { parsedPrice ->
                    ocrSubtotal = abs(parsedPrice.amount)
                }
                continue
            }

            // Cek header peserta (dapat memicu transisi HEADER -> ITEMS)
            if (section == Section.HEADER || section == Section.ITEMS) {
                val participantHeader = parseParticipantHeader(text, row)
                if (participantHeader != null) {
                    section = Section.ITEMS
                    val resolvedName = if (
                        trimmedSelfName.isNotEmpty() &&
                        (participantHeader.name.equals("Kamu", ignoreCase = true) ||
                            participantHeader.name.equals("You", ignoreCase = true))
                    ) {
                        trimmedSelfName
                    } else {
                        participantHeader.name
                    }
                    val participant = Participant(
                        id = idGenerator(),
                        name = resolvedName,
                        isHost = participantHeader.isHost,
                        declaredItemCount = participantHeader.declaredCount,
                        isPaid = participantHeader.isHost
                    )
                    participants.add(participant)
                    currentParticipant = participant
                    lastItemIndex = -1
                    continue
                }
            }

            // Fallback: langsung ketemu baris item `1x ... 50.000` sebelum header peserta
            if (section == Section.HEADER && looksLikeItemRow(row)) {
                section = Section.ITEMS
            }

            when (section) {
                Section.HEADER -> {
                    // Lewati alamat, catatan pengemudi, dll.
                }

                Section.ITEMS -> {
                    val parsedItem = parseItemRow(row)
                    if (parsedItem != null) {
                        val owner = currentParticipant ?: run {
                            val fallback = Participant(
                                id = idGenerator(),
                                name = "Peserta 1",
                                isHost = false
                            )
                            participants.add(fallback)
                            currentParticipant = fallback
                            fallback
                        }
                        val billItem = BillItem(
                            id = idGenerator(),
                            name = parsedItem.name,
                            modifiers = emptyList(),
                            quantity = parsedItem.quantity,
                            totalPrice = parsedItem.price,
                            assignedParticipantIds = listOf(owner.id)
                        )
                        items.add(billItem)
                        lastItemIndex = items.lastIndex
                    } else if (lastItemIndex >= 0 && isModifierRow(row, text)) {
                        val prev = items[lastItemIndex]
                        items[lastItemIndex] = prev.copy(
                            modifiers = prev.modifiers + text.trim()
                        )
                    }
                }

                Section.SUMMARY -> {
                    if (isGrandTotalRow(text)) {
                        extractRightPrice(row)?.let { parsedPrice ->
                            ocrGrandTotal = abs(parsedPrice.amount)
                        }
                        section = Section.DONE
                        continue
                    }

                    val parsedAdj = parseAdjustmentRow(row)
                    if (parsedAdj != null) {
                        adjustments.add(parsedAdj)
                    }
                }

                Section.DONE -> break
            }
        }

        return ParsedBill(
            id = idGenerator(),
            merchantName = merchantName.ifBlank { "Pesanan GrabFood" },
            orderDateText = orderDateText,
            orderCode = orderCode,
            participants = participants,
            items = items,
            adjustments = adjustments,
            ocrSubtotal = ocrSubtotal,
            ocrGrandTotal = ocrGrandTotal,
            createdAtEpochMs = clock()
        )
    }

    private fun groupIntoVisualRows(lines: List<OcrLine>): List<VisualRow> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines.sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })
        val groups = mutableListOf<MutableList<OcrLine>>()

        for (line in sorted) {
            val matchingGroup = groups.lastOrNull { group ->
                val avgCenterY = group.map { it.centerY }.average().toFloat()
                val minHeight = min(group.minOf { it.height }, line.height)
                abs(line.centerY - avgCenterY) <= minHeight * 0.6f
            }
            if (matchingGroup != null) {
                matchingGroup.add(line)
            } else {
                groups.add(mutableListOf(line))
            }
        }

        return groups.map { group ->
            VisualRow(group.sortedBy { it.left })
        }
    }

    private data class ParticipantHeaderMatch(
        val name: String,
        val isHost: Boolean,
        val declaredCount: Int
    )

    private fun parseParticipantHeader(text: String, row: VisualRow): ParticipantHeaderMatch? {
        // Header peserta tidak memiliki harga di kolom kanan
        if (extractRightPrice(row) != null) return null

        val match = PARTICIPANT_HEADER_REGEX.find(text.trim()) ?: return null
        val rawName = match.groupValues[1].trim()
        val hostBadge = match.groupValues[2].trim()
        val count = match.groupValues[3].toIntOrNull() ?: return null

        if (rawName.isBlank()) return null

        val cleanedName = rawName
            .replace(Regex("\\s*\\((Ketua grup|Host|Group host)\\)\\s*$", RegexOption.IGNORE_CASE), "")
            .trim()
        val isHost = hostBadge.isNotEmpty() ||
            rawName.contains("Ketua grup", ignoreCase = true) ||
            rawName.contains("Host", ignoreCase = true)

        return ParticipantHeaderMatch(
            name = cleanedName.ifBlank { rawName },
            isHost = isHost,
            declaredCount = count
        )
    }

    private data class ParsedItemRow(
        val quantity: Int,
        val name: String,
        val price: Long
    )

    private fun looksLikeItemRow(row: VisualRow): Boolean = parseItemRow(row) != null

    private fun parseItemRow(row: VisualRow): ParsedItemRow? {
        val priceMatch = extractRightPrice(row) ?: return null
        if (priceMatch.amount <= 0L) return null

        // Ambil teks di luar sel harga paling kanan
        val nonPriceCells = if (priceMatch.cellIndex != null) {
            row.cells.filterIndexed { i, _ -> i != priceMatch.cellIndex }
        } else {
            emptyList()
        }

        var qty = 1
        val nameParts = mutableListOf<String>()

        if (nonPriceCells.isNotEmpty()) {
            val first = nonPriceCells.first()
            val standaloneQty = STANDALONE_QTY_REGEX.matchEntire(first.text.trim())
            if (standaloneQty != null && first.left < 0.22f) {
                qty = standaloneQty.groupValues[1].toIntOrNull() ?: 1
                nonPriceCells.drop(1).forEach { nameParts.add(it.text.trim()) }
            } else {
                val combined = nonPriceCells.joinToString(" ") { it.text.trim() }.trim()
                val leadingQty = LEADING_QTY_REGEX.find(combined)
                if (leadingQty != null) {
                    qty = leadingQty.groupValues[1].toIntOrNull() ?: 1
                    nameParts.add(leadingQty.groupValues[2].trim())
                } else {
                    nameParts.add(combined)
                }
            }
        } else {
            // Semua tergabung dalam 1 cell: misal "1x Chic Schnitzel 50.000"
            val withoutPrice = row.fullText.removeSuffix(priceMatch.rawToken).trim()
            val leadingQty = LEADING_QTY_REGEX.find(withoutPrice)
            if (leadingQty != null) {
                qty = leadingQty.groupValues[1].toIntOrNull() ?: 1
                nameParts.add(leadingQty.groupValues[2].trim())
            } else {
                nameParts.add(withoutPrice)
            }
        }

        val itemName = nameParts.joinToString(" ").trim()
        if (itemName.isBlank()) return null
        // Jangan salah tangkap baris ringkasan sebagai item
        if (isSummaryKeyword(itemName)) return null

        return ParsedItemRow(
            quantity = qty.coerceAtLeast(1),
            name = itemName,
            price = priceMatch.amount
        )
    }

    private fun isModifierRow(row: VisualRow, text: String): Boolean {
        if (extractRightPrice(row) != null) return false
        if (STANDALONE_QTY_REGEX.matches(text.trim())) return false
        if (LEADING_QTY_REGEX.containsMatchIn(text.trim())) return false
        if (isSummaryDelimiter(text) || isSubtotalRow(text) || isGrandTotalRow(text)) return false
        if (text.length > 65) return false
        // Baris modifier biasanya ter-indentasi sejajar kolom nama menu (left sekitar 0.08..0.48)
        return row.leftMost in 0.06f..0.55f
    }

    private fun parseAdjustmentRow(row: VisualRow): BillAdjustment? {
        val priceMatch = extractRightPrice(row) ?: return null
        val label = if (priceMatch.cellIndex != null) {
            row.cells
                .filterIndexed { i, _ -> i != priceMatch.cellIndex }
                .joinToString(" ") { it.text.trim() }
                .trim()
        } else {
            row.fullText.removeSuffix(priceMatch.rawToken).trim()
        }.let(::cleanAdjustmentLabel)

        if (label.isBlank()) return null
        if (isSubtotalRow(label) || isGrandTotalRow(label)) return null

        val lower = label.lowercase()
        val isDeliveryKeyword = lower.contains("delivery") ||
            lower.contains("ongkir") ||
            lower.contains("ongkos kirim") ||
            lower.contains("pengiriman")

        val isDiscountKeyword = lower.contains("off") ||
            lower.contains("diskon") ||
            lower.contains("discount") ||
            lower.contains("promo") ||
            lower.contains("voucher") ||
            lower.contains("hemat") ||
            lower.contains("potongan") ||
            lower.contains("cashback")

        val isDiscount = priceMatch.isNegative || isDiscountKeyword

        val type = when {
            isDiscount && isDeliveryKeyword -> AdjustmentType.DELIVERY_DISCOUNT
            isDiscount -> AdjustmentType.ORDER_DISCOUNT
            isDeliveryKeyword -> AdjustmentType.DELIVERY_FEE
            lower.contains("tip") -> AdjustmentType.TIP
            else -> AdjustmentType.SERVICE_FEE
        }

        val signedAmount = if (type.isDiscount) -abs(priceMatch.amount) else abs(priceMatch.amount)
        if (signedAmount == 0L) return null

        return BillAdjustment(
            id = idGenerator(),
            label = label,
            amount = signedAmount,
            type = type,
            splitStrategy = type.defaultSplitStrategy
        )
    }

    private fun cleanAdjustmentLabel(raw: String): String {
        // Hapus artefak ikon info "(i)" / "i" di akhir label seperti "Ongkos kirim i" atau "Biaya platform (i)"
        // serta ikon voucher/promo di awal baris
        return raw
            .replace(Regex("^[^\\p{L}\\p{N}]+"), "")
            .replace(Regex("\\s+([iI]|\\([iI]\\)|[©®ⓘ])$"), "")
            .trim()
    }

    private data class ParsedPrice(
        val amount: Long,
        val isNegative: Boolean,
        val rawToken: String,
        val cellIndex: Int?
    )

    private fun extractRightPrice(row: VisualRow): ParsedPrice? {
        // 1. Cek sel paling kanan dulu jika memang berada di sisi kanan layar
        val lastCell = row.cells.lastOrNull() ?: return null
        if (lastCell.right >= 0.65f) {
            val fromLastCell = parsePriceToken(lastCell.text.trim(), allowPrefixJunk = true)
            if (fromLastCell != null) {
                return fromLastCell.copy(cellIndex = row.cells.lastIndex)
            }
        }

        // 2. Fallback: harga berada di ujung kanan 1 sel gabungan (mis. "Subtotal Rp416.500")
        val trailingMatch = TRAILING_PRICE_REGEX.find(row.fullText) ?: return null
        val token = trailingMatch.value.trim()
        val parsed = parsePriceToken(token, allowPrefixJunk = false) ?: return null
        return parsed.copy(cellIndex = null)
    }

    private fun parsePriceToken(raw: String, allowPrefixJunk: Boolean): ParsedPrice? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null

        val match = if (allowPrefixJunk) {
            PRICE_WITH_OPTIONAL_PREFIX_REGEX.find(cleaned)
        } else {
            STRICT_PRICE_REGEX.matchEntire(cleaned)
        } ?: return null

        val minusSign = match.groupValues[1]
        val numberPart = match.groupValues[2]
        val value = parseIndonesianNumber(numberPart) ?: return null

        return ParsedPrice(
            amount = value,
            isNegative = minusSign.isNotEmpty(),
            rawToken = match.value,
            cellIndex = null
        )
    }

    private fun parseIndonesianNumber(raw: String): Long? {
        val trimmed = raw.trim()
        // Jika diakhiri ,00 atau .00 (desimal sen), buang bagian desimalnya
        val withoutDecimals = trimmed.replace(Regex("[.,]00$"), "")
        val digitsOnly = withoutDecimals.replace(Regex("[.,\\s]"), "")
        if (digitsOnly.isEmpty() || digitsOnly.length > 10) return null
        return digitsOnly.toLongOrNull()
    }

    private fun extractOrderCode(text: String): String? {
        if (!text.contains("No. Order", ignoreCase = true) &&
            !text.contains("Booking ID", ignoreCase = true) &&
            !text.contains("Order ID", ignoreCase = true)
        ) {
            return null
        }
        return ORDER_CODE_REGEX.find(text)?.value
    }

    private fun isOrderStatusBadge(text: String): Boolean {
        val lower = text.lowercase()
        return Regex("\\bgf-\\d+\\b").containsMatchIn(lower) ||
            lower.contains("• diantar") ||
            lower.contains("· diantar") ||
            lower.contains("• delivered") ||
            lower.contains("pesanan selesai")
    }

    private fun isSummaryDelimiter(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower == "kurangi detail" ||
            lower == "lihat detail" ||
            lower == "less details" ||
            lower == "show less" ||
            lower == "ringkasan pesanan" ||
            lower == "order summary"
    }

    private fun isSubtotalRow(text: String): Boolean =
        text.trim().startsWith("subtotal", ignoreCase = true)

    private fun isGrandTotalRow(text: String): Boolean {
        val lower = text.lowercase().trim()
        return lower.startsWith("total harga") ||
            lower == "total" ||
            lower.startsWith("total ") ||
            lower.startsWith("total pembayaran")
    }

    private fun isSummaryKeyword(text: String): Boolean {
        val lower = text.lowercase()
        return lower.startsWith("subtotal") ||
            lower.startsWith("total harga") ||
            lower.startsWith("ongkos kirim") ||
            lower.startsWith("delivery fee") ||
            lower.startsWith("biaya platform") ||
            lower.startsWith("biaya pemesanan") ||
            lower.startsWith("platform fee") ||
            lower.startsWith("order fee")
    }

    private fun isStopFooter(text: String): Boolean {
        val lower = text.lowercase()
        return lower.startsWith("jenis pemisahan tagihan") ||
            lower.startsWith("bill split") ||
            lower.startsWith("ketua grup membayar") ||
            lower.startsWith("hubungi grab") ||
            lower.startsWith("contact grab") ||
            lower.startsWith("nggak minta alat makan") ||
            lower.startsWith("no cutlery") ||
            lower == "profil" ||
            lower == "profile"
    }

    private fun isGlobalNoiseRow(text: String, row: VisualRow): Boolean {
        val lower = text.lowercase()
        if (lower.contains("kasih tahu ketua grup")) return true
        if (lower.contains("agar semua anggota mendapatkan")) return true
        if (lower.contains("let the group host know")) return true
        if (lower.contains("catatan untuk pengemudi")) return true
        if (lower.contains("note to driver")) return true
        if (lower.contains("terima kasih sudah mengurangi")) return true
        // Status bar Android di bagian paling atas (mis. "16.07 ... 51%")
        if (row.top < 120f && (lower.contains("%") || Regex("^\\d{1,2}[:.]\\d{2}\\b").containsMatchIn(lower))) {
            return true
        }
        return false
    }

    companion object {
        // Contoh: "10 Des 2026, 10:49" atau "10 Dec 2026, 10:49"
        private val DATE_HEADER_REGEX = Regex(
            "^\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|Mei|May|Jun|Jul|Agu|Agt|Aug|Sep|Okt|Oct|Nov|Des|Dec)\\s+\\d{4},?\\s*\\d{1,2}[:.]\\d{2}$",
            RegexOption.IGNORE_CASE
        )

        // Contoh: "Kamu: 1 hidangan", "Sukron Nurtad... (Ketua grup): 2 hidangan", "Budi (Host): 1 item"
        private val PARTICIPANT_HEADER_REGEX = Regex(
            "^(.+?)(?:\\s*\\((Ketua grup|Host|Group host)\\))?\\s*[:;]\\s*(\\d+)\\s+(?:hidangan|item|items)\\s*$",
            RegexOption.IGNORE_CASE
        )

        private val STANDALONE_QTY_REGEX = Regex("^(\\d+)\\s*[xX×]$")
        private val LEADING_QTY_REGEX = Regex("^(\\d+)\\s*[xX×]\\s+(.+)$")

        private val ORDER_CODE_REGEX = Regex("\\b[A-Z]-[A-Z0-9]{8,}\\b")

        // Mencocokkan harga di akhir baris dengan tanda minus & opsional Rp (serta toleran ikon menempel seperti ORp187.260)
        private val PRICE_WITH_OPTIONAL_PREFIX_REGEX = Regex(
            "(?:^|[^\\d.,])([-−–])?\\s*(?:Rp\\.?\\s*)?(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]00)?|\\d{4,7})\\s*$",
            RegexOption.IGNORE_CASE
        )

        private val STRICT_PRICE_REGEX = Regex(
            "^([-−–])?\\s*(?:Rp\\.?\\s*)?(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]00)?|\\d{4,7})$",
            RegexOption.IGNORE_CASE
        )

        private val TRAILING_PRICE_REGEX = Regex(
            "([-−–]?\\s*(?:Rp\\.?\\s*)?(?:\\d{1,3}(?:[.,]\\d{3})+|\\d{4,7}))\\s*$",
            RegexOption.IGNORE_CASE
        )
    }
}
