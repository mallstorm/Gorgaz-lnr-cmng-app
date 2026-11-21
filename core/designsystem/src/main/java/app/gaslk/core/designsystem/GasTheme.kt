package app.gaslk.core.designsystem

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Stable user-facing theme identifiers persisted in app settings. */
enum class AppThemeMode(val storageKey: String, val title: String, val description: String) {
    CLASSIC("classic", "Классическая", "Текущее оформление приложения"),
    ARCTIC_BLUE("arctic_blue", "Арктический синий", "Глубокий холодный синий с контрастной карточкой"),
    ICE_GLASS("ice_glass", "Ледяной светлый", "Светлый морозный стиль с голубым стеклом"),
    SOFT_LIME("soft_lime", "Мягкий салатовый", "Спокойная светло-зелёная гамма без резкого контраста"),
    SILVER_GLOSS("silver_gloss", "Серебристый блеск", "Светлая серая гамма с серебристым градиентом");

    companion object {
        fun fromStorage(value: String?): AppThemeMode = entries.firstOrNull { it.storageKey == value } ?: CLASSIC
    }
}

/** Extra visual tokens that MaterialTheme does not model directly. */
data class AppThemeDecor(
    val heroStart: Color,
    val heroMiddle: Color,
    val heroEnd: Color,
    val heroContent: Color,
    val heroMuted: Color,
    val heroDivider: Color,
    val heroStatSurface: Color,
    val heroPayContainer: Color,
    val heroPayContent: Color,
    val accountSelectorContainer: Color,
    val cardContainer: Color,
    val cardOutline: Color,
    val activeNavContainer: Color,
    val useLightHero: Boolean = false,
)

private val ClassicLight = lightColorScheme(
    primary = Color(0xFF0B6E8E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F2FF),
    onPrimaryContainer = Color(0xFF002E3D),
    secondary = Color(0xFF386A20),
    tertiary = Color(0xFF2D7885),
    surface = Color(0xFFFAFCFE),
    surfaceContainer = Color(0xFFF0F5F8),
    background = Color(0xFFF5F9FC),
)

private val ClassicDark = darkColorScheme(
    primary = Color(0xFF73D1F3),
    primaryContainer = Color(0xFF004D65),
    secondary = Color(0xFFA3D18B),
    tertiary = Color(0xFF87D1DA),
    surface = Color(0xFF101417),
    surfaceContainer = Color(0xFF1B2024),
    background = Color(0xFF0D1114),
)

private val Arctic = lightColorScheme(
    primary = Color(0xFF0A5FBD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = Color(0xFF001C39),
    secondary = Color(0xFF0C86C6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F0FF),
    onSecondaryContainer = Color(0xFF002B43),
    tertiary = Color(0xFF10A8D4),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9F6FF),
    onTertiaryContainer = Color(0xFF003642),
    surface = Color(0xFFFCFDFF),
    surfaceContainer = Color(0xFFF0F5FA),
    surfaceContainerLow = Color(0xFFF6F9FC),
    background = Color(0xFFF5F8FC),
    onBackground = Color(0xFF151B23),
)

private val IceGlass = lightColorScheme(
    primary = Color(0xFF0A72D6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FF),
    onPrimaryContainer = Color(0xFF001D35),
    secondary = Color(0xFF3A8FC9),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8F6FF),
    onSecondaryContainer = Color(0xFF11344A),
    tertiary = Color(0xFF67BCEB),
    onTertiary = Color(0xFF00344B),
    tertiaryContainer = Color(0xFFE7F7FF),
    onTertiaryContainer = Color(0xFF00354A),
    surface = Color(0xFFFEFFFF),
    surfaceContainer = Color(0xFFF3F9FD),
    surfaceContainerLow = Color(0xFFF8FCFF),
    background = Color(0xFFF8FBFE),
    onBackground = Color(0xFF101B2A),
)

private val SoftLime = lightColorScheme(
    primary = Color(0xFF4F7F23),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F6CF),
    onPrimaryContainer = Color(0xFF173900),
    secondary = Color(0xFF719C43),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8F4D9),
    onSecondaryContainer = Color(0xFF243B11),
    tertiary = Color(0xFF91AE42),
    onTertiary = Color(0xFF233000),
    tertiaryContainer = Color(0xFFF0F7CF),
    onTertiaryContainer = Color(0xFF2B3600),
    surface = Color(0xFFFCFFF8),
    surfaceContainer = Color(0xFFF0F6E9),
    surfaceContainerLow = Color(0xFFF7FBF2),
    background = Color(0xFFF4F9EE),
    onBackground = Color(0xFF1B2415),
)

