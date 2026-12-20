package com.myexpenz.app

import android.app.Application
import com.myexpenz.app.data.local.MyExpenzDatabase
import com.myexpenz.app.data.prefs.TrackingPreferences
import com.myexpenz.app.data.remote.UnconfiguredBackendClient
import com.myexpenz.app.data.repository.ExpenseRepository

class MyExpenzApp : Application() {

    lateinit var database: MyExpenzDatabase
        private set

    lateinit var trackingPreferences: TrackingPreferences
        private set

    lateinit var expenseRepository: ExpenseRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = MyExpenzDatabase.getInstance(this)
        trackingPreferences = TrackingPreferences(this)
        expenseRepository = ExpenseRepository(
            transactionDao = database.transactionDao(),
            outboxDao = database.syncOutboxDao(),
            budgetDao = database.budgetDao(),
            sourceConfigDao = database.sourceConfigDao(),
            backendClient = UnconfiguredBackendClient(),
        )
    }
}
