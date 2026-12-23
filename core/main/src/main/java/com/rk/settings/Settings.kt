package com.rk.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.rk.commands.ToolbarConfiguration
import com.rk.editor.EditorInputBehavior
import com.rk.feature.FeatureRegistry
import com.rk.filetree.SortMode
import com.rk.settings.editor.DEFAULT_EXCLUDED_FILES_DRAWER
import com.rk.settings.editor.DEFAULT_EXCLUDED_FILES_SEARCH
import com.rk.settings.editor.DEFAULT_EXTRA_KEYS_COMMANDS
import com.rk.settings.editor.DEFAULT_EXTRA_KEYS_SYMBOLS
import com.rk.theme.blueberry
import com.rk.utils.application
import com.rk.utils.hasHardwareKeyboard
import com.rk.utils.logError
import com.rk.xededitor.BuildConfig
import java.lang.ref.WeakReference
import java.nio.charset.Charset
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KClass
import kotlin.reflect.KProperty
import kotlin.reflect.full.declaredMemberProperties
import kotlin.reflect.jvm.isAccessible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// NOTE: USE snake_case FOR KEYS!
object Settings {
    var detect_bin_files by CachedPreference("detect_bin_files", true)
    var oom_prediction by CachedPreference("disable_oom_prediction", false)

    var read_only_default by CachedPreference("read_only_default", false)
    var shown_disclaimer by CachedPreference("shown_disclaimer", false)
    var warn_extensions by CachedPreference("warn_extensions", true)
    var amoled by CachedPreference("amoled", false)
    var monet by CachedPreference("monet", false)
    var pin_line_number by CachedPreference("pin_line_number", false)
    var word_wrap_text by CachedPreference("word_wrap_text", true)
    var word_wrap by CachedPreference("word_wrap", false)
    var scoped_tabs by CachedPreference("scoped_tabs", true)
    var restore_sessions by CachedPreference("restore_sessions", true)
    var cursor_animation by CachedPreference("cursor_animation", true)
    var show_extra_keys by
        CachedPreference(
            "show_extra_keys",
            hasHardwareKeyboard(application!!).not(),
        )
    var keep_drawer_locked by CachedPreference("drawer_lock", false)
    var show_line_numbers by CachedPreference("show_line_number", true)
    var render_whitespace by CachedPreference("render_whitespace", false)
    var sticky_scroll by CachedPreference("sticky_scroll", true)
    var show_color_previews by CachedPreference("show_color_previews", true)
    var quick_deletion by CachedPreference("fast_delete", true)
    var auto_save by CachedPreference("auto_save", false)
    var check_for_update by CachedPreference("check_update", !BuildConfig.DEBUG)
    var check_for_extension_update by CachedPreference("check_extension_update", true)
    var is_editor_font_asset by CachedPreference("is_font_asset", false)
    var is_app_font_asset by CachedPreference("is_app_font_asset", false)
    var is_terminal_font_asset by CachedPreference("is_terminal_font_asset", false)
    var smooth_tabs by CachedPreference("smooth_tab", false)
    var actual_tabs by CachedPreference("actual_tab", false)
    var hide_soft_keyboard_if_hardware by CachedPreference("always_show_soft_keyboard", true)
    var ignore_storage_permission by CachedPreference("ignore_storage_permission", false)
    var github by CachedPreference("github", true)
    var has_shown_private_data_dir_warning by
        CachedPreference(
            "has_shown_private_data_dir_warning",
            false,
        )
    var has_shown_terminal_dir_warning by CachedPreference("has_shown_terminal_dir_warning", false)
    private var _anr_watchdog by CachedPreference("anr", BuildConfig.DEBUG)
    var anr_watchdog: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _anr_watchdog
        set(value) {
            _anr_watchdog = value
        }

    private var _strict_mode by CachedPreference("strict_mode", BuildConfig.DEBUG)
    var strict_mode: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _strict_mode
        set(value) {
            _strict_mode = value
        }

    var expose_home_dir by CachedPreference("expose_home_dir", false)