private val SilverGloss = lightColorScheme(
    primary = Color(0xFF566573),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E7EC),
    onPrimaryContainer = Color(0xFF17232D),
    secondary = Color(0xFF727D87),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8ECEF),
    onSecondaryContainer = Color(0xFF252E35),
    tertiary = Color(0xFF8B969F),
    onTertiary = Color(0xFF1C252C),
    tertiaryContainer = Color(0xFFF0F3F5),
    onTertiaryContainer = Color(0xFF293238),
    surface = Color(0xFFFCFDFE),
    surfaceContainer = Color(0xFFF0F2F4),
    surfaceContainerLow = Color(0xFFF7F8F9),
    background = Color(0xFFF3F5F6),
    onBackground = Color(0xFF20262B),
)

private val ClassicDecor = AppThemeDecor(
    heroStart = Color(0xFF0B6E8E),
    heroMiddle = Color(0xFF1C7896),
    heroEnd = Color(0xFF2D7885),
    heroContent = Color.White,
    heroMuted = Color.White.copy(alpha = .72f),
    heroDivider = Color.White.copy(alpha = .24f),
    heroStatSurface = Color.White.copy(alpha = .09f),
    heroPayContainer = Color.White,
    heroPayContent = Color(0xFF0B6E8E),
    accountSelectorContainer = Color(0xFFF0F5F8),
    cardContainer = Color(0xFFFAFCFE),
    cardOutline = Color.Transparent,
    activeNavContainer = Color(0xFFE9DFFC),
)

private val ArcticDecor = AppThemeDecor(
    heroStart = Color(0xFF093E8E),
    heroMiddle = Color(0xFF0966C4),
    heroEnd = Color(0xFF08A6D2),
    heroContent = Color.White,
    heroMuted = Color(0xFFD9EEFF),
    heroDivider = Color.White.copy(alpha = .24f),
    heroStatSurface = Color.White.copy(alpha = .09f),
    heroPayContainer = Color.White,
    heroPayContent = Color(0xFF0A5FBD),
    accountSelectorContainer = Color(0xFFF2F6FA),
    cardContainer = Color(0xFFFCFDFF),
    cardOutline = Color(0xFFDCE6F0),
    activeNavContainer = Color(0xFFE7DDFB),
)

private val IceDecor = AppThemeDecor(
    heroStart = Color(0xFFF5FBFF),
    heroMiddle = Color(0xFFDDF2FF),
    heroEnd = Color(0xFFC9E9FA),
    heroContent = Color(0xFF092A63),
    heroMuted = Color(0xFF40607D),
    heroDivider = Color(0xFF2D77B7).copy(alpha = .20f),
    heroStatSurface = Color.White.copy(alpha = .72f),
    heroPayContainer = Color(0xFF0873D6),
    heroPayContent = Color.White,
    accountSelectorContainer = Color(0xFFF7FBFE),
    cardContainer = Color(0xFFFEFFFF),
    cardOutline = Color(0xFFBFDFF3),
    activeNavContainer = Color(0xFFE2F2FF),
    useLightHero = true,
)

private val SoftLimeDecor = AppThemeDecor(
    heroStart = Color(0xFFEEF9DF),
    heroMiddle = Color(0xFFD9EFBE),
    heroEnd = Color(0xFFBEDB91),
    heroContent = Color(0xFF23430C),
    heroMuted = Color(0xFF527038),
    heroDivider = Color(0xFF4F7F23).copy(alpha = .20f),
    heroStatSurface = Color.White.copy(alpha = .62f),
    heroPayContainer = Color(0xFF4F7F23),
    heroPayContent = Color.White,
    accountSelectorContainer = Color(0xFFF3F8ED),
    cardContainer = Color(0xFFFCFFF8),
    cardOutline = Color(0xFFD2E4BE),
    activeNavContainer = Color(0xFFE1F1CD),
    useLightHero = true,
)

private val SilverGlossDecor = AppThemeDecor(
    heroStart = Color(0xFFFAFBFC),
    heroMiddle = Color(0xFFE4E8EB),
    heroEnd = Color(0xFFBBC3CA),
    heroContent = Color(0xFF26313A),
    heroMuted = Color(0xFF5E6A74),
    heroDivider = Color(0xFF53616D).copy(alpha = .20f),
    heroStatSurface = Color.White.copy(alpha = .68f),
    heroPayContainer = Color(0xFF566573),
    heroPayContent = Color.White,
    accountSelectorContainer = Color(0xFFF1F3F5),
    cardContainer = Color(0xFFFCFDFE),
    cardOutline = Color(0xFFD1D7DC),
    activeNavContainer = Color(0xFFE0E5E9),
    useLightHero = true,
)

