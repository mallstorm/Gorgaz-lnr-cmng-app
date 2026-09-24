package app.gaslk.core.database

import android.content.Context
import android.content.Intent
import app.gaslk.core.model.BalanceKind
import app.gaslk.core.model.DashboardSnapshot
import app.gaslk.core.security.EncryptedStringStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * A small, encrypted projection of the account currently chosen by the user.
 *
 * Widgets run outside the Compose process, so they must not guess an account from a list of
 * cached dashboards. Persisting the explicit selector prevents a balance from one account being
 * shown with the address or receipt of another one.
 */
class WidgetSnapshotStore(
    private val context: Context,
    private val secureStore: EncryptedStringStore,
    private val json: Json,
) {
    fun put(accountSelector: String?, snapshot: DashboardSnapshot) {
        secureStore.put(KEY, json.encodeToString(WidgetSnapshot.from(accountSelector, snapshot)))
        context.sendBroadcast(Intent(ACTION_DATA_CHANGED).setPackage(context.packageName))
    }

    fun get(): WidgetSnapshot? = secureStore.get(KEY)?.let { payload ->
        runCatching { json.decodeFromString<WidgetSnapshot>(payload) }.getOrNull()
    }

    fun clear() {
        secureStore.remove(KEY)
        context.sendBroadcast(Intent(ACTION_DATA_CHANGED).setPackage(context.packageName))
    }

    @Serializable
    data class WidgetSnapshot(
        val accountSelector: String? = null,
        val accountNumber: String? = null,
        val balanceRubles: Double? = null,
        val balanceKind: String = BalanceKind.UNKNOWN.name,
        val latestReceiptMonth: String? = null,
        val fetchedAtEpochMillis: Long = 0L,
    ) {
        val kind: BalanceKind
            get() = runCatching { BalanceKind.valueOf(balanceKind) }.getOrDefault(BalanceKind.UNKNOWN)

        companion object {
            fun from(selector: String?, data: DashboardSnapshot) = WidgetSnapshot(
                accountSelector = selector,
                accountNumber = data.profile.accountNumber,
                balanceRubles = data.balance.headline?.rubles,
                balanceKind = data.balance.headlineKind.name,
                latestReceiptMonth = data.receipts.firstOrNull()?.monthLabel,
                fetchedAtEpochMillis = data.fetchedAtEpochMillis,
            )
        }
    }

    companion object {
        const val ACTION_DATA_CHANGED = "app.gaslk.action.WIDGET_DATA_CHANGED"
        private const val KEY = "widget_snapshot_v1"
    }
}
