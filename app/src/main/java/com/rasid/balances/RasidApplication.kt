package com.rasid.balances

import android.app.Application
import com.rasid.balances.data.local.AppDatabase
import com.rasid.balances.data.prefs.AppSettingsRepository
import com.rasid.balances.data.repository.CustomerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Application entry point holding shared database, settings, and repository instances.
 */
class RasidApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set

    lateinit var settingsRepository: AppSettingsRepository
        private set

    lateinit var customerRepository: CustomerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        installCrashRecorder()
        database = AppDatabase.getInstance(this)
        settingsRepository = AppSettingsRepository(this)
        customerRepository = CustomerRepository(database)
        appScope.launch {
            customerRepository.ensureDefaultTemplates()
        }
    }

    private fun installCrashRecorder() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                File(filesDir, "last_crash.txt").writeText(
                    buildString {
                        appendLine("Thread: ${thread.name}")
                        appendLine(throwable.stackTraceToString())
                    },
                )
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        @Volatile
        lateinit var instance: RasidApplication
            private set
    }
}
