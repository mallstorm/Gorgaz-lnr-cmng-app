package app.gaslk.core.network

import app.gaslk.core.model.AccountRef

object AccountMutationVerifier {
    fun attached(accounts: List<AccountRef>, accountNumber: String): Boolean =
        accounts.any { it.number == accountNumber }

    fun deleted(accounts: List<AccountRef>, accountNumber: String): Boolean =
        accounts.none { it.number == accountNumber }

    fun primary(accounts: List<AccountRef>, accountNumber: String): Boolean =
        accounts.any { it.number == accountNumber && it.isPrimary }
}
