package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ListDensity
import com.example.data.model.SavedWorkspace
import com.example.data.model.ScanIntensity
import com.example.data.model.ScanMode
import com.example.data.model.SmartRule
import com.example.data.model.SortField
import com.example.data.model.ViewMode
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MotionPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "filenode_prefs")

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val accentIndex: Int = 0, // 0 = #FF292F Nothing Red
    val showClock: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val showExtensions: Boolean = true,
    val showThumbnails: Boolean = true,
    val foldersFirst: Boolean = true,
    val safetyMode: Boolean = true,
    val useRecycleBin: Boolean = true,
    val confirmDeletes: Boolean = true,
    val hapticFeedback: Boolean = true,
    val reducedMotion: Boolean = false,
    val motionPreset: MotionPreset = MotionPreset.BALANCED,
    val animatedClock: Boolean = true,
    val decorativeDotInteractions: Boolean = true,
    val animatedStorageCharts: Boolean = true,
    val sharedElementTransitions: Boolean = true,
    val animationSpeedScale: Float = 1.0f,
    val followSystemMotion: Boolean = true,
    val viewMode: ViewMode = ViewMode.STANDARD_LIST,
    val listDensity: ListDensity = ListDensity.STANDARD,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val dashboardOrder: List<String> = listOf("files", "archive", "hidden", "vault", "analyzer", "tools"),
    val hiddenDashboardCards: Set<String> = emptySet(),
    val showRecentModule: Boolean = true,
    val showFavouritesModule: Boolean = false,
    val showStorageFooter: Boolean = true,
    val bookmarks: List<String> = emptyList(),
    val favourites: List<String> = emptyList(),
    val recentFiles: List<String> = emptyList(),
    val recentArchives: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val savedSearches: List<String> = emptyList(),
    val pinnedTools: Set<String> = setOf("compress"),
    val hiddenTools: Set<String> = emptySet(),
    val vaultPinHash: String? = null,
    val vaultSalt: String? = null,
    val vaultBiometricEnabled: Boolean = false,
    val vaultAutoLockSeconds: Int = 60,
    val vaultLockOnBackground: Boolean = true,
    val vaultSensitivePreviewProtection: Boolean = true,
    val vaultDisguisedMode: Boolean = false,
    val vaultPrimaryAuthMethod: String = "PIN",
    val vaultFailedAttempts: Int = 0,
    val vaultLockoutUntilMillis: Long = 0L,
    val smartRules: List<SmartRule> = emptyList(),
    val workspaces: List<SavedWorkspace> = emptyList(),
    val startupPath: String = "",
    val restoreLastSession: Boolean = true,
    val lastVisitedPath: String = "",
    val toolDestinations: Map<String, String> = emptyMap(),
    val defaultScanMode: ScanMode = ScanMode.QUICK,
    val scanIntensity: ScanIntensity = ScanIntensity.BALANCED,
    val scanLargeThresholdMb: Int = 50,
    val scanOldAgeDays: Int = 180,
    val scanIncludeHidden: Boolean = true,
    val scanAutoRefresh: Boolean = true,
    val scanBackgroundEnabled: Boolean = true,
    val scanExcludedFolders: Set<String> = emptySet(),
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_INDEX = intPreferencesKey("accent_index")
        val SHOW_CLOCK = booleanPreferencesKey("show_clock")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val SHOW_EXTENSIONS = booleanPreferencesKey("show_extensions")
        val SHOW_THUMBNAILS = booleanPreferencesKey("show_thumbnails")
        val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
        val SAFETY_MODE = booleanPreferencesKey("safety_mode")
        val USE_RECYCLE_BIN = booleanPreferencesKey("use_recycle_bin")
        val CONFIRM_DELETES = booleanPreferencesKey("confirm_deletes")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val MOTION_PRESET = stringPreferencesKey("motion_preset")
        val ANIMATED_CLOCK = booleanPreferencesKey("animated_clock")
        val DECORATIVE_DOT_INTERACTIONS = booleanPreferencesKey("decorative_dot_interactions")
        val ANIMATED_STORAGE_CHARTS = booleanPreferencesKey("animated_storage_charts")
        val SHARED_ELEMENT_TRANSITIONS = booleanPreferencesKey("shared_element_transitions")
        val ANIMATION_SPEED_SCALE = floatPreferencesKey("animation_speed_scale")
        val FOLLOW_SYSTEM_MOTION = booleanPreferencesKey("follow_system_motion")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val LIST_DENSITY = stringPreferencesKey("list_density")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val DASHBOARD_ORDER = stringPreferencesKey("dashboard_order")
        val HIDDEN_DASHBOARD_CARDS = stringPreferencesKey("hidden_dashboard_cards")
        val SHOW_RECENT_MODULE = booleanPreferencesKey("show_recent_module")
        val SHOW_FAVOURITES_MODULE = booleanPreferencesKey("show_favourites_module")
        val SHOW_STORAGE_FOOTER = booleanPreferencesKey("show_storage_footer")
        val BOOKMARKS = stringPreferencesKey("bookmarks")
        val FAVOURITES = stringPreferencesKey("favourites")
        val RECENT_FILES = stringPreferencesKey("recent_files")
        val RECENT_ARCHIVES = stringPreferencesKey("recent_archives")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val SAVED_SEARCHES = stringPreferencesKey("saved_searches")
        val PINNED_TOOLS = stringPreferencesKey("pinned_tools")
        val HIDDEN_TOOLS = stringPreferencesKey("hidden_tools")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_SALT = stringPreferencesKey("vault_salt")
        val VAULT_BIOMETRIC = booleanPreferencesKey("vault_biometric")
        val VAULT_AUTOLOCK_SEC = intPreferencesKey("vault_autolock_sec")
        val VAULT_LOCK_ON_BG = booleanPreferencesKey("vault_lock_on_bg")
        val VAULT_PREVIEW_PROTECT = booleanPreferencesKey("vault_preview_protect")
        val VAULT_DISGUISED = booleanPreferencesKey("vault_disguised")
        val VAULT_AUTH_METHOD = stringPreferencesKey("vault_auth_method")
        val VAULT_FAILED_ATTEMPTS = intPreferencesKey("vault_failed_attempts")
        val VAULT_LOCKOUT_UNTIL = longPreferencesKey("vault_lockout_until")
        val SMART_RULES = stringPreferencesKey("smart_rules")
        val WORKSPACES = stringPreferencesKey("workspaces")
        val STARTUP_PATH = stringPreferencesKey("startup_path")
        val RESTORE_SESSION = booleanPreferencesKey("restore_session")
        val LAST_VISITED_PATH = stringPreferencesKey("last_visited_path")
        val TOOL_DESTINATIONS = stringPreferencesKey("tool_destinations")
        val DEFAULT_SCAN_MODE = stringPreferencesKey("default_scan_mode")
        val SCAN_INTENSITY = stringPreferencesKey("scan_intensity")
        val SCAN_LARGE_THRESHOLD_MB = intPreferencesKey("scan_large_threshold_mb")
        val SCAN_OLD_AGE_DAYS = intPreferencesKey("scan_old_age_days")
        val SCAN_INCLUDE_HIDDEN = booleanPreferencesKey("scan_include_hidden")
        val SCAN_AUTO_REFRESH = booleanPreferencesKey("scan_auto_refresh")
        val SCAN_BACKGROUND_ENABLED = booleanPreferencesKey("scan_background_enabled")
        val SCAN_EXCLUDED_FOLDERS = stringPreferencesKey("scan_excluded_folders")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.LIGHT,
            accentIndex = prefs[Keys.ACCENT_INDEX] ?: 0,
            showClock = prefs[Keys.SHOW_CLOCK] ?: true,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            showExtensions = prefs[Keys.SHOW_EXTENSIONS] ?: true,
            showThumbnails = prefs[Keys.SHOW_THUMBNAILS] ?: true,
            foldersFirst = prefs[Keys.FOLDERS_FIRST] ?: true,
            safetyMode = prefs[Keys.SAFETY_MODE] ?: true,
            useRecycleBin = prefs[Keys.USE_RECYCLE_BIN] ?: true,
            confirmDeletes = prefs[Keys.CONFIRM_DELETES] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            motionPreset = prefs[Keys.MOTION_PRESET]?.let { runCatching { MotionPreset.valueOf(it) }.getOrNull() }
                ?: if (prefs[Keys.REDUCED_MOTION] == true) MotionPreset.REDUCED else MotionPreset.BALANCED,
            animatedClock = prefs[Keys.ANIMATED_CLOCK] ?: true,
            decorativeDotInteractions = prefs[Keys.DECORATIVE_DOT_INTERACTIONS] ?: true,
            animatedStorageCharts = prefs[Keys.ANIMATED_STORAGE_CHARTS] ?: true,
            sharedElementTransitions = prefs[Keys.SHARED_ELEMENT_TRANSITIONS] ?: true,
            animationSpeedScale = prefs[Keys.ANIMATION_SPEED_SCALE] ?: 1.0f,
            followSystemMotion = prefs[Keys.FOLLOW_SYSTEM_MOTION] ?: true,
            viewMode = prefs[Keys.VIEW_MODE]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() }
                ?: ViewMode.STANDARD_LIST,
            listDensity = prefs[Keys.LIST_DENSITY]?.let { runCatching { ListDensity.valueOf(it) }.getOrNull() }
                ?: ListDensity.STANDARD,
            sortField = prefs[Keys.SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() }
                ?: SortField.NAME,
            sortAscending = prefs[Keys.SORT_ASC] ?: true,
            dashboardOrder = decodeStringList(prefs[Keys.DASHBOARD_ORDER]).ifEmpty {
                listOf("files", "archive", "hidden", "vault", "analyzer", "tools")
            },
            hiddenDashboardCards = decodeStringList(prefs[Keys.HIDDEN_DASHBOARD_CARDS]).toSet(),
            showRecentModule = prefs[Keys.SHOW_RECENT_MODULE] ?: true,
            showFavouritesModule = prefs[Keys.SHOW_FAVOURITES_MODULE] ?: false,
            showStorageFooter = prefs[Keys.SHOW_STORAGE_FOOTER] ?: true,
            bookmarks = decodeStringList(prefs[Keys.BOOKMARKS]),
            favourites = decodeStringList(prefs[Keys.FAVOURITES]),
            recentFiles = decodeStringList(prefs[Keys.RECENT_FILES]),
            recentArchives = decodeStringList(prefs[Keys.RECENT_ARCHIVES]),
            recentSearches = decodeStringList(prefs[Keys.RECENT_SEARCHES]),
            savedSearches = decodeStringList(prefs[Keys.SAVED_SEARCHES]),
            pinnedTools = decodeStringList(prefs[Keys.PINNED_TOOLS]).ifEmpty { listOf("compress") }.toSet(),
            hiddenTools = decodeStringList(prefs[Keys.HIDDEN_TOOLS]).toSet(),
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH],
            vaultSalt = prefs[Keys.VAULT_SALT],
            vaultBiometricEnabled = prefs[Keys.VAULT_BIOMETRIC] ?: false,
            vaultAutoLockSeconds = prefs[Keys.VAULT_AUTOLOCK_SEC] ?: 60,
            vaultLockOnBackground = prefs[Keys.VAULT_LOCK_ON_BG] ?: true,
            vaultSensitivePreviewProtection = prefs[Keys.VAULT_PREVIEW_PROTECT] ?: true,
            vaultDisguisedMode = prefs[Keys.VAULT_DISGUISED] ?: false,
            vaultPrimaryAuthMethod = prefs[Keys.VAULT_AUTH_METHOD] ?: "PIN",
            vaultFailedAttempts = prefs[Keys.VAULT_FAILED_ATTEMPTS] ?: 0,
            vaultLockoutUntilMillis = prefs[Keys.VAULT_LOCKOUT_UNTIL] ?: 0L,
            smartRules = decodeRules(prefs[Keys.SMART_RULES]),
            workspaces = decodeWorkspaces(prefs[Keys.WORKSPACES]),
            startupPath = prefs[Keys.STARTUP_PATH] ?: "",
            restoreLastSession = prefs[Keys.RESTORE_SESSION] ?: true,
            lastVisitedPath = prefs[Keys.LAST_VISITED_PATH] ?: "",
            toolDestinations = decodeStringMap(prefs[Keys.TOOL_DESTINATIONS]),
            defaultScanMode = prefs[Keys.DEFAULT_SCAN_MODE]?.let { runCatching { ScanMode.valueOf(it) }.getOrNull() }
                ?: ScanMode.QUICK,
            scanIntensity = prefs[Keys.SCAN_INTENSITY]?.let { runCatching { ScanIntensity.valueOf(it) }.getOrNull() }
                ?: ScanIntensity.BALANCED,
            scanLargeThresholdMb = prefs[Keys.SCAN_LARGE_THRESHOLD_MB] ?: 50,
            scanOldAgeDays = prefs[Keys.SCAN_OLD_AGE_DAYS] ?: 180,
            scanIncludeHidden = prefs[Keys.SCAN_INCLUDE_HIDDEN] ?: true,
            scanAutoRefresh = prefs[Keys.SCAN_AUTO_REFRESH] ?: true,
            scanBackgroundEnabled = prefs[Keys.SCAN_BACKGROUND_ENABLED] ?: true,
            scanExcludedFolders = decodeStringList(prefs[Keys.SCAN_EXCLUDED_FOLDERS]).toSet(),
        )
    }

    suspend fun updateBoolean(keyName: String, value: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[booleanPreferencesKey(keyName)] = value
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultScanMode(mode: ScanMode) {
        context.dataStore.edit { it[Keys.DEFAULT_SCAN_MODE] = mode.name }
    }

    suspend fun setScanIntensity(intensity: ScanIntensity) {
        context.dataStore.edit { it[Keys.SCAN_INTENSITY] = intensity.name }
    }

    suspend fun setScanLargeThresholdMb(mb: Int) {
        context.dataStore.edit { it[Keys.SCAN_LARGE_THRESHOLD_MB] = mb.coerceIn(5, 1024) }
    }

    suspend fun setScanOldAgeDays(days: Int) {
        context.dataStore.edit { it[Keys.SCAN_OLD_AGE_DAYS] = days.coerceIn(7, 1825) }
    }

    suspend fun setScanExcludedFolders(paths: Set<String>) {
        context.dataStore.edit { it[Keys.SCAN_EXCLUDED_FOLDERS] = encodeStringList(paths.toList()) }
    }

    suspend fun setAccentIndex(index: Int) {
        context.dataStore.edit { it[Keys.ACCENT_INDEX] = index }
    }

    suspend fun setMotionPreset(preset: MotionPreset) {
        context.dataStore.edit {
            it[Keys.MOTION_PRESET] = preset.name
            it[Keys.REDUCED_MOTION] = preset == MotionPreset.REDUCED
        }
    }

    suspend fun setAnimationSpeedScale(scale: Float) {
        context.dataStore.edit { it[Keys.ANIMATION_SPEED_SCALE] = scale.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setViewMode(mode: ViewMode) {
        context.dataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    }

    suspend fun setListDensity(density: ListDensity) {
        context.dataStore.edit { it[Keys.LIST_DENSITY] = density.name }
    }

    suspend fun setSort(field: SortField, ascending: Boolean) {
        context.dataStore.edit {
            it[Keys.SORT_FIELD] = field.name
            it[Keys.SORT_ASC] = ascending
        }
    }

    suspend fun setLastVisitedPath(path: String) {
        context.dataStore.edit { it[Keys.LAST_VISITED_PATH] = path }
    }

    suspend fun setStartupPath(path: String) {
        context.dataStore.edit { it[Keys.STARTUP_PATH] = path }
    }

    suspend fun saveToolDestination(toolId: String, path: String) {
        if (toolId.isBlank() || path.isBlank()) return
        context.dataStore.edit { prefs ->
            val map = decodeStringMap(prefs[Keys.TOOL_DESTINATIONS]).toMutableMap()
            map[toolId] = path
            prefs[Keys.TOOL_DESTINATIONS] = encodeStringMap(map)
        }
    }

    suspend fun setDashboardOrder(order: List<String>) {
        context.dataStore.edit { it[Keys.DASHBOARD_ORDER] = encodeStringList(order) }
    }

    suspend fun setHiddenDashboardCards(hidden: Set<String>) {
        context.dataStore.edit { it[Keys.HIDDEN_DASHBOARD_CARDS] = encodeStringList(hidden.toList()) }
    }

    suspend fun toggleBookmark(path: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.BOOKMARKS]).toMutableList()
            if (current.contains(path)) current.remove(path) else current.add(0, path)
            prefs[Keys.BOOKMARKS] = encodeStringList(current.take(25))
        }
    }

    suspend fun toggleFavourite(path: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.FAVOURITES]).toMutableList()
            if (current.contains(path)) current.remove(path) else current.add(0, path)
            prefs[Keys.FAVOURITES] = encodeStringList(current.take(50))
        }
    }

    suspend fun addRecentFile(path: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.RECENT_FILES]).toMutableList()
            current.remove(path)
            current.add(0, path)
            prefs[Keys.RECENT_FILES] = encodeStringList(current.take(20))
        }
    }

    suspend fun addRecentArchive(path: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.RECENT_ARCHIVES]).toMutableList()
            current.remove(path)
            current.add(0, path)
            prefs[Keys.RECENT_ARCHIVES] = encodeStringList(current.take(15))
        }
    }

    suspend fun addSearchQuery(query: String, save: Boolean = false) {
        if (query.isBlank()) return
        context.dataStore.edit { prefs ->
            val key = if (save) Keys.SAVED_SEARCHES else Keys.RECENT_SEARCHES
            val current = decodeStringList(prefs[key]).toMutableList()
            current.remove(query)
            current.add(0, query)
            prefs[key] = encodeStringList(current.take(15))
        }
    }

    suspend fun removeSavedSearch(query: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.SAVED_SEARCHES]).toMutableList()
            current.remove(query)
            prefs[Keys.SAVED_SEARCHES] = encodeStringList(current)
        }
    }

    suspend fun togglePinnedTool(toolId: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.PINNED_TOOLS]).toMutableSet()
            if (current.contains(toolId)) current.remove(toolId) else current.add(toolId)
            prefs[Keys.PINNED_TOOLS] = encodeStringList(current.toList())
        }
    }

    suspend fun toggleHiddenTool(toolId: String) {
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.HIDDEN_TOOLS]).toMutableSet()
            if (current.contains(toolId)) current.remove(toolId) else current.add(toolId)
            prefs[Keys.HIDDEN_TOOLS] = encodeStringList(current.toList())
        }
    }

    suspend fun saveVaultCredentials(pinHash: String, salt: String, authMethod: String = "PIN") {
        context.dataStore.edit {
            it[Keys.VAULT_PIN_HASH] = pinHash
            it[Keys.VAULT_SALT] = salt
            it[Keys.VAULT_AUTH_METHOD] = authMethod
            it[Keys.VAULT_FAILED_ATTEMPTS] = 0
            it[Keys.VAULT_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun clearPrimaryVaultMarker() {
        context.dataStore.edit {
            it.remove(Keys.VAULT_PIN_HASH)
            it.remove(Keys.VAULT_SALT)
            it[Keys.VAULT_FAILED_ATTEMPTS] = 0
            it[Keys.VAULT_LOCKOUT_UNTIL] = 0L
        }
    }

    suspend fun setVaultFailedState(count: Int, lockoutUntilMillis: Long) {
        context.dataStore.edit {
            it[Keys.VAULT_FAILED_ATTEMPTS] = count
            it[Keys.VAULT_LOCKOUT_UNTIL] = lockoutUntilMillis
        }
    }

    suspend fun setVaultAutoLockSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.VAULT_AUTOLOCK_SEC] = seconds }
    }

    suspend fun setVaultAuthMethod(method: String) {
        context.dataStore.edit { it[Keys.VAULT_AUTH_METHOD] = method }
    }

    suspend fun scrubPathsFromRecentFiles(pathsToRemove: Set<String>) {
        if (pathsToRemove.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = decodeStringList(prefs[Keys.RECENT_FILES])
                .filterNot { it in pathsToRemove || it.contains("vault_preview") || it.contains(".filenode_vault") }
            prefs[Keys.RECENT_FILES] = encodeStringList(current)
        }
    }

    suspend fun saveSmartRules(rules: List<SmartRule>) {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("ext", r.extensionFilter)
                put("cat", r.categoryFilter?.name ?: "")
                put("minKb", r.minSizeKb)
                put("src", r.sourcePath)
                put("dst", r.destinationPath)
                put("enabled", r.enabled)
            })
        }
        context.dataStore.edit { it[Keys.SMART_RULES] = arr.toString() }
    }

    suspend fun saveWorkspaces(workspaces: List<SavedWorkspace>) {
        val arr = JSONArray()
        workspaces.forEach { w ->
            arr.put(JSONObject().apply {
                put("id", w.id)
                put("name", w.name)
                put("tabs", JSONArray(w.tabPaths))
                put("dual", w.dualPanelEnabled)
                put("savedAt", w.savedAt)
            })
        }
        context.dataStore.edit { it[Keys.WORKSPACES] = arr.toString() }
    }

    suspend fun exportSettingsJson(): String {
        var json = "{}"
        context.dataStore.edit { prefs ->
            val obj = JSONObject()
            prefs.asMap().forEach { (k, v) ->
                if (!k.name.startsWith("vault_")) {
                    obj.put(k.name, v)
                }
            }
            json = obj.toString(2)
        }
        return json
    }

    private fun encodeStringList(list: List<String>): String = JSONArray(list).toString()

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.getString(idx) }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (v.isNotEmpty()) result[k] = v
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeRules(raw: String?): List<SmartRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                SmartRule(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    extensionFilter = o.optString("ext", ""),
                    categoryFilter = o.optString("cat", "").takeIf { it.isNotEmpty() }
                        ?.let { runCatching { com.example.data.model.FileCategory.valueOf(it) }.getOrNull() },
                    minSizeKb = o.optLong("minKb", 0L),
                    sourcePath = o.optString("src", ""),
                    destinationPath = o.optString("dst", ""),
                    enabled = o.optBoolean("enabled", true),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeWorkspaces(raw: String?): List<SavedWorkspace> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                val tabsArr = o.optJSONArray("tabs") ?: JSONArray()
                SavedWorkspace(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    tabPaths = List(tabsArr.length()) { t -> tabsArr.getString(t) },
                    dualPanelEnabled = o.optBoolean("dual", false),
                    savedAt = o.optLong("savedAt", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }
}
