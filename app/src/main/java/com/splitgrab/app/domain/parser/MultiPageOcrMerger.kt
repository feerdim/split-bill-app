package com.splitgrab.app.domain.parser

import kotlin.math.max
import kotlin.math.min

/**
 * Menandai tidak ditemukannya tumpang tindih antara dua screenshot berurutan (posisi 1-based).
 */
data class PageGap(
    val leftPosition: Int,
    val rightPosition: Int
)

/**
 * Metadata sambungan overlap yang berhasil dicocokkan antar dua screenshot berurutan.
 */
data class SeamMatch(
    val fromPosition: Int,
    val toPosition: Int,
    val matchedRowCount: Int,
    val confidence: Float
)

/**
 * Hasil penggabungan multi-screenshot di level teks/baris OCR.
 */
data class MultiPageMergeResult(
    val mergedLines: List<OcrLine>,
    val orderedPages: List<OcrPage>,
    val seams: List<SeamMatch>,
    val gaps: List<PageGap>
)

/**
 * Pengurut otomatis & penggabung overlap teks untuk multi-screenshot GrabFood Group Order.
 * Pure Kotlin (bebas dependensi Android) agar mudah diuji dengan JVM unit tests.
 */
class MultiPageOcrMerger {

    private data class PreparedPage(
        val page: OcrPage,
        val stickyDateRows: List<OcrVisualRow>,
        val contentRows: List<OcrVisualRow>,
        val isLikelyFirst: Boolean,
        val isLikelyLast: Boolean
    )

    private data class CandidateSeam(
        val matchedRowCount: Int,
        val trimA: Int,
        val trimB: Int,
        val avgSimilarity: Float,
        val score: Double
    )

    private data class DpScore(
        val matchedEdges: Int,
        val endpointBonus: Int,
        val seamScoreSum: Double,
        val forwardTransitions: Int
    ) : Comparable<DpScore> {
        override fun compareTo(other: DpScore): Int {
            if (matchedEdges != other.matchedEdges) return matchedEdges.compareTo(other.matchedEdges)
            if (endpointBonus != other.endpointBonus) return endpointBonus.compareTo(other.endpointBonus)
            if (seamScoreSum != other.seamScoreSum) return seamScoreSum.compareTo(other.seamScoreSum)
            return forwardTransitions.compareTo(other.forwardTransitions)
        }
    }