    private var _verbose_error by CachedPreference("verbose_error", BuildConfig.DEBUG)
    var verbose_error: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _verbose_error
        set(value) {
            _verbose_error = value
        }

    var input_behavior by CachedPreference("input_behavior", EditorInputBehavior.getDefault().value)

    var project_as_pwd by CachedPreference("project_as_pwd", true)
    var terminate_sessions_on_exit by CachedPreference("terminate_sessions_on_exit", false)
    var donated by CachedPreference("donated", false)
    var sandbox by CachedPreference("sandbox", true)
    var terminal_virus_notice by CachedPreference("terminal_virus_notice", false)
    var suggest_keywords by CachedPreference("suggest_keywords", true)
    var suggest_identifiers by CachedPreference("suggest_identifiers", true)
    var seccomp_mode by CachedPreference("seccomp_mode", "unspecified")
    private var _desktop_mode by CachedPreference("desktop_mode", false)
    var desktop_mode: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _desktop_mode
        set(value) {
            _desktop_mode = value
        }

    private var _theme_flipper by CachedPreference("theme_flipper", false)
    var theme_flipper: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _theme_flipper
        set(value) {
            _theme_flipper = value
        }

    var format_on_save by CachedPreference("format_on_save", false)
    var file_watching by CachedPreference("file_watching", true)
    var detect_external_changes by CachedPreference("detect_external_changes", true)
    var show_hidden_files_drawer by CachedPreference("show_hidden_files_drawer", true)
    var compact_folders_drawer by CachedPreference("compact_folders_drawer", true)
    var show_hidden_files_search by CachedPreference("show_hidden_files_search", false)
    var show_tab_icons by CachedPreference("show_tab_icons", true)
    var split_extra_keys by CachedPreference("split_extra_keys", false)
    var extra_keys_bg by CachedPreference("extra_keys_bg", true)
    var auto_open_new_files by CachedPreference("auto_open_new_files", true)
    var complete_on_enter by CachedPreference("complete_on_enter", true)
    var http_server_port by CachedPreference("http_server_port", 8357)
    var launch_in_browser by CachedPreference("launch_in_browser", false)
    var inject_eruda by CachedPreference("inject_eruda", true)
    var auto_close_tags by CachedPreference("auto_close_tags", true)
    var bullet_continuation by CachedPreference("bullet_continuation", true)
    var insert_final_newline by CachedPreference("insert_final_newline", true)
    var trim_trailing_whitespace by CachedPreference("trim_trailing_whitespace", true)
    var enable_editorconfig by CachedPreference("enable_editorconfig", true)
    var git_colorize_names by CachedPreference("git_colorize_names", true)
    var git_submodules by CachedPreference("git_submodules", true)
    var git_recursive_submodules by CachedPreference("git_recursive_submodules", true)
    var git_gutter_indication by CachedPreference("git_gutter_indication", true)
    var always_index_projects by CachedPreference("always_index_projects", false)
    var fullscreen by CachedPreference("fullscreen", false)
    var smart_toolbar by CachedPreference("smart_toolbar", false)
    var show_minimap by CachedPreference("show_minimap", false)
    var auto_closing_bracket by CachedPreference("auto_closing_bracket", true)
    var confirm_exit by CachedPreference("confirm_exit", true)
    var terminal_clipboard_keybindings by CachedPreference("terminal_clipboard_keybindings", true)
    private var _record_rpc by CachedPreference("record_rpc", BuildConfig.DEBUG)
    var record_rpc: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _record_rpc
        set(value) {
            _record_rpc = value
        }

    private var _enable_logcat by CachedPreference("enable_logcat", false)
    var enable_logcat: Boolean
        get() = FeatureRegistry.isEnabled("debug_mode") && _enable_logcat
        set(value) {
            _enable_logcat = value
        }

    // Int settings
    var tab_size by CachedPreference("tab_size", 4)
    var editor_text_size by CachedPreference("text_size", 14)
    var theme_mode by
        CachedPreference(
            "default_night_mode",
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
        )
    var terminal_font_size by CachedPreference("terminal_font_size", 13)
    var terminal_scrollback_buffer by CachedPreference("terminal_scrollback_buffer", 5000)
    var auto_save_delay by CachedPreference("auto_save_delay", 400L)
    var lsp_log_limit by CachedPreference("lsp_log_limit", 5000)
    var app_log_limit by CachedPreference("app_log_limit", 5000)

