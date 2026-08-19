package app.gaslk.core.network

import app.gaslk.core.model.AccountRef
import app.gaslk.core.model.DashboardSnapshot

/**
 * The CHMNG account switcher may render only links to *other* objects; the currently active
 * object can be plain text and therefore absent from `a[href*=account]` parsing. This resolver
 * completes the logical list with the current profile account so all objects visible in the LK
 * are represented consistently in Dashboard and `Мои объекты`.
 */
class AccountListResolver {
    fun resolve(
        dashboard: DashboardSnapshot,
        primaryAccountNumber: String? = null,
    ): DashboardSnapshot {
        val currentNumber = dashboard.profile.accountNumber?.trim().orEmpty()
        if (currentNumber.isBlank()) return dashboard

        val normalizedPrimary = primaryAccountNumber?.trim()
        val existing = dashboard.accounts
        val withFlags = existing.map { account ->
            account.copy(
                isCurrent = account.number == currentNumber || account.isCurrent,
                isPrimary = account.isPrimary || (!normalizedPrimary.isNullOrBlank() && account.number == normalizedPrimary),
            )
        }

        if (withFlags.any { it.number == currentNumber }) {
            return dashboard.copy(accounts = withFlags.distinctBy { it.number })
        }

        val currentLabel = dashboard.profile.address
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Текущий объект"

        val current = AccountRef(
            selector = currentNumber,
            number = currentNumber,
            label = currentLabel,
            isCurrent = true,
            isPrimary = !normalizedPrimary.isNullOrBlank() && normalizedPrimary == currentNumber,
        )

        // Keep primary first when known, then current, then the remaining linked accounts.
        val completed = (withFlags + current)
            .distinctBy { it.number }
            .sortedWith(
                compareByDescending<AccountRef> { it.isPrimary }
                    .thenByDescending { it.isCurrent }
                    .thenBy { it.label.orEmpty() },
            )
        return dashboard.copy(accounts = completed)
    }
}
