package app.gaslk.core.network

import app.gaslk.core.model.AccountRef
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountMutationVerifierTest {
    private val accounts = listOf(
        AccountRef(selector = "a", number = "111111111111", isPrimary = true),
        AccountRef(selector = "b", number = "222222222222", isPrimary = false),
    )

    @Test fun detectsAttachedAccount() = assertTrue(AccountMutationVerifier.attached(accounts, "222222222222"))
    @Test fun rejectsMissingAttachedAccount() = assertFalse(AccountMutationVerifier.attached(accounts, "333333333333"))
    @Test fun detectsDeletion() = assertTrue(AccountMutationVerifier.deleted(accounts, "333333333333"))
    @Test fun rejectsStillPresentDeletion() = assertFalse(AccountMutationVerifier.deleted(accounts, "222222222222"))
    @Test fun detectsPrimaryAccount() = assertTrue(AccountMutationVerifier.primary(accounts, "111111111111"))
    @Test fun rejectsNonPrimaryAccount() = assertFalse(AccountMutationVerifier.primary(accounts, "222222222222"))
}
