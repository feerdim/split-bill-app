package com.splitgrab.app

import android.app.Application
import com.splitgrab.app.data.local.SplitGrabDatabase
import com.splitgrab.app.data.preferences.PaymentProfileStore
import com.splitgrab.app.data.repository.BillRepository
import com.splitgrab.app.domain.parser.GrabFoodGroupOrderParser
import com.splitgrab.app.export.ReceiptImageExporter
import com.splitgrab.app.ocr.TiledOcrEngine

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
    val receiptImageExporter: ReceiptImageExporter by lazy { ReceiptImageExporter(app) }
}
