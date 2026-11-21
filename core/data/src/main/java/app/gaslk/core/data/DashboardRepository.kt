package app.gaslk.core.data

import app.gaslk.core.database.DashboardCacheStore
import app.gaslk.core.database.WidgetSnapshotStore
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.model.UserProfile
import app.gaslk.core.network.AccountSelectionContext
import app.gaslk.core.network.ProfileGateway
import app.gaslk.core.network.ProfileSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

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
    private val widgetStore: WidgetSnapshotStore,
) {
    private data class RequestKey(val selector: String?, val section: ProfileSection?)

    // Backend operation tokens are page-bound. Serializing reads prevents a late page from an
    // abandoned tab from replacing the operation context of the currently visible one.
    private val networkMutex = Mutex()
    private val memory = ConcurrentHashMap<String, DashboardSnapshot>()
    private val recentNetworkFetches = ConcurrentHashMap<RequestKey, Long>()
    @Volatile private var invalidatedAtMillis = 0L

    /**
     * Screen-level freshness contract. Retained tab ViewModels call this when they become visible
     * again (tab switch, return from another screen or from background). Data older than
     * [FRESH_WINDOW_MILLIS] or loaded before the last server mutation is reloaded from the network.
     */
    fun needsRefresh(fetchedAtEpochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
        fetchedAtEpochMillis <= 0L ||
            nowMillis - fetchedAtEpochMillis > FRESH_WINDOW_MILLIS ||
            fetchedAtEpochMillis < invalidatedAtMillis

    /** Called after a confirmed or uncertain server mutation so every screen reloads live data. */
    fun invalidate(nowMillis: Long = System.currentTimeMillis()) {
        invalidatedAtMillis = nowMillis
        recentNetworkFetches.clear()
    }

    /** Returns immediately available data. It never contacts the backend. */
    suspend fun cached(accountSelector: String? = null): DashboardLoad? {
        val selector = accountSelector?.takeIf { it.isNotBlank() } ?: accountScope.currentSelector()
        val key = selector ?: CURRENT_KEY
        memory[key]?.let { return DashboardLoad(it, DashboardSource.Cache) }
        val stored = cache.get(key) ?: if (selector == null) cache.latest() else null
        if (stored != null) {
            memory[key] = stored
            stored.profile.accountNumber?.takeIf { it.isNotBlank() }?.let { memory[it] = stored }
            accountScope.update(selector, stored)
            return DashboardLoad(stored, DashboardSource.Cache)
        }
        return null
    }

    /** Seeds the already verified login page so Home does not fetch profile.php a second time. */
    suspend fun seedAuthenticated(snapshot: DashboardSnapshot) {
        val account = snapshot.profile.accountNumber?.takeIf { it.isNotBlank() }
        accountScope.update(null, snapshot)
        val selector = accountScope.currentSelector()
        val keys = linkedSetOf(CURRENT_KEY).apply {
            account?.let(::add)
            selector?.let(::add)
        }
        keys.forEach { memory[it] = snapshot }
        keys.forEach { cache.put(it, snapshot) }
        withContext(Dispatchers.IO) { widgetStore.put(selector, snapshot) }
        recentNetworkFetches[RequestKey(selector, null)] = System.currentTimeMillis()
    }

    suspend fun load(
        accountSelector: String? = null,
        section: ProfileSection? = null,
        allowCache: Boolean = true,
    ): DashboardLoad {
        val effectiveSelector = accountSelector?.takeIf { it.isNotBlank() } ?: accountScope.currentSelector()
        val cacheKey = effectiveSelector ?: CURRENT_KEY
        return try {
            networkMutex.withLock {
                val requestKey = RequestKey(effectiveSelector, section)
                val now = System.currentTimeMillis()
                val recent = recentNetworkFetches[requestKey]
                val memoryHit = memory[cacheKey]
                // A recreated composable or a double tap must not launch the same page request
                // again immediately after a successful response.
                if (allowCache && recent != null && now - recent < RECENT_FETCH_WINDOW_MILLIS && memoryHit != null) {
                    return@withLock DashboardLoad(memoryHit, DashboardSource.Network)
                }
                loadFresh(effectiveSelector, cacheKey, section, requestKey)
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (!allowCache || !isCacheEligible(t)) throw t
            cached(accountSelector) ?: throw t
        }
    }

    private suspend fun loadFresh(
        effectiveSelector: String?,
        cacheKey: String,
        section: ProfileSection?,
        requestKey: RequestKey,
    ): DashboardLoad {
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

            val keys = linkedSetOf(cacheKey)
            fresh.profile.accountNumber?.takeIf { it.isNotBlank() }?.let(keys::add)
            // CURRENT_KEY is only an alias to the latest explicitly resolved account snapshot.
            keys += CURRENT_KEY
            keys.forEach { cache.put(it, cacheValue) }
            keys.forEach { memory[it] = cacheValue }
            accountScope.update(effectiveSelector, fresh)
            // Keystore encryption and the widget broadcast must not run on the caller (main) thread.
            withContext(Dispatchers.IO) { widgetStore.put(effectiveSelector, cacheValue) }
            recentNetworkFetches[requestKey] = System.currentTimeMillis()
            return DashboardLoad(cacheValue, DashboardSource.Network)
    }

    suspend fun refreshNetwork(accountSelector: String? = null, section: ProfileSection? = null): DashboardLoad =
        load(accountSelector, section, allowCache = false)

    suspend fun clearCache() {
        memory.clear()
        recentNetworkFetches.clear()
        withContext(Dispatchers.IO) {
            cache.clear()
            widgetStore.clear()
        }
    }

    private fun sameAccount(old: DashboardSnapshot, fresh: DashboardSnapshot): Boolean {
        val oldNumber = old.profile.accountNumber?.takeIf { it.isNotBlank() }
        val freshNumber = fresh.profile.accountNumber?.takeIf { it.isNotBlank() }
        return oldNumber == null || freshNumber == null || oldNumber == freshNumber
    }

    private fun merge(old: DashboardSnapshot, fresh: DashboardSnapshot): DashboardSnapshot = DashboardSnapshot(
        profile = mergeProfile(old.profile, fresh.profile),
        balance = if (fresh.balance.headline != null) fresh.balance else old.balance,
        billingHistory = fresh.billingHistory.ifEmpty { old.billingHistory },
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

    private companion object {
        const val CURRENT_KEY = "current"
        const val RECENT_FETCH_WINDOW_MILLIS = 2_500L
        const val FRESH_WINDOW_MILLIS = 30_000L
    }
}
