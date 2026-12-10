package app.tally

import android.content.Context
import app.tally.data.db.AppDatabase
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SecretStore
import app.tally.data.repo.SettingsStore
import app.tally.domain.ActionExecutor
import app.tally.domain.AiAssistant
import app.tally.domain.Assistant
import app.tally.domain.LocalAssistant

/** Hand-rolled dependency container: no DI framework, nothing to keep the APK light. */
class AppContainer(context: Context) {
    val database: AppDatabase by lazy { AppDatabase.build(context) }
    val repository: LedgerRepository by lazy { LedgerRepository(database) }
    val settings: SettingsStore by lazy { SettingsStore(context) }
    val secrets: SecretStore by lazy { SecretStore(context) }

    private val executor: ActionExecutor by lazy { ActionExecutor(repository) }
    val localAssistant: LocalAssistant by lazy { LocalAssistant(executor) }
    val aiAssistant: AiAssistant by lazy { AiAssistant(repository, settings, secrets, executor) }
    val assistant: Assistant by lazy { Assistant(localAssistant, aiAssistant) }
}