    var user_declined_value by CachedPreference("user_declined_value", false)
    var user_said_maybe_later by CachedPreference("user_said_maybe_later", false)
    var user_has_supported by CachedPreference("user_has_supported", false)
    var donation_ask_count by CachedPreference("donation_ask_count", 0)
    var saves by CachedPreference("saves", 0)
    var runs by CachedPreference("runs", 0)
    var last_donation_dialog_timestamp by CachedPreference("last_donation_dialog_timestamp", 0L)
    var sort_mode by CachedPreference("sort_mode", SortMode.SORT_BY_NAME.ordinal)

    // String settings
    var font_gson by CachedPreference("selected_font", "")
    var theme by CachedPreference("theme", blueberry.id)
    var icon_pack: String by CachedPreference("icon_pack", "")
    var editor_font_path by CachedPreference("selected_font_path", "")
    var app_font_path by CachedPreference("app_font_path", "")
    var terminal_font_path by CachedPreference("terminal_font_path", "")
    var terminal_cursor_style by CachedPreference("terminal_cursor_style", "block")
    var terminal_extra_keys by CachedPreference("terminal_extra_keys", DEFAULT_TERMINAL_EXTRA_KEYS)
    var encoding: String by CachedPreference("encoding", Charset.defaultCharset().name())
    var line_ending by CachedPreference("line_ending", "lf")
    var current_lang: String by
        CachedPreference("current_lang", application!!.resources.configuration.locales[0].language)
    var extra_keys_symbols by CachedPreference("extra_keys_symbols", DEFAULT_EXTRA_KEYS_SYMBOLS)
    var extra_keys_commands by CachedPreference("extra_keys_commands", DEFAULT_EXTRA_KEYS_COMMANDS)
    var git_username by CachedPreference("git_username", "")
    var git_password by CachedPreference("git_password", "")
    var git_name by CachedPreference("git_name", "")
    var git_email by CachedPreference("git_email", "")
    var git_commit_signing by CachedPreference("git_commit_signing", false)
    var git_signing_format by CachedPreference("git_signing_format", "GPG")
    var git_gpg_key by CachedPreference("git_gpg_key", "")
    var git_gpg_passphrase by CachedPreference("git_gpg_passphrase", "")
    var git_conflict_detection by CachedPreference("git_conflict_detection", true)
    var excluded_files_search by
        CachedPreference("excluded_files_search", DEFAULT_EXCLUDED_FILES_SEARCH.joinToString("\n"))
    var excluded_files_drawer by
        CachedPreference("excluded_files_drawer", DEFAULT_EXCLUDED_FILES_DRAWER.joinToString("\n"))
    var file_mask by CachedPreference("file_mask", "")
    var formatters by CachedPreference("formatters", "")

    // Long settings
    var last_update_check_timestamp by CachedPreference("last_update", 0L)
    var last_version_code by CachedPreference("last_version_code", -1L)

    // Float settings
    var line_spacing by CachedPreference("line_spacing", 1f)

    var last_used_command by CachedPreference("last_used_command", "")
    var action_items by
        CachedPreference(
            "action_items",
            ToolbarConfiguration.DEFAULT_EDITOR_TOOLBAR_COMMANDS,
        )

    var command_palette_open_count by CachedPreference("command_palette_open_count", 0)
    var command_palette_swipe_used by CachedPreference("command_palette_swipe_used", false)
    var command_palette_note_dismissed by CachedPreference("command_palette_note_dismissed", false)
}

@Deprecated("Use datastore")
object Preference {
    private var sharedPreferences: SharedPreferences =
        application!!.getSharedPreferences("Settings", Context.MODE_PRIVATE)

    val preferenceTypes: Map<String, KClass<*>> by lazy {
        Settings::class
            .declaredMemberProperties
            .mapNotNull { prop ->
                try {
                    prop.isAccessible = true
                    val delegate = prop.getDelegate(Settings)
                    if (delegate is CachedPreference<*>) {
                        delegate.key to delegate.defaultValue!!::class
                    } else null
                } catch (_: Exception) {
                    null
                }
            }
            .toMap()
    }

