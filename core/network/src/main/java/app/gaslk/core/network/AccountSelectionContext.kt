package app.gaslk.core.network

import app.gaslk.core.model.DashboardSnapshot

/**
 * Runtime-only selected account scope. Raw account selectors are intentionally never persisted.
 * The server still remains the source of truth; this context only keeps all account-sensitive
 * screens pinned to the same object during the current process/session.
 */
class AccountSelectionContext {
    @Volatile private var selectedSelector: String? = null
    @Volatile private var selectedAccountNumber: String? = null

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
    }

    @Synchronized
    fun clear() {
        selectedSelector = null
        selectedAccountNumber = null
    }
}
