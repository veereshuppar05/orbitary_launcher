package com.orbit.launcher

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap

data class AppInfo(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val icon: ImageBitmap,
    val isSystem: Boolean,
)
