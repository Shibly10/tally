package app.tally

import android.content.Context
import app.tally.data.db.AppDatabase
import app.tally.data.export.CsvExporter
import app.tally.data.receipt.ReceiptScanner
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SecretStore
import app.tally.data.repo.SettingsStore
import app.tally.domain.ActionExecutor
import app.tally.domain.AiAssistant
import app.tally.domain.Assistant
import app.tally.domain.LocalAssistant
import app.tally.domain.NotesService
import app.tally.domain.ReceiptService
import app.tally.notify.ReminderEngine
import app.tally.ui.UiEvents

/** Hand-rolled dependency container: no DI framework, nothing to keep the APK light. */
class AppContainer(context: Context) {
    private val app = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val repository: LedgerRepository by lazy { LedgerRepository(database) }
    val settings: SettingsStore by lazy { SettingsStore(app) }
    val secrets: SecretStore by lazy { SecretStore(app) }
    val uiEvents = UiEvents()

    val notes: NotesService by lazy { NotesService(app, repository) }
    private val executor: ActionExecutor by lazy { ActionExecutor(repository, notes) }
    val localAssistant: LocalAssistant by lazy { LocalAssistant(executor) }
    val aiAssistant: AiAssistant by lazy { AiAssistant(repository, settings, secrets, executor) }
    val assistant: Assistant by lazy { Assistant(localAssistant, aiAssistant) }

    val reminders: ReminderEngine by lazy { ReminderEngine(app, repository, settings, aiAssistant) }

    val receiptScanner: ReceiptScanner by lazy { ReceiptScanner(app) }
    val receipts: ReceiptService by lazy { ReceiptService(receiptScanner, aiAssistant, repository) }
    val exporter: CsvExporter by lazy { CsvExporter(app, repository) }
}