/** User-selected interface scale, applied on top of the adaptive density. */
enum class UiScale(val storageKey: String, val factor: Float, val title: String) {
    COMPACT("compact", 0.90f, "90%"),
    NORMAL("normal", 1.00f, "100%"),
    LARGE("large", 1.10f, "110%");

    companion object {
        fun fromStorage(value: String?): UiScale = entries.firstOrNull { it.storageKey == value } ?: NORMAL
    }
}

/**
 * Slightly denser type scale than the Material default: section and top-bar titles were 22 sp
 * and dominated the cards. Body text keeps its standard size for readability.
 */
private val GasTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp),
        headlineSmall = base.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = base.titleLarge.copy(fontSize = 19.sp, lineHeight = 25.sp),
        titleMedium = base.titleMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
    )
}

val LocalAppThemeMode = staticCompositionLocalOf { AppThemeMode.CLASSIC }
val LocalAppThemeDecor = staticCompositionLocalOf { ClassicDecor }

/**
 * Tiny process-wide theme controller. The current selection is persisted and also exposed as Compose State,
 * so changing it in Settings immediately recomposes the root GasTheme without recreating activities.
 */
object AppThemeController {
    private const val PREFS = "gaslk_ui_theme_v1"
    private const val KEY = "theme"
    private const val KEY_SCALE = "ui_scale"
    private val mutableMode = mutableStateOf(AppThemeMode.CLASSIC)
    private val mutableScale = mutableStateOf(UiScale.NORMAL)

    val scaleState: State<UiScale> get() = mutableScale
    private var initialized = false

    val modeState: State<AppThemeMode> get() = mutableMode
    val current: AppThemeMode get() = mutableMode.value

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mutableMode.value = AppThemeMode.fromStorage(prefs.getString(KEY, null))
        mutableScale.value = UiScale.fromStorage(prefs.getString(KEY_SCALE, null))
        initialized = true
    }

    @Synchronized
    fun set(context: Context, mode: AppThemeMode) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, mode.storageKey)
            .apply()
        mutableMode.value = mode
    }

    @Synchronized
    fun setScale(context: Context, scale: UiScale) {
        ensureInitialized(context)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCALE, scale.storageKey)
            .apply()
        mutableScale.value = scale
    }
}

@Composable
fun GasTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    AppThemeController.ensureInitialized(context)
    val mode = AppThemeController.modeState.value
    val colors = when (mode) {
        AppThemeMode.CLASSIC -> if (isSystemInDarkTheme()) ClassicDark else ClassicLight
        AppThemeMode.ARCTIC_BLUE -> Arctic
        AppThemeMode.ICE_GLASS -> IceGlass
        AppThemeMode.SOFT_LIME -> SoftLime
        AppThemeMode.SILVER_GLOSS -> SilverGloss
    }
    val decor = when (mode) {
        AppThemeMode.CLASSIC -> ClassicDecor
        AppThemeMode.ARCTIC_BLUE -> ArcticDecor
        AppThemeMode.ICE_GLASS -> IceDecor
        AppThemeMode.SOFT_LIME -> SoftLimeDecor
        AppThemeMode.SILVER_GLOSS -> SilverGlossDecor
    }

    /*
     * The financial hero now has one geometry profile for Classic and Arctic. Classic remains a
     * distinct user-selected theme (AppThemeController.current == CLASSIC) and keeps its own
     * Material/Decor palette; only layout/background-profile decisions see the modern Arctic
     * profile. This removes the legacy flame Canvas that visually looked like an extra divider.
     */
    val heroLayoutMode = when (mode) {
        AppThemeMode.CLASSIC -> AppThemeMode.ARCTIC_BLUE
        AppThemeMode.SOFT_LIME, AppThemeMode.SILVER_GLOSS -> AppThemeMode.ICE_GLASS
        else -> mode
    }

    CompositionLocalProvider(
        LocalAppThemeMode provides heroLayoutMode,
        LocalAppThemeDecor provides decor,
    ) {
        AdaptiveDensity(userScale = AppThemeController.scaleState.value.factor) {
            MaterialTheme(
                colorScheme = colors,
                typography = GasTypography,
                content = content,
            )
        }
    }
}
