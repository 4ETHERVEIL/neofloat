package com.neofloat.floatingapps.data

import android.content.ComponentName
import android.graphics.drawable.Drawable

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable,
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)
}
