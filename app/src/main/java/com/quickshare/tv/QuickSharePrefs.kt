package com.quickshare.tv

import android.content.Context
import android.os.Environment
import androidx.core.content.edit

data class DownloadFolderConfig(
    val relativePath: String = Environment.DIRECTORY_DOWNLOADS,
    val treeUri: String? = null,
    val displayLabel: String = "/Downloads/"
)

data class DownloadFolderPreset(
    val relativePath: String,
    val displayLabel: String,
    val subtitle: String
)

object QuickSharePrefs {
    private const val PREFS_NAME = "quick_share_tv_prefs"
    private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
    private const val KEY_DOWNLOAD_RELATIVE_PATH = "download_relative_path"
    private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
    private const val KEY_DOWNLOAD_DISPLAY_LABEL = "download_display_label"

    val DEFAULT_RELATIVE_PATH: String = Environment.DIRECTORY_DOWNLOADS

    // Suggested /Downloads/ subfolders (never created on disk unless selected and used)
    val DOWNLOAD_FOLDER_PRESETS: List<DownloadFolderPreset> = listOf(
        DownloadFolderPreset(
            relativePath = Environment.DIRECTORY_DOWNLOADS,
            displayLabel = "/Downloads/",
            subtitle = "Default TV Downloads folder"
        ),
        DownloadFolderPreset(
            relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Quick Share",
            displayLabel = "/Downloads/Quick Share/",
            subtitle = "Android Quick Share default subfolder"
        ),
        DownloadFolderPreset(
            relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Apps",
            displayLabel = "/Downloads/Apps/",
            subtitle = "Subfolder for APK installers"
        ),
        DownloadFolderPreset(
            relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Media",
            displayLabel = "/Downloads/Media/",
            subtitle = "Subfolder for videos, photos, and audio"
        )
    )

    fun isAutoStartOnBootEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_START_ON_BOOT, false)
    }

    fun setAutoStartOnBootEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
                putBoolean(KEY_AUTO_START_ON_BOOT, enabled)
            }
    }

    fun getDownloadFolder(context: Context): DownloadFolderConfig {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawRelativePath = prefs.getString(KEY_DOWNLOAD_RELATIVE_PATH, DEFAULT_RELATIVE_PATH)
            ?: DEFAULT_RELATIVE_PATH
        val relativePath = normalizeDownloadsRelativePath(rawRelativePath)
        val displayLabel = formatRelativePathLabel(relativePath)
        return DownloadFolderConfig(
            relativePath = relativePath,
            treeUri = null,
            displayLabel = displayLabel
        )
    }

    fun setDownloadRelativePath(context: Context, relativePath: String) {
        val normalized = normalizeDownloadsRelativePath(relativePath)
        val label = formatRelativePathLabel(normalized)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                putString(KEY_DOWNLOAD_RELATIVE_PATH, normalized)
                remove(KEY_DOWNLOAD_TREE_URI)
                putString(KEY_DOWNLOAD_DISPLAY_LABEL, label)
            }
    }

    fun normalizeDownloadsRelativePath(rawRelativePath: String): String {
        val segments = sanitizeSegments(rawRelativePath)
        if (segments.isEmpty()) return DEFAULT_RELATIVE_PATH
        val first = segments.first()
        return when {
            first.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true) ||
                first.equals("Downloads", ignoreCase = true) -> {
                val rest = segments.drop(1)
                if (rest.isEmpty()) {
                    Environment.DIRECTORY_DOWNLOADS
                } else if (rest.size == 1 && rest[0].equals("QuickShare", ignoreCase = true)) {
                    "${Environment.DIRECTORY_DOWNLOADS}/Quick Share"
                } else {
                    "${Environment.DIRECTORY_DOWNLOADS}/${rest.joinToString("/")}"
                }
            }

            else -> DEFAULT_RELATIVE_PATH
        }
    }

    fun buildCustomSubfolderRelativePath(rawFolderName: String): String? {
        val segments = sanitizeSegments(rawFolderName)
        if (segments.isEmpty()) return null

        val first = segments.first()
        return if (
            first.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true) ||
            first.equals("Downloads", ignoreCase = true)
        ) {
            val rest = segments.drop(1)
            if (rest.isEmpty()) {
                Environment.DIRECTORY_DOWNLOADS
            } else {
                "${Environment.DIRECTORY_DOWNLOADS}/${rest.joinToString("/")}"
            }
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/${segments.joinToString("/")}"
        }
    }

    private fun sanitizeSegments(raw: String): List<String> =
        raw.replace('\\', '/')
            .split('/')
            .map { seg ->
                seg.trim().filter { ch ->
                    ch.isLetterOrDigit() || ch == ' ' || ch == '-' || ch == '_' || ch == '.'
                }.trim('.')
            }
            .filter { it.isNotBlank() }

    private fun dedupeKey(relativePath: String): String =
        relativePath.replace(" ", "").lowercase()

    /**
     * Returns suggested `/Downloads/` presets merged with any existing subfolders already on the TV
     * inside `/Downloads/`, plus the currently selected subfolder if any.
     * Does NOT create suggested directories on disk and deduplicates legacy `QuickShare` vs `Quick Share`.
     */
    @Suppress("DEPRECATION")
    fun getSelectableFolders(currentConfig: DownloadFolderConfig): List<DownloadFolderPreset> {
        val seen = linkedMapOf<String, DownloadFolderPreset>()
        for (preset in DOWNLOAD_FOLDER_PRESETS) {
            seen[dedupeKey(preset.relativePath)] = preset
        }

        val currentNormalized = normalizeDownloadsRelativePath(currentConfig.relativePath)
        val currentKey = dedupeKey(currentNormalized)
        if (!seen.containsKey(currentKey)) {
            seen[currentKey] = DownloadFolderPreset(
                relativePath = currentNormalized,
                displayLabel = formatRelativePathLabel(currentNormalized),
                subtitle = "Selected subfolder in Downloads"
            )
        }

        runCatching {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            )
            downloadsDir?.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { dir ->
                    val rel = "${Environment.DIRECTORY_DOWNLOADS}/${dir.name}"
                    val key = dedupeKey(rel)
                    if (!seen.containsKey(key)) {
                        seen[key] = DownloadFolderPreset(
                            relativePath = rel,
                            displayLabel = formatRelativePathLabel(rel),
                            subtitle = "Existing subfolder in Downloads"
                        )
                    }
                }
        }

        return seen.values.toList()
    }

    fun formatRelativePathLabel(relativePath: String): String {
        val clean = normalizeDownloadsRelativePath(relativePath)
        return when {
            clean.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true) -> "/Downloads/"
            clean.startsWith("${Environment.DIRECTORY_DOWNLOADS}/", ignoreCase = true) -> {
                val sub = clean.substring(Environment.DIRECTORY_DOWNLOADS.length + 1)
                "/Downloads/$sub/"
            }
            else -> "/Downloads/"
        }
    }
}
