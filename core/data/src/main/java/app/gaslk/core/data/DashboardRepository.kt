package app.gaslk.core.data

import app.gaslk.core.database.DashboardCacheStore
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.UserProfile
import app.gaslk.core.network.AccountSelectionContext
import app.gaslk.core.network.ProfileGateway
import app.gaslk.core.network.ProfileSection
import java.io.IOException

sealed interface DashboardSource {
    data object Network : DashboardSource
    data object Cache : DashboardSource
}

data class DashboardLoad(
    val snapshot: DashboardSnapshot,
    val source: DashboardSource,
)

class DashboardRepository(
    private val gateway: ProfileGateway,
    private val cache: DashboardCacheStore,
    private val accountScope: AccountSelectionContext,
) {
    suspend fun load(
        accountSelector: String? = null,
        section: ProfileSection? = null,
        allowCache: Boolean = true,
    ): DashboardLoad {
        val effectiveSelector = accountSelector?.takeIf { it.isNotBlank() } ?: accountScope.currentSelector()
        val cacheKey = effectiveSelector ?: CURRENT_KEY
        return try {
            val fresh = gateway.loadDashboard(effectiveSelector, section)
            val existing = cache.get(cacheKey)
            val cacheValue = if (
                existing != null &&
                section != null &&
                sameAccount(existing, fresh)
            ) {
                merge(existing, fresh)
            } else {
                fresh
            }

            cache.put(cacheKey, cacheValue)
            fresh.profile.accountNumber?.takeIf { it.isNotBlank() }?.let { canonicalAccount ->
                cache.put(canonicalAccount, cacheValue)
            }
            // CURRENT_KEY is only an alias to the latest explicitly resolved account snapshot.
            cache.put(CURRENT_KEY, cacheValue)
            accountScope.update(effectiveSelector, fresh)
            DashboardLoad(fresh, DashboardSource.Network)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (!allowCache || !isCacheEligible(t)) throw t
            val cached = cache.get(cacheKey) ?: if (effectiveSelector == null) cache.latest() else null
            if (cached != null) {
                accountScope.update(effectiveSelector, cached)
                DashboardLoad(cached, DashboardSource.Cache)
            } else {
                throw t
            }
        }
    }

    suspend fun refreshNetwork(accountSelector: String? = null, section: ProfileSection? = null): DashboardLoad =
        load(accountSelector, section, allowCache = false)

    suspend fun clearCache() = cache.clear()

    private fun sameAccount(old: DashboardSnapshot, fresh: DashboardSnapshot): Boolean {
        val oldNumber = old.profile.accountNumber?.takeIf { it.isNotBlank() }
        val freshNumber = fresh.profile.accountNumber?.takeIf { it.isNotBlank() }
        return oldNumber == null || freshNumber == null || oldNumber == freshNumber
    }

    private fun merge(old: DashboardSnapshot, fresh: DashboardSnapshot): DashboardSnapshot = DashboardSnapshot(
        profile = mergeProfile(old.profile, fresh.profile),
        balance = if (fresh.balance.headline != null) fresh.balance else old.balance,
        meters = fresh.meters.ifEmpty { old.meters },
        equipment = fresh.equipment.ifEmpty { old.equipment },
        readings = fresh.readings.ifEmpty { old.readings },
        receipts = fresh.receipts.ifEmpty { old.receipts },
        serviceCenter = fresh.serviceCenter ?: old.serviceCenter,
        appeals = fresh.appeals.ifEmpty { old.appeals },
        accounts = fresh.accounts.ifEmpty { old.accounts },
        electronicReceipt = fresh.electronicReceipt ?: old.electronicReceipt,
        fetchedAtEpochMillis = fresh.fetchedAtEpochMillis,
    )

    private fun mergeProfile(old: UserProfile, fresh: UserProfile) = UserProfile(
        fullName = fresh.fullName ?: old.fullName,
        email = fresh.email ?: old.email,
        address = fresh.address ?: old.address,
        accountNumber = fresh.accountNumber ?: old.accountNumber,
        totalAreaM2 = fresh.totalAreaM2 ?: old.totalAreaM2,
        residentsCount = fresh.residentsCount ?: old.residentsCount,
    )

    private fun isCacheEligible(t: Throwable): Boolean = t is IOException ||
        (t is app.gaslk.core.network.BackendHttpException && t.status >= 500)

    private companion object { const val CURRENT_KEY = "current" }
}
