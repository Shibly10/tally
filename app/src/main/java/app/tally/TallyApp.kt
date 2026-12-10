package app.tally

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

class TallyApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Post any subscription charges that came due while the app was closed.
        // Phase 4 moves this to a WorkManager job so it runs without opening the app.
        appScope.launch {
            runCatching { container.repository.processDueSubscriptions(LocalDate.now()) }
        }
    }
}
