package app.gaslk.core.database

import app.gaslk.core.model.*
import app.gaslk.core.security.EncryptedStringStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.security.MessageDigest

class DashboardCacheStore(
    private val dao: DashboardCacheDao,
    private val secureStore: EncryptedStringStore,
    private val json: Json,
) {
    suspend fun put(accountKey: String, snapshot: DashboardSnapshot) {
        // Room moves only the SQL statement off the caller thread. JSON serialization and the
        // Android Keystore operation below are also expensive, so keep the whole cache path off
        // Compose/ViewModel's main dispatcher.
        withContext(Dispatchers.IO) {
            val payload = json.encodeToString(CachedDashboardDto.from(snapshot))
            dao.upsert(
                DashboardCacheEntity(
                    accountKey = fingerprint(accountKey),
                    payloadCiphertext = secureStore.encryptValue(payload),
                    fetchedAtEpochMillis = snapshot.fetchedAtEpochMillis,
                ),
            )
        }
    }

    suspend fun get(accountKey: String): DashboardSnapshot? = withContext(Dispatchers.IO) {
        dao.get(fingerprint(accountKey))?.decode()
    }
    suspend fun latest(): DashboardSnapshot? = withContext(Dispatchers.IO) { dao.latest()?.decode() }
    suspend fun clear() = dao.clear()

    private fun fingerprint(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun DashboardCacheEntity.decode(): DashboardSnapshot? {
        val clear = secureStore.decryptValue(payloadCiphertext) ?: return null
        return runCatching { json.decodeFromString<CachedDashboardDto>(clear).toModel() }.getOrNull()
    }
}

@Serializable
private data class CachedDashboardDto(
    val profile: CachedProfile,
    val balance: CachedBalance,
    val billingHistory: List<CachedBillingHistory> = emptyList(),
    val meters: List<CachedMeter>,
    val equipment: List<CachedEquipment>,
    val readings: List<CachedReading>,
    val receipts: List<CachedReceipt>,
    val serviceCenter: CachedServiceCenter?,
    val appeals: List<CachedAppeal> = emptyList(),
    val accounts: List<CachedAccount>,
    val electronicReceipt: CachedElectronicReceipt?,
    val fetchedAtEpochMillis: Long,
) {
    fun toModel() = DashboardSnapshot(
        profile = profile.toModel(),
        balance = balance.toModel(),
        billingHistory = billingHistory.map(CachedBillingHistory::toModel),
        meters = meters.map(CachedMeter::toModel),
        equipment = equipment.map(CachedEquipment::toModel),
        readings = readings.map(CachedReading::toModel),
        receipts = receipts.map(CachedReceipt::toModel),
        serviceCenter = serviceCenter?.toModel(),
        appeals = appeals.map(CachedAppeal::toModel),
        accounts = accounts.map(CachedAccount::toModel),
        electronicReceipt = electronicReceipt?.toModel(),
        fetchedAtEpochMillis = fetchedAtEpochMillis,
    )

    companion object {
        fun from(value: DashboardSnapshot) = CachedDashboardDto(
            profile = CachedProfile.from(value.profile),
            balance = CachedBalance.from(value.balance),
            billingHistory = value.billingHistory.map(CachedBillingHistory::from),
            meters = value.meters.map(CachedMeter::from),
            equipment = value.equipment.map(CachedEquipment::from),
            readings = value.readings.map(CachedReading::from),
            receipts = value.receipts.map(CachedReceipt::from),
            serviceCenter = value.serviceCenter?.let(CachedServiceCenter::from),
            appeals = value.appeals.map(CachedAppeal::from),
            accounts = value.accounts.map(CachedAccount::from),
            electronicReceipt = value.electronicReceipt?.let(CachedElectronicReceipt::from),
            fetchedAtEpochMillis = value.fetchedAtEpochMillis,
        )
    }
}
@Serializable private data class CachedBillingHistory(
    val period: String,
    val opening: Double?,
    val accrued: Double?,
    val volumeM3: Double?,
    val paid: Double?,
    val closing: Double?,
) {
    fun toModel() = BillingHistoryEntry(period, opening?.let(::MoneyAmount), accrued?.let(::MoneyAmount), volumeM3, paid?.let(::MoneyAmount), closing?.let(::MoneyAmount))
    companion object { fun from(v: BillingHistoryEntry) = CachedBillingHistory(v.period, v.openingBalance?.rubles, v.accrued?.rubles, v.volumeM3, v.paid?.rubles, v.closingBalance?.rubles) }
}

@Serializable private data class CachedProfile(val fullName:String?, val email:String?, val address:String?, val accountNumber:String?, val totalAreaM2:Double?, val residentsCount:Int?) {
    fun toModel() = UserProfile(fullName,email,address,accountNumber,totalAreaM2,residentsCount)
    companion object { fun from(v:UserProfile)=CachedProfile(v.fullName,v.email,v.address,v.accountNumber,v.totalAreaM2,v.residentsCount) }
}
@Serializable private data class CachedBalance(
    val headline:Double?,
    val kind:String,
    val debtStart:Double?,
    val accrued:Double?,
    val paid:Double?,
    val debtMonth:Int? = null,
    val debtYear:Int? = null,
) {
    fun toModel(): Balance {
        val month = debtMonth
        val year = debtYear
        val period = if (month != null && month in 1..12 && year != null) DebtPeriod(month, year) else null
        return Balance(
            headline = headline?.let(::MoneyAmount),
            headlineKind = runCatching { BalanceKind.valueOf(kind) }.getOrDefault(BalanceKind.UNKNOWN),
            debtAtPeriodStart = debtStart?.let(::MoneyAmount),
            accrued = accrued?.let(::MoneyAmount),
            paid = paid?.let(::MoneyAmount),
            debtPeriod = period,
        )
    }
    companion object {
        fun from(v:Balance)=CachedBalance(
            v.headline?.rubles,
            v.headlineKind.name,
            v.debtAtPeriodStart?.rubles,
            v.accrued?.rubles,
            v.paid?.rubles,
            v.debtPeriod?.month,
            v.debtPeriod?.year,
        )
    }
}
@Serializable private data class CachedMeter(val operationKey:String,val name:String,val serialNumber:String?,val nextVerificationDate:String?,val lastReading:Double?) {
    fun toModel()=GasMeter(operationKey,name,serialNumber,nextVerificationDate?.let { LocalDate.parse(it) },lastReading)
    companion object { fun from(v:GasMeter)=CachedMeter(v.operationKey,v.name,v.serialNumber,v.nextVerificationDate?.toString(),v.lastReading) }
}
@Serializable private data class CachedEquipment(val name:String,val type:String?,val verificationDate:String?,val serialNumber:String? = null) {
    fun toModel()=GasEquipment(name,type,verificationDate?.let { LocalDate.parse(it) },serialNumber)
    companion object { fun from(v:GasEquipment)=CachedEquipment(v.name,v.type,v.verificationDate?.toString(),v.serialNumber) }
}
@Serializable private data class CachedReading(val meterName:String,val date:String?,val value:Double?,val consumption:Double?,val status:String?,val source:String?) {
    fun toModel()=MeterReading(meterName,date?.let { LocalDate.parse(it) },value,consumption,status,source)
    companion object { fun from(v:MeterReading)=CachedReading(v.meterName,v.date?.toString(),v.value,v.consumption,v.status,v.source) }
}
@Serializable private data class CachedReceipt(val monthLabel:String,val url:String,val suggestedFileName:String?) {
    fun toModel()=Receipt(monthLabel,url,suggestedFileName)
    companion object { fun from(v:Receipt)=CachedReceipt(v.monthLabel,v.url,v.suggestedFileName) }
}
@Serializable private data class CachedServiceCenter(val name:String,val phones:List<String>,val department:String? = null) {
    fun toModel()=ServiceCenter(name,phones,department)
    companion object { fun from(v:ServiceCenter)=CachedServiceCenter(v.name,v.phones,v.department) }
}
@Serializable private data class CachedAppeal(val date:String?,val number:String?,val accountNumber:String?,val status:String?,val topic:String?) {
    fun toModel()=Appeal(date?.let { LocalDate.parse(it) },number,accountNumber,status,topic)
    companion object { fun from(v:Appeal)=CachedAppeal(v.date?.toString(),v.number,v.accountNumber,v.status,v.topic) }
}
@Serializable private data class CachedAccount(val selector:String,val number:String,val label:String?,val isCurrent:Boolean,val isPrimary:Boolean) {
    fun toModel()=AccountRef(selector,number,label,isCurrent,isPrimary)
    companion object { fun from(v:AccountRef)=CachedAccount(v.selector,v.number,v.label,v.isCurrent,v.isPrimary) }
}
@Serializable private data class CachedElectronicReceipt(val enabled:Boolean?,val email:String?) {
    fun toModel()=ElectronicReceiptPreference(enabled,email)
    companion object { fun from(v:ElectronicReceiptPreference)=CachedElectronicReceipt(v.enabled,v.email) }
}
