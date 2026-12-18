package com.splitgrab.app

import android.app.Application
import com.splitgrab.app.data.local.SplitGrabDatabase
import com.splitgrab.app.data.preferences.PaymentProfileStore
import com.splitgrab.app.data.repository.BillRepository
import com.splitgrab.app.domain.parser.GrabFoodGroupOrderParser
import com.splitgrab.app.domain.parser.MultiPageOcrMerger
import com.splitgrab.app.export.ReceiptImageExporter
import com.splitgrab.app.ocr.ScreenshotMetadataSorter
import com.splitgrab.app.ocr.TiledOcrEngine
import android.net.Uri
import java.util.UUID

class SplitGrabApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val database: SplitGrabDatabase by lazy { SplitGrabDatabase.getInstance(app) }
    val billRepository: BillRepository by lazy { BillRepository(database.billDao()) }
    val paymentProfileStore: PaymentProfileStore by lazy { PaymentProfileStore(app) }
    val ocrEngine: TiledOcrEngine by lazy { TiledOcrEngine(app) }
    val parser: GrabFoodGroupOrderParser by lazy { GrabFoodGroupOrderParser() }
    val multiPageMerger: MultiPageOcrMerger by lazy { MultiPageOcrMerger() }
    val screenshotMetadataSorter: ScreenshotMetadataSorter by lazy { ScreenshotMetadataSorter(app) }
    val receiptImageExporter: ReceiptImageExporter by lazy { ReceiptImageExporter(app) }

    private val pendingScanSessions = LinkedHashMap<String, List<Uri>>()

    fun createScanSession(uris: List<Uri>): String {
        val sessionId = UUID.randomUUID().toString()
        val capped = uris.take(MAX_SCREENSHOTS)
        synchronized(pendingScanSessions) {
            while (pendingScanSessions.size >= MAX_CACHED_SESSIONS) {
                val oldestKey = pendingScanSessions.entries.firstOrNull()?.key ?: break
                pendingScanSessions.remove(oldestKey)
            }
            pendingScanSessions[sessionId] = capped
        }
        return sessionId
    }

    fun getScanSession(sessionId: String): List<Uri>? {
        return synchronized(pendingScanSessions) {
            pendingScanSessions[sessionId]
        }
    }

    companion object {
        const val MAX_SCREENSHOTS = 10
        private const val MAX_CACHED_SESSIONS = 5
    }
}
