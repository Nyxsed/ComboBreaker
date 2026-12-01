package ru.nyxsed.combobreaker

import android.Manifest
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

/** So that the question of the system about notifications never covers the screen under test. */
fun allowNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        Manifest.permission.POST_NOTIFICATIONS,
    )
}
