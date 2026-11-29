package com.openjarvis.mobile

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional, user-enabled bridge for a small set of global Android navigation actions.
 * It does not inspect screen contents or click arbitrary controls.
 */
class JarvisAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: JarvisAccessibilityService? = null

        fun performGlobalAction(action: Int): Boolean =
            instance?.performGlobalAction(action) ?: false

        fun isEnabled(): Boolean = instance != null
    }
}