    fun merge(pages: List<OcrPage>): MultiPageMergeResult {
        if (pages.isEmpty()) {
            return MultiPageMergeResult(
                mergedLines = emptyList(),
                orderedPages = emptyList(),
                seams = emptyList(),
                gaps = emptyList()
            )
        }

        if (pages.size == 1) {
            val single = pages[0]
            return MultiPageMergeResult(
                mergedLines = OcrLineMerger.mergeAndDeduplicate(single.lines),
                orderedPages = listOf(single),
                seams = emptyList(),
                gaps = emptyList()
            )
        }

        val prepared = pages.map(::preparePage)
        val nonEmpty = prepared.filter { it.contentRows.isNotEmpty() }
        if (nonEmpty.isEmpty()) {
            return MultiPageMergeResult(
                mergedLines = emptyList(),
                orderedPages = pages,
                seams = emptyList(),
                gaps = emptyList()
            )
        }

        val uniquePages = collapseSubsetPages(nonEmpty)
        if (uniquePages.size == 1) {
            val only = uniquePages[0]
            val rebased = rebaseRows(only.stickyDateRows + only.contentRows)
            return MultiPageMergeResult(
                mergedLines = rebased,
                orderedPages = listOf(only.page),
                seams = emptyList(),
                gaps = emptyList()
            )
        }

        val n = uniquePages.size
        val seamMatrix = Array(n) { i ->
            Array(n) { j ->
                if (i == j) null else findBestSeam(uniquePages[i], uniquePages[j])
            }
        }

        val orderIndices = if (n <= MAX_DP_PAGES) {
            solveOptimalOrder(uniquePages, seamMatrix)
        } else {
            (0 until n).toList()
        }

        val orderedPrepared = orderIndices.map { uniquePages[it] }
        val stitchedRows = mutableListOf<OcrVisualRow>()
        val seams = mutableListOf<SeamMatch>()
        val gaps = mutableListOf<PageGap>()

        // Pertahankan sticky date header hanya dari halaman pertama yang terurut
        stitchedRows.addAll(orderedPrepared[0].stickyDateRows)
        stitchedRows.addAll(orderedPrepared[0].contentRows)

        for (i in 0 until orderedPrepared.lastIndex) {
            val prevIdx = orderIndices[i]
            val nextIdx = orderIndices[i + 1]
            val nextPage = orderedPrepared[i + 1]
            val seam = seamMatrix[prevIdx][nextIdx]

            if (seam != null) {
                val tailRemoveCount = (seam.matchedRowCount + seam.trimA).coerceAtMost(stitchedRows.size)
                val overlapStartA = stitchedRows.size - tailRemoveCount
                val mergedOverlap = ArrayList<OcrVisualRow>(seam.matchedRowCount)

                for (offset in 0 until seam.matchedRowCount) {
                    val rowA = stitchedRows[overlapStartA + offset]
                    val rowB = nextPage.contentRows[seam.trimB + offset]
                    // Pertahankan teks yang lebih lengkap/panjang pada zona overlap
                    val chosen = if (rowB.fullText.length > rowA.fullText.length) rowB else rowA
                    mergedOverlap.add(chosen)
                }

                repeat(tailRemoveCount) {
                    stitchedRows.removeAt(stitchedRows.lastIndex)
                }
                stitchedRows.addAll(mergedOverlap)

                val remainingStartB = (seam.trimB + seam.matchedRowCount).coerceAtMost(nextPage.contentRows.size)
                for (bIdx in remainingStartB until nextPage.contentRows.size) {
                    stitchedRows.add(nextPage.contentRows[bIdx])
                }

                seams.add(
                    SeamMatch(
                        fromPosition = i + 1,
                        toPosition = i + 2,
                        matchedRowCount = seam.matchedRowCount,
                        confidence = seam.avgSimilarity
                    )
                )
            } else {
                gaps.add(
                    PageGap(
                        leftPosition = i + 1,
                        rightPosition = i + 2
                    )
                )
                stitchedRows.addAll(nextPage.contentRows)
            }
        }

        return MultiPageMergeResult(
            mergedLines = rebaseRows(stitchedRows),
            orderedPages = orderedPrepared.map { it.page },
            seams = seams,
            gaps = gaps
        )
    }

    private fun preparePage(page: OcrPage): PreparedPage {
        val mergedLines = OcrLineMerger.mergeAndDeduplicate(page.lines)
        val rows = groupIntoVisualRows(mergedLines)
        val effectiveHeight = if (page.imageHeight > 0) {
            page.imageHeight.toFloat()
        } else {
            (rows.maxOfOrNull { it.bottom } ?: 1000f).coerceAtLeast(1000f)
        }

        val statusBarLimitY = max(120f, effectiveHeight * 0.06f)
        val stickyDateLimitY = max(260f, effectiveHeight * 0.14f)
        val navBarLimitY = effectiveHeight * 0.95f

        val stickyDateRows = mutableListOf<OcrVisualRow>()
        val contentRows = mutableListOf<OcrVisualRow>()

        for (row in rows) {
            val text = row.fullText.trim()
            if (text.isBlank()) continue

            if (row.top < statusBarLimitY && isStatusBarNoise(text)) {
                continue
            }

            if (row.top < stickyDateLimitY && DATE_HEADER_REGEX.matches(text)) {
                stickyDateRows.add(row)
                continue
            }

            if (row.bottom > navBarLimitY && text.length <= 4 && !hasPriceOrQty(row, text)) {
                continue
            }

            contentRows.add(row)
        }

        val isLikelyFirst = contentRows.any(::isFirstPageHint)
        val isLikelyLast = contentRows.any(::isLastPageHint)

        return PreparedPage(
            page = page,
            stickyDateRows = stickyDateRows,
            contentRows = contentRows,
            isLikelyFirst = isLikelyFirst,
            isLikelyLast = isLikelyLast
        )
    }

    private fun collapseSubsetPages(pages: List<PreparedPage>): List<PreparedPage> {
        val dropped = BooleanArray(pages.size)
        for (j in pages.indices) {
            val candidate = pages[j]
            for (i in pages.indices) {
                if (i == j || dropped[i]) continue
                val container = pages[i]
                if (!containsContiguous(container.contentRows, candidate.contentRows)) continue

                val reverseCovers = containsContiguous(candidate.contentRows, container.contentRows)
                val containerWins = when {
                    !reverseCovers -> true
                    container.contentRows.size != candidate.contentRows.size ->
                        container.contentRows.size > candidate.contentRows.size
                    else -> container.page.originalIndex < candidate.page.originalIndex
                }
                if (containerWins) {
                    dropped[j] = true
                    break
                }
            }
        }
        return pages.filterIndexed { index, _ -> !dropped[index] }
    }

