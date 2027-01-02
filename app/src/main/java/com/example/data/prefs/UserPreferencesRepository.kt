package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.beeSurfDataStore: DataStore<Preferences> by preferencesDataStore(name = "beesurf_preferences")

enum class SearchEngineOption(
    val id: String,
    val displayName: String,
    val queryTemplate: String
) {
    GOOGLE("GOOGLE", "Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DUCKDUCKGO", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("BRAVE", "Brave Search", "https://search.brave.com/search?q=%s"),
    BING("BING", "Bing", "https://www.bing.com/search?q=%s"),
    STARTPAGE("STARTPAGE", "Startpage", "https://www.startpage.com/sp/search?query=%s");

    companion object {
        fun fromId(id: String): SearchEngineOption = entries.firstOrNull { it.id == id } ?: GOOGLE
    }
}

enum class WallpaperOption(val id: String, val label: String) {
    CITY_TWILIGHT("CITY_TWILIGHT", "Twilight Skyline"),
    LIQUID_AURORA("LIQUID_AURORA", "Obsidian Glass Waves"),
    OBSIDIAN_MINIMAL("OBSIDIAN_MINIMAL", "Pure Dark Obsidian"),
    CUSTOM_URI("CUSTOM_URI", "Custom Photo");

    companion object {
        fun fromId(id: String): WallpaperOption = entries.firstOrNull { it.id == id } ?: OBSIDIAN_MINIMAL
    }
}

enum class DohProviderOption(val id: String, val label: String, val endpoint: String) {
    CLOUDFLARE("CLOUDFLARE", "Cloudflare 1.1.1.1", "https://cloudflare-dns.com/dns-query"),
    QUAD9("QUAD9", "Quad9 Security", "https://dns.quad9.net/dns-query"),
    GOOGLE("GOOGLE", "Google Public DNS", "https://dns.google/dns-query"),
    SYSTEM("SYSTEM", "System Private DNS", "System Default");

    companion object {
        fun fromId(id: String): DohProviderOption = entries.firstOrNull { it.id == id } ?: CLOUDFLARE
    }
}

data class UserPreferences(
    val profileName: String = "TechieBeeOP",
    val profileAvatarUri: String = "",
    val glassTranslucency: Float = 0.42f,
    val glassBlurDp: Float = 20f,
    val glassReflection: Float = 0.22f,
    val themeModeId: String = "DARK_OBSIDIAN",
    val accentColorId: String = "PERIWINKLE",
    val wallpaperId: String = WallpaperOption.OBSIDIAN_MINIMAL.id,
    val customWallpaperUri: String = "",
    val speedDialLayout: String = "BENTO", // BENTO or GRID
    val showGreetingWidget: Boolean = true,
    val showSpeedDialWidget: Boolean = true,
    val searchEngineId: String = SearchEngineOption.GOOGLE.id,
    val adBlockerEnabled: Boolean = true,
    val httpsOnlyEnabled: Boolean = true,
    val doNotTrackEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val dohProviderId: String = DohProviderOption.CLOUDFLARE.id,
    val wifiOnlyDownloads: Boolean = false,
    val autoDetectMedia: Boolean = true,
    val preferredCastMode: String = "SYSTEM_CAST",
    val activeWeb3ChainId: String = "eip155:1",
    val customWeb3NetworksJson: String = "[]",
    val hiddenWeb3NetworkIds: String = "",
    val hiddenWeb3TokenIds: String = "",
    val customRpcUrl: String = "",
    val dappInjectionEnabled: Boolean = true,
    val walletAutoLockMinutes: Int = 5,
    val desktopModeEnabled: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val downloadPartsPerFile: Int = 8,
    val speedLimitEnabled: Boolean = false,
    val speedLimitKbPerSec: Int = 512,
    val applySpeedLimitToAll: Boolean = true,
    val autoCaptchaEnabled: Boolean = true,
    val captchaSolverApiKey: String = "",
    val browserMenuOrderCsv: String = "",
    val browserMenuHiddenCsv: String = "",
    val onboardingCompleted: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private val sharedPrefs by lazy {
        context.getSharedPreferences("beesurf_user_prefs", Context.MODE_PRIVATE)
    }

    private object Keys {
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_AVATAR_URI = stringPreferencesKey("profile_avatar_uri")
        val GLASS_TRANSLUCENCY = floatPreferencesKey("glass_translucency")
        val GLASS_BLUR_DP = floatPreferencesKey("glass_blur_dp")
        val GLASS_REFLECTION = floatPreferencesKey("glass_reflection")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val WALLPAPER_ID = stringPreferencesKey("wallpaper_id")
        val CUSTOM_WALLPAPER_URI = stringPreferencesKey("custom_wallpaper_uri")
        val SPEED_DIAL_LAYOUT = stringPreferencesKey("speed_dial_layout")
        val SHOW_GREETING = booleanPreferencesKey("show_greeting")
        val SHOW_SPEED_DIAL = booleanPreferencesKey("show_speed_dial")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val AD_BLOCKER = booleanPreferencesKey("ad_blocker")
        val HTTPS_ONLY = booleanPreferencesKey("https_only")
        val DO_NOT_TRACK = booleanPreferencesKey("do_not_track")
        val BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val AUTO_DETECT_MEDIA = booleanPreferencesKey("auto_detect_media")
        val PREFERRED_CAST_MODE = stringPreferencesKey("preferred_cast_mode")
        val ACTIVE_WEB3_CHAIN = stringPreferencesKey("active_web3_chain")
        val CUSTOM_WEB3_NETWORKS_JSON = stringPreferencesKey("custom_web3_networks_json")
        val HIDDEN_WEB3_NETWORK_IDS = stringPreferencesKey("hidden_web3_network_ids")
        val HIDDEN_WEB3_TOKEN_IDS = stringPreferencesKey("hidden_web3_token_ids")
        val CUSTOM_RPC_URL = stringPreferencesKey("custom_rpc_url")
        val DAPP_INJECTION = booleanPreferencesKey("dapp_injection")
        val WALLET_LOCK_MIN = intPreferencesKey("wallet_lock_min")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val MAX_CONCURRENT_DL = intPreferencesKey("max_concurrent_downloads")
        val DL_PARTS_PER_FILE = intPreferencesKey("download_parts_per_file")
        val SPEED_LIMIT_ENABLED = booleanPreferencesKey("speed_limit_enabled")
        val SPEED_LIMIT_KB = intPreferencesKey("speed_limit_kb")
        val APPLY_SPEED_ALL = booleanPreferencesKey("apply_speed_limit_all")
        val AUTO_CAPTCHA = booleanPreferencesKey("auto_captcha")
        val CAPTCHA_API_KEY = stringPreferencesKey("captcha_api_key")
        val BROWSER_MENU_ORDER_CSV = stringPreferencesKey("browser_menu_order_csv")
        val BROWSER_MENU_HIDDEN_CSV = stringPreferencesKey("browser_menu_hidden_csv")
    }

    val preferencesFlow: Flow<UserPreferences> = context.beeSurfDataStore.data.map { p ->
        val spTrans = if (sharedPrefs.contains("glass_translucency")) sharedPrefs.getFloat("glass_translucency", 0.42f) else null
        val spBlur = if (sharedPrefs.contains("glass_blur_dp")) sharedPrefs.getFloat("glass_blur_dp", 20f) else null
        val spReflect = if (sharedPrefs.contains("glass_reflection")) sharedPrefs.getFloat("glass_reflection", 0.22f) else null
        val spAdBlock = if (sharedPrefs.contains("ad_blocker_master")) sharedPrefs.getBoolean("ad_blocker_master", true) else null
        val spAutoCaptcha = if (sharedPrefs.contains("auto_captcha_enabled")) sharedPrefs.getBoolean("auto_captcha_enabled", true) else null
        val spCaptchaKey = if (sharedPrefs.contains("captcha_solver_api_key")) sharedPrefs.getString("captcha_solver_api_key", "") else null

        UserPreferences(
            profileName = p[Keys.PROFILE_NAME] ?: "TechieBeeOP",
            profileAvatarUri = p[Keys.PROFILE_AVATAR_URI] ?: "",
            glassTranslucency = (spTrans ?: p[Keys.GLASS_TRANSLUCENCY] ?: 0.42f).coerceIn(0.05f, 0.85f),
            glassBlurDp = (spBlur ?: p[Keys.GLASS_BLUR_DP] ?: 20f).coerceIn(0f, 35f),
            glassReflection = (spReflect ?: p[Keys.GLASS_REFLECTION] ?: 0.22f).coerceIn(0.05f, 0.80f),
            themeModeId = p[Keys.THEME_MODE] ?: "DARK_OBSIDIAN",
            accentColorId = p[Keys.ACCENT_COLOR] ?: "PERIWINKLE",
            wallpaperId = p[Keys.WALLPAPER_ID] ?: WallpaperOption.OBSIDIAN_MINIMAL.id,
            customWallpaperUri = p[Keys.CUSTOM_WALLPAPER_URI] ?: "",
            speedDialLayout = p[Keys.SPEED_DIAL_LAYOUT] ?: "BENTO",
            showGreetingWidget = p[Keys.SHOW_GREETING] ?: true,
            showSpeedDialWidget = p[Keys.SHOW_SPEED_DIAL] ?: true,
            searchEngineId = p[Keys.SEARCH_ENGINE] ?: SearchEngineOption.GOOGLE.id,
            adBlockerEnabled = spAdBlock ?: p[Keys.AD_BLOCKER] ?: true,
            httpsOnlyEnabled = p[Keys.HTTPS_ONLY] ?: true,
            doNotTrackEnabled = p[Keys.DO_NOT_TRACK] ?: true,
            blockThirdPartyCookies = p[Keys.BLOCK_THIRD_PARTY_COOKIES] ?: false,
            dohProviderId = p[Keys.DOH_PROVIDER] ?: DohProviderOption.CLOUDFLARE.id,
            wifiOnlyDownloads = p[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
            autoDetectMedia = p[Keys.AUTO_DETECT_MEDIA] ?: true,
            preferredCastMode = p[Keys.PREFERRED_CAST_MODE] ?: "SYSTEM_CAST",
            activeWeb3ChainId = p[Keys.ACTIVE_WEB3_CHAIN] ?: "eip155:1",
            customWeb3NetworksJson = p[Keys.CUSTOM_WEB3_NETWORKS_JSON] ?: "[]",
            hiddenWeb3NetworkIds = p[Keys.HIDDEN_WEB3_NETWORK_IDS] ?: "",
            hiddenWeb3TokenIds = p[Keys.HIDDEN_WEB3_TOKEN_IDS] ?: "",
            customRpcUrl = p[Keys.CUSTOM_RPC_URL] ?: "",
            dappInjectionEnabled = p[Keys.DAPP_INJECTION] ?: true,
            walletAutoLockMinutes = p[Keys.WALLET_LOCK_MIN] ?: 5,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            desktopModeEnabled = p[Keys.DESKTOP_MODE] ?: false,
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT_DL] ?: 2).coerceIn(1, 6),
            downloadPartsPerFile = (p[Keys.DL_PARTS_PER_FILE] ?: 8).coerceIn(1, 16),
            speedLimitEnabled = p[Keys.SPEED_LIMIT_ENABLED] ?: false,
            speedLimitKbPerSec = (p[Keys.SPEED_LIMIT_KB] ?: 512).coerceIn(64, 10240),
            applySpeedLimitToAll = p[Keys.APPLY_SPEED_ALL] ?: true,
            autoCaptchaEnabled = spAutoCaptcha ?: p[Keys.AUTO_CAPTCHA] ?: true,
            captchaSolverApiKey = spCaptchaKey ?: p[Keys.CAPTCHA_API_KEY] ?: "",
            browserMenuOrderCsv = p[Keys.BROWSER_MENU_ORDER_CSV] ?: "",
            browserMenuHiddenCsv = p[Keys.BROWSER_MENU_HIDDEN_CSV] ?: ""
        )
    }

    suspend fun updateProfileName(name: String) {
        val clean = name.trim().ifEmpty { "TechieBeeOP" }.take(32)
        context.beeSurfDataStore.edit { it[Keys.PROFILE_NAME] = clean }
    }

    suspend fun updateProfileAvatarUri(uri: String) {
        context.beeSurfDataStore.edit { it[Keys.PROFILE_AVATAR_URI] = uri }
    }

    suspend fun updateGlassTranslucency(value: Float) {
        val clamped = value.coerceIn(0.05f, 0.85f)
        sharedPrefs.edit().putFloat("glass_translucency", clamped).apply()
        context.beeSurfDataStore.edit { it[Keys.GLASS_TRANSLUCENCY] = clamped }
    }

    suspend fun updateGlassBlurDp(value: Float) {
        val clamped = value.coerceIn(0f, 35f)
        sharedPrefs.edit().putFloat("glass_blur_dp", clamped).apply()
        context.beeSurfDataStore.edit { it[Keys.GLASS_BLUR_DP] = clamped }
    }

    suspend fun updateGlassReflection(value: Float) {
        val clamped = value.coerceIn(0.05f, 0.80f)
        sharedPrefs.edit().putFloat("glass_reflection", clamped).apply()
        context.beeSurfDataStore.edit { it[Keys.GLASS_REFLECTION] = clamped }
    }

    suspend fun updateThemeMode(modeId: String) {
        context.beeSurfDataStore.edit { it[Keys.THEME_MODE] = modeId }
    }

    suspend fun updateAccentColor(accentId: String) {
        context.beeSurfDataStore.edit { it[Keys.ACCENT_COLOR] = accentId }
    }

    suspend fun updateWallpaper(wallpaperId: String, customUri: String? = null) {
        context.beeSurfDataStore.edit {
            it[Keys.WALLPAPER_ID] = wallpaperId
            if (customUri != null) {
                it[Keys.CUSTOM_WALLPAPER_URI] = customUri
            }
        }
    }

    suspend fun updateSpeedDialLayout(layout: String) {
        context.beeSurfDataStore.edit { it[Keys.SPEED_DIAL_LAYOUT] = layout }
    }

    suspend fun updateShowGreetingWidget(show: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.SHOW_GREETING] = show }
    }

    suspend fun updateShowSpeedDialWidget(show: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.SHOW_SPEED_DIAL] = show }
    }

    suspend fun updateSearchEngine(engineId: String) {
        context.beeSurfDataStore.edit { it[Keys.SEARCH_ENGINE] = engineId }
    }

    suspend fun updateAdBlockerEnabled(enabled: Boolean) {
        sharedPrefs.edit().putBoolean("ad_blocker_master", enabled).apply()
        context.beeSurfDataStore.edit { it[Keys.AD_BLOCKER] = enabled }
    }

    suspend fun updateHttpsOnlyEnabled(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.HTTPS_ONLY] = enabled }
    }

    suspend fun updateDoNotTrackEnabled(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.DO_NOT_TRACK] = enabled }
    }

    suspend fun updateBlockThirdPartyCookies(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.BLOCK_THIRD_PARTY_COOKIES] = enabled }
    }

    suspend fun updateDohProvider(providerId: String) {
        context.beeSurfDataStore.edit { it[Keys.DOH_PROVIDER] = providerId }
    }

    suspend fun updateWifiOnlyDownloads(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
    }

    suspend fun updateAutoDetectMedia(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.AUTO_DETECT_MEDIA] = enabled }
    }

    suspend fun updateActiveWeb3Chain(chainId: String) {
        context.beeSurfDataStore.edit { it[Keys.ACTIVE_WEB3_CHAIN] = chainId }
    }

    suspend fun updateCustomWeb3NetworksJson(json: String) {
        context.beeSurfDataStore.edit { it[Keys.CUSTOM_WEB3_NETWORKS_JSON] = json }
    }

    suspend fun updateHiddenWeb3NetworkIds(csv: String) {
        context.beeSurfDataStore.edit { it[Keys.HIDDEN_WEB3_NETWORK_IDS] = csv }
    }

    suspend fun updateHiddenWeb3TokenIds(csv: String) {
        context.beeSurfDataStore.edit { it[Keys.HIDDEN_WEB3_TOKEN_IDS] = csv }
    }

    suspend fun updateCustomRpcUrl(url: String) {
        context.beeSurfDataStore.edit { it[Keys.CUSTOM_RPC_URL] = url.trim() }
    }

    suspend fun updateDappInjectionEnabled(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.DAPP_INJECTION] = enabled }
    }

    suspend fun updateWalletAutoLockMinutes(minutes: Int) {
        context.beeSurfDataStore.edit { it[Keys.WALLET_LOCK_MIN] = minutes.coerceIn(1, 60) }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun updateDesktopModeEnabled(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun updateMaxConcurrentDownloads(count: Int) {
        context.beeSurfDataStore.edit { it[Keys.MAX_CONCURRENT_DL] = count.coerceIn(1, 6) }
    }

    suspend fun updateDownloadPartsPerFile(parts: Int) {
        context.beeSurfDataStore.edit { it[Keys.DL_PARTS_PER_FILE] = parts.coerceIn(1, 16) }
    }

    suspend fun updateSpeedLimitEnabled(enabled: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.SPEED_LIMIT_ENABLED] = enabled }
    }

    suspend fun updateSpeedLimitKbPerSec(kb: Int) {
        context.beeSurfDataStore.edit { it[Keys.SPEED_LIMIT_KB] = kb.coerceIn(64, 10240) }
    }

    suspend fun updateApplySpeedLimitToAll(apply: Boolean) {
        context.beeSurfDataStore.edit { it[Keys.APPLY_SPEED_ALL] = apply }
    }

    suspend fun updateAutoCaptchaEnabled(enabled: Boolean) {
        sharedPrefs.edit().putBoolean("auto_captcha_enabled", enabled).apply()
        context.beeSurfDataStore.edit { it[Keys.AUTO_CAPTCHA] = enabled }
    }

    suspend fun updateCaptchaSolverApiKey(apiKey: String) {
        val clean = apiKey.trim()
        sharedPrefs.edit().putString("captcha_solver_api_key", clean).apply()
        context.beeSurfDataStore.edit { it[Keys.CAPTCHA_API_KEY] = clean }
    }

    suspend fun updateBrowserMenuOrderCsv(csv: String) {
        context.beeSurfDataStore.edit { it[Keys.BROWSER_MENU_ORDER_CSV] = csv }
    }

    suspend fun updateBrowserMenuHiddenCsv(csv: String) {
        context.beeSurfDataStore.edit { it[Keys.BROWSER_MENU_HIDDEN_CSV] = csv }
    }
}
