package app.gaslk

import android.content.Context
import app.gaslk.core.data.DashboardRepository
import app.gaslk.core.database.DashboardCacheStore
import app.gaslk.core.database.WidgetSnapshotStore
import app.gaslk.core.network.*
import app.gaslk.core.network.parsers.ProfilePageParser
import app.gaslk.core.reminders.PaymentReminderScheduler
import app.gaslk.core.reminders.PaymentReminderSettingsStore
import app.gaslk.core.reminders.ReminderScheduler
import app.gaslk.core.reminders.ReminderSettingsStore
import app.gaslk.core.reminders.TariffStore
import app.gaslk.core.reminders.VerificationPreferencesStore
import app.gaslk.core.reminders.VerificationReminderScheduler
import app.gaslk.core.security.EncryptedStringStore
import app.gaslk.core.security.EncryptedCredentialStore
import app.gaslk.core.security.EncryptedFileStore
import app.gaslk.core.security.BiometricSettingsStore
import app.gaslk.core.security.PrivateFilesCleaner
import app.gaslk.core.session.SessionCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides @Singleton fun json(): Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @Provides @Singleton fun secureStore(@ApplicationContext context: Context) = EncryptedStringStore(context)
    @Provides @Singleton fun credentialStore(store: EncryptedStringStore) = EncryptedCredentialStore(store)
    @Provides @Singleton fun encryptedFileStore() = EncryptedFileStore()
    @Provides @Singleton fun biometricSettings(@ApplicationContext context: Context) = BiometricSettingsStore(context)
    @Provides @Singleton fun privateFilesCleaner(@ApplicationContext context: Context) = PrivateFilesCleaner(context)
    @Provides @Singleton fun cookieJar(store: EncryptedStringStore, json: Json) = PersistentCookieJar(store, json)
    @Provides @Singleton fun sessionContext() = SessionContext()
    @Provides @Singleton fun operationContextStore() = OperationContextStore()
    @Provides @Singleton fun accountSelectionContext() = AccountSelectionContext()
    @Provides @Singleton fun profileParser() = ProfilePageParser()

    @Provides @Singleton fun dashboardCacheStore(
        @ApplicationContext context: Context,
        secureStore: EncryptedStringStore,
        json: Json,
    ): DashboardCacheStore {
        // The cache used to live in a Room database; drop that file once after the update.
        if (context.getDatabasePath(LEGACY_CACHE_DB).exists()) context.deleteDatabase(LEGACY_CACHE_DB)
        return DashboardCacheStore(java.io.File(context.noBackupFilesDir, "dashboard_cache"), secureStore, json)
    }

    private const val LEGACY_CACHE_DB = "gaslk_cache_v1.db"
    @Provides @Singleton fun widgetSnapshotStore(
        @ApplicationContext context: Context,
        secureStore: EncryptedStringStore,
        json: Json,
    ) = WidgetSnapshotStore(context, secureStore, json)

    @Provides @Singleton fun reminderSettings(@ApplicationContext context: Context) = ReminderSettingsStore(context)
    @Provides @Singleton fun tariffStore(@ApplicationContext context: Context) = TariffStore(context)
    @Provides @Singleton fun reminderScheduler(@ApplicationContext context: Context, store: ReminderSettingsStore) = ReminderScheduler(context, store)
    @Provides @Singleton fun verificationPreferences(
        @ApplicationContext context: Context,
        secureStore: EncryptedStringStore,
    ) = VerificationPreferencesStore(context, secureStore)
    @Provides @Singleton fun verificationReminderScheduler(
        @ApplicationContext context: Context,
        store: VerificationPreferencesStore,
    ) = VerificationReminderScheduler(context, store)
    @Provides @Singleton fun paymentReminderSettings(@ApplicationContext context: Context) =
        PaymentReminderSettingsStore(context)
    @Provides @Singleton fun paymentReminderScheduler(
        @ApplicationContext context: Context,
        store: PaymentReminderSettingsStore,
    ) = PaymentReminderScheduler(context, store)

    @Provides @Singleton fun okHttp(cookieJar: PersistentCookieJar): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(BackendHeadersInterceptor())
            .followRedirects(false)
            .followSslRedirects(false)
            // The live cabinet normally starts responding in 5–10 seconds. A bounded call
            // avoids a hidden tab keeping the UI in a spinner for minutes on a stalled socket.
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
        if (BuildConfig.DEBUG) builder.addInterceptor(SafeNetworkMetricsInterceptor())
        return builder.build()
    }

    @Provides @Singleton fun guestReadingsGateway(json: Json): GuestReadingsGateway {
        val guestCookieJar = GuestReadingsCookieJar()
        val guestClient = OkHttpClient.Builder()
            .cookieJar(guestCookieJar)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        return GuestReadingsGateway(guestClient, guestCookieJar, json)
    }

    @Provides @Singleton fun responsePhpClient(client: OkHttpClient, json: Json) = ResponsePhpClient(client, json)

    @Provides @Singleton fun authGateway(
        client: OkHttpClient,
        cookieJar: PersistentCookieJar,
        sessionContext: SessionContext,
        operationContextStore: OperationContextStore,
    ) = AuthGateway(client, cookieJar, sessionContext, operationContextStore)

    @Provides @Singleton fun profileGateway(
        client: OkHttpClient,
        parser: ProfilePageParser,
        sessionContext: SessionContext,
        operationContextStore: OperationContextStore,
    ) = ProfileGateway(client, parser, sessionContext, operationContextStore)

    @Provides @Singleton fun dashboardRepository(
        gateway: ProfileGateway,
        cache: DashboardCacheStore,
        accountSelection: AccountSelectionContext,
        widgetStore: WidgetSnapshotStore,
    ) = DashboardRepository(gateway, cache, accountSelection, widgetStore)

    @Provides @Singleton fun readingGateway(client: ResponsePhpClient, store: OperationContextStore) = ReadingGateway(client, store)
    @Provides @Singleton fun paymentGateway(client: ResponsePhpClient, store: OperationContextStore) = PaymentGateway(client, store)
    @Provides @Singleton fun receiptGateway(client: OkHttpClient, response: ResponsePhpClient) = ReceiptGateway(client, response)
    @Provides @Singleton fun electronicReceiptGateway(client: ResponsePhpClient, store: OperationContextStore) = ElectronicReceiptGateway(client, store)
    @Provides @Singleton fun accountGateway(client: OkHttpClient, response: ResponsePhpClient, store: OperationContextStore) = AccountGateway(client, response, store)
    @Provides @Singleton fun sessionCoordinator(
        cookieJar: PersistentCookieJar,
        auth: AuthGateway,
        profile: ProfileGateway,
        biometric: BiometricSettingsStore,
        credentials: EncryptedCredentialStore,
        dashboardCache: DashboardCacheStore,
        widgetSnapshot: WidgetSnapshotStore,
        privateFiles: PrivateFilesCleaner,
        accountSelection: AccountSelectionContext,
    ) = SessionCoordinator(
        cookieJar,
        auth,
        profile,
        biometric,
        credentials,
        dashboardCache,
        widgetSnapshot,
        privateFiles,
        accountSelection,
    )
}