    private fun containsContiguous(container: List<OcrVisualRow>, sub: List<OcrVisualRow>): Boolean {
        if (sub.isEmpty() || sub.size > container.size) return false
        for (start in 0..(container.size - sub.size)) {
            var allMatched = true
            var simSum = 0f
            for (offset in sub.indices) {
                val sim = rowsMatch(container[start + offset], sub[offset])
                if (sim == null) {
                    allMatched = false
                    break
                }
                simSum += sim
            }
            if (allMatched && (simSum / sub.size) >= SUBSET_MIN_AVG_SIMILARITY) {
                return true
            }
        }
        return false
    }

    private fun findBestSeam(a: PreparedPage, b: PreparedPage): CandidateSeam? {
        val rowsA = a.contentRows
        val rowsB = b.contentRows
        if (rowsA.isEmpty() || rowsB.isEmpty()) return null

        var best: CandidateSeam? = null

        for (trimA in 0..1) {
            val aEffLen = rowsA.size - trimA
            if (aEffLen <= 0) continue

            for (trimB in 0..1) {
                val bEffLen = rowsB.size - trimB
                if (bEffLen <= 0) continue

                val maxOverlap = min(aEffLen, bEffLen)
                for (k in maxOverlap downTo 1) {
                    val startA = aEffLen - k
                    var matchedAll = true
                    var simSum = 0f
                    var hasStrongAnchor = false
                    var hasDistinctiveAnchor = false

                    for (i in 0 until k) {
                        val rowA = rowsA[startA + i]
                        val rowB = rowsB[trimB + i]
                        val sim = rowsMatch(rowA, rowB)
                        if (sim == null) {
                            matchedAll = false
                            break
                        }
                        simSum += sim
                        if (isStrongAnchor(rowA) || isStrongAnchor(rowB)) {
                            hasStrongAnchor = true
                        }
                        if (isDistinctiveAnchor(rowA) || isDistinctiveAnchor(rowB)) {
                            hasDistinctiveAnchor = true
                        }
                    }

                    if (!matchedAll) continue
                    val avgSim = simSum / k
                    val accepted = when {
                        k >= 3 -> avgSim >= MIN_AVG_SIMILARITY
                        k == 2 -> avgSim >= MIN_AVG_SIMILARITY && hasStrongAnchor
                        else -> avgSim >= SINGLE_ROW_MIN_SIMILARITY && hasDistinctiveAnchor
                    }
                    if (!accepted) continue

                    val score = k * 10.0 + avgSim - 0.25 * (trimA + trimB)
                    val candidate = CandidateSeam(
                        matchedRowCount = k,
                        trimA = trimA,
                        trimB = trimB,
                        avgSimilarity = avgSim,
                        score = score
                    )
                    if (best == null || candidate.score > best.score) {
                        best = candidate
                    }
                    // Untuk kombinasi trimA/trimB ini, k yang lebih panjang sudah pasti skor tertinggi
                    break
                }
            }
        }

        return best
    }

    private fun rowsMatch(a: OcrVisualRow, b: OcrVisualRow): Float? {
        val normA = OcrLineMerger.normalizeForComparison(a.fullText)
        val normB = OcrLineMerger.normalizeForComparison(b.fullText)
        if (normA.isEmpty() || normB.isEmpty()) return null

        val sim = OcrLineMerger.similarity(normA, normB)
        if (sim < ROW_MIN_SIMILARITY) return null

        // Tolak kecocokan palsu jika kedua baris memiliki harga kanan yang berbeda
        val priceA = extractTrailingPrice(a)
        val priceB = extractTrailingPrice(b)
        if (priceA != null && priceB != null && priceA != priceB) {
            return null
        }

        return sim
    }

