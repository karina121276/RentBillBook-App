package com.thecorporatedeveloper.rentbillbook.di

import android.content.Context
import com.thecorporatedeveloper.rentbillbook.core.database.RentBillBookDatabase
import com.thecorporatedeveloper.rentbillbook.core.firebase.FirestoreSyncService
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: RentBillBookDatabase by lazy {
        RentBillBookDatabase.getInstance(appContext)
    }

    val pinSecurityManager: PinSecurityManager by lazy {
        PinSecurityManager(appContext)
    }

    val syncService: FirestoreSyncService by lazy {
        FirestoreSyncService(appContext, database, pinSecurityManager)
    }

    val pdfExportService: PdfExportService by lazy {
        PdfExportService(appContext)
    }

    val repository: RentBillBookRepository by lazy {
        RentBillBookRepository(
            context = appContext,
            db = database,
            syncService = syncService,
            securityManager = pinSecurityManager
        )
    }
}
