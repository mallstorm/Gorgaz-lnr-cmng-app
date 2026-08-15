package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccountSelection(
    val selector: String? = null,
    val accountNumber: String? = null,
)

/**
 * Runtime-only selected account scope. Raw account selectors are intentionally never persisted.
 * The server remains the source of truth. The observable state keeps every retained feature
 * ViewModel pinned to the same object after the user switches accounts on the home screen.
 */
class AccountSelectionContext {
    @Volatile private var selectedSelector: String? = null
    @Volatile private var selectedAccountNumber: String? = null
    private val _selection = MutableStateFlow(AccountSelection())
    val selection: StateFlow<AccountSelection> = _selection.asStateFlow()

    fun currentSelector(): String? = selectedSelector
    fun currentAccountNumber(): String? = selectedAccountNumber

    @Synchronized
    fun update(requestedSelector: String?, snapshot: DashboardSnapshot) {
        val currentRef = snapshot.accounts.firstOrNull { it.isCurrent }
            ?: snapshot.profile.accountNumber?.let { number ->
                snapshot.accounts.firstOrNull { it.number == number }
            }
        val snapshotAccount = snapshot.profile.accountNumber ?: currentRef?.number
        val inferredSelector = requestedSelector?.takeIf { it.isNotBlank() } ?: currentRef?.selector

        if (!inferredSelector.isNullOrBlank()) {
            selectedSelector = inferredSelector
        } else if (
            snapshotAccount != null &&
            selectedAccountNumber != null &&
            snapshotAccount != selectedAccountNumber
        ) {
            // Do not reuse a selector from another account when the backend switched context.
            selectedSelector = null
        }

        if (!snapshotAccount.isNullOrBlank()) selectedAccountNumber = snapshotAccount
        publishIfChanged()
    }

    @Synchronized
    fun clear() {
        selectedSelector = null
        selectedAccountNumber = null
        publishIfChanged()
    }

    private fun publishIfChanged() {
        val next = AccountSelection(selectedSelector, selectedAccountNumber)
        if (_selection.value != next) _selection.value = next
    }
}