    // Registry mapping preference keys to their CachedPreference delegates so that
    // external Preference.setXxx() calls can propagate updates into the MutableState.
    private val delegateRegistry = mutableMapOf<String, CachedPreference<*>>()

    internal fun registerDelegate(key: String, delegate: CachedPreference<*>) {
        delegateRegistry[key] = delegate
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> notifyDelegate(key: String, value: T) {
        (delegateRegistry[key] as? CachedPreference<T>)?.applyStateValue(value)
    }

    // Weak reference caches to allow garbage collection of unused settings
    private val stringCache = mutableMapOf<String, WeakReference<String?>>()
    private val boolCache = mutableMapOf<String, WeakReference<Boolean>>()
    private val intCache = mutableMapOf<String, WeakReference<Int>>()
    private val longCache = mutableMapOf<String, WeakReference<Long>>()
    private val floatCache = mutableMapOf<String, WeakReference<Float>>()

    fun getAll(): Map<String, Any?> {
        return sharedPreferences.all
    }

    fun put(key: String, value: Any) {
        when (value) {
            is String -> setString(key, value)
            is Boolean -> setBoolean(key, value)
            is Int -> setInt(key, value)
            is Long -> setLong(key, value)
            is Float -> setFloat(key, value)
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    // Preload all settings at startup
    suspend fun preloadAllSettings() =
        withContext(Dispatchers.IO) {
            // This will force all settings to be loaded into cache
            // The weak references will allow GC if settings aren't used
            Settings::class.members.forEach { member ->
                if (member is KProperty<*>) {
                    try {
                        member.getter.call(Settings)
                    } catch (e: Exception) {
                        // Ignore - some properties might not be accessible
                    }
                }
            }
        }

    fun clearData() {
        sharedPreferences.edit(commit = true) { clear() }
        clearCaches()
    }

    fun clearCaches() {
        stringCache.clear()
        boolCache.clear()
        intCache.clear()
        longCache.clear()
        floatCache.clear()
    }

    fun removeKey(key: String) {
        if (sharedPreferences.contains(key).not()) {
            return
        }

        sharedPreferences.edit { remove(key) }
        clearKeyFromCache(key)
    }

    private fun clearKeyFromCache(key: String) {
        stringCache.remove(key)
        boolCache.remove(key)
        intCache.remove(key)
        longCache.remove(key)
        floatCache.remove(key)
    }

    fun getBoolean(key: String): Boolean? {
        return if (sharedPreferences.contains(key)) getBoolean(key, false) else null
    }

    fun getBoolean(key: String, default: Boolean): Boolean {
        return boolCache[key]?.get()
            ?: run {
                val value =
                    try {
                        sharedPreferences.getBoolean(key, default)
                    } catch (e: Exception) {
                        logError(e)
                        setBoolean(key, default)
                        default
                    }
                boolCache[key] = WeakReference(value)
                value
            }
    }

    fun setBoolean(key: String, value: Boolean) {
        notifyDelegate(key, value)
        boolCache[key] = WeakReference(value)
        runCatching {
            sharedPreferences.edit {
                putBoolean(
                    key,
                    value,
                )
            }
        }
            .onFailure { logError(it) }
    }

    fun getString(key: String): String? {
        return if (sharedPreferences.contains(key)) getString(key, "") else null
    }

    fun getString(key: String, default: String): String {
        return stringCache[key]?.get()
            ?: run {
                val value =
                    try {
                        sharedPreferences.getString(key, default) ?: default
                    } catch (e: Exception) {
                        logError(e)
                        setString(key, default)
                        default
                    }
                stringCache[key] = WeakReference(value)
                value
            }
    }

    fun setString(key: String, value: String?) {
        notifyDelegate(key, value)
        stringCache[key] = WeakReference(value)
        runCatching {
            sharedPreferences.edit {
                putString(
                    key,
                    value,
                )
            }
        }
            .onFailure { logError(it) }
    }

    fun getInt(key: String): Int? {
        return if (sharedPreferences.contains(key)) getInt(key, 0) else null
    }

    fun getInt(key: String, default: Int): Int {
        return intCache[key]?.get()
            ?: run {
                val value =
                    try {
                        sharedPreferences.getInt(key, default)
                    } catch (e: Exception) {
                        logError(e)
                        setInt(key, default)
                        default
                    }
                intCache[key] = WeakReference(value)
                value
            }
    }

    fun setInt(key: String, value: Int) {
        notifyDelegate(key, value)
        intCache[key] = WeakReference(value)
        runCatching {
            sharedPreferences.edit {
                putInt(
                    key,
                    value,
                )
            }
        }
            .onFailure { logError(it) }
    }

    fun getLong(key: String): Long? {
        return if (sharedPreferences.contains(key)) getLong(key, 0L) else null
    }

    fun getLong(key: String, default: Long): Long {
        return longCache[key]?.get()
            ?: run {
                val value =
                    try {
                        sharedPreferences.getLong(key, default)
                    } catch (e: Exception) {
                        logError(e)
                        setLong(key, default)
                        default
                    }
                longCache[key] = WeakReference(value)
                value
            }
    }

    fun setLong(key: String, value: Long) {
        notifyDelegate(key, value)
        longCache[key] = WeakReference(value)
        runCatching {
            sharedPreferences.edit {
                putLong(
                    key,
                    value,
                )
            }
        }
            .onFailure { logError(it) }
    }

    fun getFloat(key: String): Float? {
        return if (sharedPreferences.contains(key)) getFloat(key, 0f) else null
    }

    fun getFloat(key: String, default: Float): Float {
        return floatCache[key]?.get()
            ?: run {
                val value =
                    try {
                        sharedPreferences.getFloat(key, default)
                    } catch (e: Exception) {
                        logError(e)
                        setFloat(key, default)
                        default
                    }
                floatCache[key] = WeakReference(value)
                value
            }
    }

    fun setFloat(key: String, value: Float) {
        notifyDelegate(key, value)
        floatCache[key] = WeakReference(value)
        runCatching {
            sharedPreferences.edit {
                putFloat(
                    key,
                    value,
                )
            }
        }
            .onFailure { logError(it) }
    }
}

class CachedExtensionPreference<T>(
    id: String,
    key: String,
    defaultValue: T,
) : CachedPreference<T>("$id.$key", defaultValue)

@Suppress("UNCHECKED_CAST")
open class CachedPreference<T>(val key: String, val defaultValue: T) : ReadWriteProperty<Any?, T> {
    private var state by mutableStateOf(loadInitialValue())

    init {
        Preference.registerDelegate(key, this)
    }

    private fun loadInitialValue(): T {
        return when (defaultValue) {
            is Boolean -> Preference.getBoolean(key, defaultValue) as T
            is String -> Preference.getString(key, defaultValue) as T
            is Int -> Preference.getInt(key, defaultValue) as T
            is Long -> Preference.getLong(key, defaultValue) as T
            is Float -> Preference.getFloat(key, defaultValue) as T
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = state

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        when (value) {
            is Boolean -> Preference.setBoolean(key, value)
            is String -> Preference.setString(key, value)
            is Int -> Preference.setInt(key, value)
            is Long -> Preference.setLong(key, value)
            is Float -> Preference.setFloat(key, value)
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    internal fun applyStateValue(value: T) {
        state = value
    }
}

private const val DEFAULT_TERMINAL_EXTRA_KEYS =
    "[\n  [\n    \"ESC\",\n    {\n      \"key\": \"/\",\n      \"popup\": \"\\\\\"\n    },\n    {\n      \"key\": \"-\",\n      \"popup\": \"|\"\n    },\n    \"HOME\",\n    \"UP\",\n    \"END\",\n    \"PGUP\"\n  ],\n  [\n    \"TAB\",\n    \"CTRL\",\n    \"ALT\",\n    \"LEFT\",\n    \"DOWN\",\n    \"RIGHT\",\n    \"PGDN\"\n  ]\n]"
