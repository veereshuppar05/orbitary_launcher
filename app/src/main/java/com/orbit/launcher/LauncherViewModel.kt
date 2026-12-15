package com.orbit.launcher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("layout", Context.MODE_PRIVATE)
    private val repository = AppRepository(application)
    private val launcherApps = application.getSystemService(LauncherApps::class.java)

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _homeKeys = MutableStateFlow<List<String>>(emptyList())
    val homeKeys: StateFlow<List<String>> = _homeKeys.asStateFlow()

    private val _dockKeys = MutableStateFlow<List<String>>(emptyList())
    val dockKeys: StateFlow<List<String>> = _dockKeys.asStateFlow()

    private val _homeTick = MutableStateFlow(0)
    val homeTick: StateFlow<Int> = _homeTick.asStateFlow()

    private val _hiddenKeys = MutableStateFlow(readList(KEY_HIDDEN))
    val hiddenKeys: StateFlow<List<String>> = _hiddenKeys.asStateFlow()

    private val _gridColumns = MutableStateFlow(prefs.getInt(KEY_COLUMNS, 5).coerceIn(4, 6))
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _iconSize = MutableStateFlow(prefs.getInt(KEY_ICON_SIZE, 56).coerceIn(44, 72))
    val iconSize: StateFlow<Int> = _iconSize.asStateFlow()

    private val _showLabels = MutableStateFlow(prefs.getBoolean(KEY_SHOW_LABELS, true))
    val showLabels: StateFlow<Boolean> = _showLabels.asStateFlow()

    private val _alphabetical = MutableStateFlow(prefs.getBoolean(KEY_ALPHABETICAL, false))
    val alphabetical: StateFlow<Boolean> = _alphabetical.asStateFlow()

    private val _wallpaperStyle = MutableStateFlow(prefs.getInt(KEY_WALLPAPER_STYLE, 0).coerceIn(0, 3))
    val wallpaperStyle: StateFlow<Int> = _wallpaperStyle.asStateFlow()

    data class FolderGroup(val id: String, val name: String, val appKeys: List<String>)
    private val _folders = MutableStateFlow(readFolders())
    val folders: StateFlow<List<FolderGroup>> = _folders.asStateFlow()

    fun createFolder(first: AppInfo, second: AppInfo) {
        if (first.key == second.key || first.key in _dockKeys.value || second.key in _dockKeys.value) return
        val existing = _folders.value.filterNot { first.key in it.appKeys || second.key in it.appKeys }
        val folder = FolderGroup("folder-${System.currentTimeMillis()}", "Folder", listOf(first.key, second.key))
        _folders.value = existing + folder
        saveFolders()
        commit(_homeKeys.value - first.key - second.key, _dockKeys.value)
    }

    fun removeFolder(folder: FolderGroup) {
        _folders.value = _folders.value - folder
        saveFolders()
        val restored = folder.appKeys.filter { key -> _apps.value.any { it.key == key } && key !in _dockKeys.value && key !in _homeKeys.value }
        commit(_homeKeys.value + restored, _dockKeys.value)
    }

    private fun readFolders(): List<FolderGroup> = prefs.getString(KEY_FOLDERS, "").orEmpty()
        .split("\\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 4) null else FolderGroup(parts[0], parts[1], parts.drop(2))
        }

    private fun saveFolders() {
        prefs.edit().putString(KEY_FOLDERS, _folders.value.joinToString("\\n") {
            (listOf(it.id, it.name) + it.appKeys).joinToString("|")
        }).apply()
    }

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = refresh()
        override fun onPackagesAvailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean,
        ) = refresh()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>?,
            user: UserHandle?,
            replacing: Boolean,
        ) = refresh()
    }

    init {
        launcherApps.registerCallback(callback)
        refresh()
    }

    override fun onCleared() {
        launcherApps.unregisterCallback(callback)
    }

    /** Called when the Home button is pressed while the launcher is already showing. */
    fun onHomePressed() {
        _homeTick.value += 1
    }

    fun refresh() {
        viewModelScope.launch {
            val list = repository.loadApps()
            if (list.isEmpty()) return@launch

            val allKeys = list.map { it.key }
            val present = allKeys.toSet()
            val firstRun = !prefs.contains(KEY_KNOWN)

            val hidden = readList(KEY_HIDDEN).toSet().intersect(present)
            val dock = (if (firstRun) repository.defaultDockKeys(list) else readList(KEY_DOCK))
                .filter { it in present && it !in hidden }
            val known = readList(KEY_KNOWN).toSet().intersect(present)
            val fresh = allKeys.filter { it !in known }
            val oldHome = readList(KEY_HOME).filter { it in present && it !in dock && it !in hidden }
            val home = oldHome + fresh.filter { it !in dock && it !in oldHome && it !in hidden }

            writeList(KEY_KNOWN, known.toList() + fresh)
            writeList(KEY_HIDDEN, hidden.toList())
            writeList(KEY_DOCK, dock)
            writeList(KEY_HOME, home)

            _apps.value = list
            _hiddenKeys.value = hidden.toList()
            _dockKeys.value = dock
            _homeKeys.value = home
        }
    }

    fun addToHome(app: AppInfo) {
        if (app.key in _homeKeys.value || app.key in _dockKeys.value) return
        commit(_homeKeys.value + app.key, _dockKeys.value)
    }

    fun removeFromHome(app: AppInfo) {
        commit(_homeKeys.value - app.key, _dockKeys.value)
    }

    fun moveHomeApp(app: AppInfo, direction: Int) {
        val items = _homeKeys.value.toMutableList()
        val from = items.indexOf(app.key)
        val to = from + direction
        if (from < 0 || to !in items.indices) return
        val moved = items.removeAt(from)
        items.add(to, moved)
        commit(items, _dockKeys.value)
    }

    fun addToDock(app: AppInfo) {
        val dock = _dockKeys.value
        if (app.key in dock || dock.size >= MAX_DOCK) return
        commit(_homeKeys.value - app.key, dock + app.key)
    }

    fun removeFromDock(app: AppInfo) {
        commit(_homeKeys.value + app.key, _dockKeys.value - app.key)
    }

    fun setHidden(app: AppInfo, hidden: Boolean) {
        val keys = _hiddenKeys.value.toMutableSet()
        if (hidden) keys.add(app.key) else keys.remove(app.key)
        _hiddenKeys.value = keys.toList()
        writeList(KEY_HIDDEN, _hiddenKeys.value)
        if (hidden) {
            commit(_homeKeys.value - app.key, _dockKeys.value - app.key)
        } else if (app.key !in _homeKeys.value && app.key !in _dockKeys.value) {
            commit(_homeKeys.value + app.key, _dockKeys.value)
        }
    }

    fun setGridColumns(value: Int) {
        val safe = value.coerceIn(4, 6)
        _gridColumns.value = safe
        prefs.edit().putInt(KEY_COLUMNS, safe).apply()
    }

    fun setIconSize(value: Int) {
        val safe = value.coerceIn(44, 72)
        _iconSize.value = safe
        prefs.edit().putInt(KEY_ICON_SIZE, safe).apply()
    }

    fun setShowLabels(value: Boolean) {
        _showLabels.value = value
        prefs.edit().putBoolean(KEY_SHOW_LABELS, value).apply()
    }

    fun setAlphabetical(value: Boolean) {
        _alphabetical.value = value
        prefs.edit().putBoolean(KEY_ALPHABETICAL, value).apply()
    }

    fun setWallpaperStyle(value: Int) {
        val safe = value.coerceIn(0, 3)
        _wallpaperStyle.value = safe
        prefs.edit().putInt(KEY_WALLPAPER_STYLE, safe).apply()
    }

    fun launch(app: AppInfo) {
        runCatching {
            launcherApps.startMainActivity(app.component, Process.myUserHandle(), null, null)
        }
    }

    fun openAppInfo(app: AppInfo) {
        runCatching {
            launcherApps.startAppDetailsActivity(app.component, Process.myUserHandle(), null, null)
        }
    }

    fun uninstall(app: AppInfo) {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication<Application>().startActivity(intent)
        }
    }

    private fun commit(home: List<String>, dock: List<String>) {
        _homeKeys.value = home
        _dockKeys.value = dock
        writeList(KEY_HOME, home)
        writeList(KEY_DOCK, dock)
    }

    private fun readList(key: String): List<String> =
        prefs.getString(key, "").orEmpty().split("\n").filter { it.isNotEmpty() }

    private fun writeList(key: String, list: List<String>) {
        prefs.edit().putString(key, list.joinToString("\n")).apply()
    }

    companion object {
        const val MAX_DOCK = 5
        private const val KEY_HOME = "home"
        private const val KEY_DOCK = "dock"
        private const val KEY_KNOWN = "known"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_COLUMNS = "grid_columns"
        private const val KEY_ICON_SIZE = "icon_size"
        private const val KEY_SHOW_LABELS = "show_labels"
        private const val KEY_ALPHABETICAL = "alphabetical"
        private const val KEY_WALLPAPER_STYLE = "wallpaper_style"
        private const val KEY_FOLDERS = "home_folders"
    }
}
