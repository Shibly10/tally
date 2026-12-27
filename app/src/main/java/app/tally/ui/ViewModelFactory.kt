package app.tally.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.tally.AppContainer
import app.tally.ui.chat.ChatViewModel
import app.tally.ui.home.HomeViewModel
import app.tally.ui.insights.InsightsViewModel
import app.tally.ui.notes.NotesViewModel
import app.tally.ui.onboarding.OnboardingViewModel
import app.tally.ui.receipt.ReceiptViewModel
import app.tally.ui.settings.SettingsViewModel
import app.tally.ui.subscriptions.SubscriptionsViewModel
import app.tally.ui.transactions.TransactionsViewModel

val LocalViewModelFactory = staticCompositionLocalOf<ViewModelProvider.Factory> {
    error("No ViewModel factory provided")
}

class TallyViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) ->
            HomeViewModel(container.repository, container.assistant, container.aiAssistant, container.notes, container.settings)
        modelClass.isAssignableFrom(OnboardingViewModel::class.java) ->
            OnboardingViewModel(container.repository, container.settings)
        modelClass.isAssignableFrom(NotesViewModel::class.java) ->
            NotesViewModel(container.repository, container.notes, container.receiptScanner, container.uiEvents)
        modelClass.isAssignableFrom(TransactionsViewModel::class.java) ->
            TransactionsViewModel(container.repository)
        modelClass.isAssignableFrom(SubscriptionsViewModel::class.java) ->
            SubscriptionsViewModel(container.repository, container.settings)
        modelClass.isAssignableFrom(ChatViewModel::class.java) ->
            ChatViewModel(container.assistant, container.repository, container.settings)
        modelClass.isAssignableFrom(InsightsViewModel::class.java) ->
            InsightsViewModel(container.repository)
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(container.repository, container.settings, container.secrets, container.exporter, container.reminders)
        modelClass.isAssignableFrom(ReceiptViewModel::class.java) ->
            ReceiptViewModel(container.receipts, container.repository)
        else -> throw IllegalArgumentException("Unknown ViewModel ${modelClass.name}")
    } as T
}
