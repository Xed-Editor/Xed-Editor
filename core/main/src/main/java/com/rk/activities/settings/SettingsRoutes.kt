package com.rk.activities.settings

sealed class SettingsRoutes(val route: String) {
    data object Settings : SettingsRoutes("settings")

    data object AppSettings : SettingsRoutes("app_settings")

    data object EditorSettings : SettingsRoutes("editor_settings")

    data object Keybindings : SettingsRoutes("keybindings")

    data object TerminalSettings : SettingsRoutes("terminal_settings")

    data object TerminalExtraKeys : SettingsRoutes("terminal_extra_keys")

    data object TerminalCheck : SettingsRoutes("terminal_check")

    data object About : SettingsRoutes("about")

    data object EditorFontScreen : SettingsRoutes("editor_font_screen")

    data object AppFontScreen : SettingsRoutes("app_font_screen")

    data object TerminalFontScreen : SettingsRoutes("terminal_font_screen")

    data object DefaultEncoding : SettingsRoutes("default_encoding")

    data object DefaultLineEnding : SettingsRoutes("default_line_ending")

    data object ToolbarActions : SettingsRoutes("toolbar_actions")

    data object ExtraKeys : SettingsRoutes("extra_keys")

    data object ExcludeFiles : SettingsRoutes("exclude_files")

    data object Store : SettingsRoutes("store")

    data object ExtensionDetail : SettingsRoutes("extension_detail")

    data object ExtensionSettings : SettingsRoutes("extension_settings")

    data object ExtensionLogs : SettingsRoutes("extension_logs")

    data object DeveloperOptions : SettingsRoutes("developer_options")

    data object AppLogs : SettingsRoutes("app_logs")

    data object Support : SettingsRoutes("support")

    data object Formatters : SettingsRoutes("formatters")

    data object LanguageScreen : SettingsRoutes("language")

    data object Runners : SettingsRoutes("runners")

    data object HtmlRunner : SettingsRoutes("html_preview")

    data object Themes : SettingsRoutes("theme")

    data object ThemeDetail : SettingsRoutes("theme_detail")

    data object IconPackDetail : SettingsRoutes("icon_pack_detail")

    data object LspSettings : SettingsRoutes("lsp_settings")

    data object LspServerDetail : SettingsRoutes("lsp_server_detail")

    data object LspInitializationOptions : SettingsRoutes("lsp_initialization_options")

    data object LspServerLogs : SettingsRoutes("lsp_server_logs")

    data object Git : SettingsRoutes("git")

    data object Account : SettingsRoutes("account")

    data object StorageSettings : SettingsRoutes("storage_settings")
}

/**
 * Stable ids of the store catalogs.
 *
 * Sections register themselves in the store with these ids (see `com.rk.store.StoreRegistry`) and core screens link to
 * a specific catalog with `store?category=<id>`.
 */
object StoreCategories {
    const val THEMES = "themes"

    const val ICON_PACKS = "icon_packs"

    const val EXTENSIONS = "extensions"
}
