package app.tally

import android.content.Context
import app.tally.data.db.AppDatabase
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SettingsStore
import app.tally.domain.LocalAssistant

/** Hand-rolled dependency container: no DI framework, nothing to keep the APK light. */
class AppContainer(context: Context) {
    val database: AppDatabase by lazy { AppDatabase.build(context) }
    val repository: LedgerRepository by lazy { LedgerRepository(database) }
    val settings: SettingsStore by lazy { SettingsStore(context) }
    val assistant: LocalAssistant by lazy { LocalAssistant(repository) }
}