    private fun solveOptimalOrder(
        pages: List<PreparedPage>,
        seamMatrix: Array<Array<CandidateSeam?>>
    ): List<Int> {
        val n = pages.size
        val fullMask = (1 shl n) - 1
        val dp = Array(1 shl n) { arrayOfNulls<DpScore>(n) }
        val parent = Array(1 shl n) { IntArray(n) { -1 } }

        for (start in 0 until n) {
            val mask = 1 shl start
            dp[mask][start] = DpScore(
                matchedEdges = 0,
                endpointBonus = if (pages[start].isLikelyFirst) 1 else 0,
                seamScoreSum = 0.0,
                forwardTransitions = 0
            )
        }

        for (mask in 1..fullMask) {
            for (u in 0 until n) {
                val cur = dp[mask][u] ?: continue
                for (v in 0 until n) {
                    val bit = 1 shl v
                    if ((mask and bit) != 0) continue

                    val nextMask = mask or bit
                    val seam = seamMatrix[u][v]
                    val nextScore = DpScore(
                        matchedEdges = cur.matchedEdges + if (seam != null) 1 else 0,
                        endpointBonus = cur.endpointBonus,
                        seamScoreSum = cur.seamScoreSum + (seam?.score ?: 0.0),
                        forwardTransitions = cur.forwardTransitions +
                            if (pages[v].page.originalIndex > pages[u].page.originalIndex) 1 else 0
                    )

                    val existing = dp[nextMask][v]
                    if (existing == null || nextScore > existing) {
                        dp[nextMask][v] = nextScore
                        parent[nextMask][v] = u
                    }
                }
            }
        }

        var bestLast = 0
        var bestFinalScore: DpScore? = null
        for (last in 0 until n) {
            val base = dp[fullMask][last] ?: continue
            val finalScore = base.copy(
                endpointBonus = base.endpointBonus + if (pages[last].isLikelyLast) 1 else 0
            )
            if (bestFinalScore == null || finalScore > bestFinalScore) {
                bestFinalScore = finalScore
                bestLast = last
            }
        }

        val order = IntArray(n)
        var curMask = fullMask
        var curNode = bestLast
        for (pos in n - 1 downTo 0) {
            order[pos] = curNode
            val prev = parent[curMask][curNode]
            curMask = curMask xor (1 shl curNode)
            curNode = prev
        }
        return order.toList()
    }

    private fun rebaseRows(rows: List<OcrVisualRow>): List<OcrLine> {
        val result = ArrayList<OcrLine>(rows.sumOf { it.cells.size })
        var cursorY = REBASE_START_Y
        for (row in rows) {
            val rowHeight = row.height.coerceAtLeast(18f)
            val rowTop = row.top
            for (cell in row.cells) {
                val cellOffset = (cell.top - rowTop).coerceAtLeast(0f)
                val cellHeight = cell.height.coerceAtLeast(1f)
                val newTop = cursorY + cellOffset
                result.add(
                    OcrLine(
                        text = cell.text,
                        left = cell.left,
                        top = newTop,
                        right = cell.right,
                        bottom = newTop + cellHeight
                    )
                )
            }
            cursorY += rowHeight + REBASE_ROW_GAP_Y
        }
        return result
    }

    private fun isStatusBarNoise(text: String): Boolean {
        val lower = text.lowercase().trim()
        if (lower.contains("%")) return true
        if (STATUS_CLOCK_REGEX.containsMatchIn(lower)) return true
        return STATUS_TOKEN_ONLY_REGEX.matches(lower)
    }

    private fun hasPriceOrQty(row: OcrVisualRow, text: String): Boolean {
        if (extractTrailingPrice(row) != null) return true
        return QTY_HINT_REGEX.containsMatchIn(text)
    }

    private fun isFirstPageHint(row: OcrVisualRow): Boolean {
        val lower = row.fullText.lowercase()
        return lower.contains("no. order") ||
            lower.contains("booking id") ||
            lower.contains("order id") ||
            lower.contains("catatan untuk pengemudi") ||
            (lower.contains("gf-") && (lower.contains("diantar") || lower.contains("delivered")))
    }

    private fun isLastPageHint(row: OcrVisualRow): Boolean {
        val lower = row.fullText.lowercase().trim()
        return lower.startsWith("total harga") ||
            lower.startsWith("total pembayaran") ||
            lower.startsWith("subtotal") ||
            lower.contains("hubungi grab") ||
            lower.contains("contact grab") ||
            lower.startsWith("jenis pemisahan tagihan")
    }

