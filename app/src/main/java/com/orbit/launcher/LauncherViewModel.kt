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

            val dock = (if (firstRun) repository.defaultDockKeys(list) else readList(KEY_DOCK))
                .filter { it in present }
            val known = readList(KEY_KNOWN).toSet().intersect(present)
            val fresh = allKeys.filter { it !in known }
            val oldHome = readList(KEY_HOME).filter { it in present && it !in dock }
            val home = oldHome + fresh.filter { it !in dock && it !in oldHome }

            writeList(KEY_KNOWN, known.toList() + fresh)
            writeList(KEY_DOCK, dock)
            writeList(KEY_HOME, home)

            _apps.value = list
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

    fun addToDock(app: AppInfo) {
        val dock = _dockKeys.value
        if (app.key in dock || dock.size >= MAX_DOCK) return
        commit(_homeKeys.value - app.key, dock + app.key)
    }

    fun removeFromDock(app: AppInfo) {
        commit(_homeKeys.value + app.key, _dockKeys.value - app.key)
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
    }
}