    private fun isStrongAnchor(row: OcrVisualRow): Boolean {
        val text = row.fullText.trim()
        val lower = text.lowercase()
        if (PARTICIPANT_HEADER_REGEX.matches(text)) return true
        if (extractTrailingPrice(row) != null) return true
        if (lower.contains("no. order") || lower.contains("booking id") || lower.contains("gf-")) return true
        return SUMMARY_ANCHOR_KEYWORDS.any { lower.contains(it) }
    }

    private fun isDistinctiveAnchor(row: OcrVisualRow): Boolean {
        val text = row.fullText.trim()
        val lower = text.lowercase()
        if (PARTICIPANT_HEADER_REGEX.matches(text)) return true
        if (lower.startsWith("subtotal") ||
            lower.startsWith("total harga") ||
            lower.startsWith("total pembayaran") ||
            lower == "kurangi detail" ||
            lower == "less details" ||
            lower.contains("no. order") ||
            lower.contains("booking id")
        ) {
            return true
        }
        val price = extractTrailingPrice(row)
        if (price != null) {
            val isAdjustment = ADJUSTMENT_ANCHOR_KEYWORDS.any { lower.contains(it) }
            if (isAdjustment) return true
            if (text.length >= 10) return true
        }
        return false
    }

    private fun extractTrailingPrice(row: OcrVisualRow): Long? {
        val lastCell = row.cells.lastOrNull() ?: return null
        if (lastCell.right >= 0.65f) {
            val cellMatch = PRICE_WITH_OPTIONAL_PREFIX_REGEX.find(lastCell.text.trim())
            if (cellMatch != null) {
                return parseIndonesianNumber(cellMatch.groupValues[2])
            }
        }
        val trailingMatch = TRAILING_PRICE_REGEX.find(row.fullText) ?: return null
        val strictMatch = STRICT_PRICE_REGEX.matchEntire(trailingMatch.value.trim()) ?: return null
        return parseIndonesianNumber(strictMatch.groupValues[2])
    }

    private fun parseIndonesianNumber(raw: String): Long? {
        val withoutDecimals = raw.trim().replace(Regex("[.,]00$"), "")
        val digitsOnly = withoutDecimals.replace(Regex("[.,\\s]"), "")
        if (digitsOnly.isEmpty() || digitsOnly.length > 10) return null
        return digitsOnly.toLongOrNull()
    }

    companion object {
        private const val MAX_DP_PAGES = 10
        private const val ROW_MIN_SIMILARITY = 0.78f
        private const val MIN_AVG_SIMILARITY = 0.80f
        private const val SINGLE_ROW_MIN_SIMILARITY = 0.88f
        private const val SUBSET_MIN_AVG_SIMILARITY = 0.85f
        private const val REBASE_START_Y = 120f
        private const val REBASE_ROW_GAP_Y = 18f

        private val DATE_HEADER_REGEX = Regex(
            "^\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|Mei|May|Jun|Jul|Agu|Agt|Aug|Sep|Okt|Oct|Nov|Des|Dec)\\s+\\d{4},?\\s*\\d{1,2}[:.]\\d{2}$",
            RegexOption.IGNORE_CASE
        )

        private val PARTICIPANT_HEADER_REGEX = Regex(
            "^(.+?)(?:\\s*\\((Ketua grup|Host|Group host)\\))?\\s*[:;]\\s*(\\d+)\\s+(?:hidangan|item|items)\\s*$",
            RegexOption.IGNORE_CASE
        )

        private val STATUS_CLOCK_REGEX = Regex("^\\d{1,2}[:.]\\d{2}\\b")
        private val STATUS_TOKEN_ONLY_REGEX = Regex("^(?:4g|5g|lte|volte|wi-?fi|hd|vo|nr|\\s|\\|)+$")
        private val QTY_HINT_REGEX = Regex("\\b\\d+\\s*[xX×]\\b")

        private val SUMMARY_ANCHOR_KEYWORDS = listOf(
            "subtotal", "total", "kurangi detail", "less details", "show less",
            "ongkos kirim", "delivery fee", "biaya", "platform fee", "off", "diskon", "discount", "promo", "voucher"
        )

        private val ADJUSTMENT_ANCHOR_KEYWORDS = listOf(
            "ongkos kirim", "delivery", "ongkir", "biaya", "platform", "off", "diskon", "discount", "promo", "voucher", "tip"
        )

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
