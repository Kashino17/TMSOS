package com.tms.os.launcher.ui.motion

import android.app.Activity
import android.os.Build

object DisplayRate {
    /**
     * Asks for the display's fastest mode while the launcher is in front.
     *
     * Without a wish of its own a window is run at 60 Hz by many phones as soon as the finger has
     * left the screen - and that is when most of the launcher's motion happens: pages settling,
     * Spotlight opening, an app flying back into its icon. Twice the pictures per second is the
     * larger part of what makes iOS feel fluid.
     */
    fun Activity.useFastestDisplayMode() {
        val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val now = screen?.mode ?: return
        // Same resolution only; folding the phone changes the display, so this is asked again then.
        val best = screen.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        val wish = window.attributes
        if (wish.preferredDisplayModeId != best.modeId) {
            wish.preferredDisplayModeId = best.modeId
            window.attributes = wish
        }
        if (Build.VERSION.SDK_INT >= 35) {
            window.isFrameRatePowerSavingsBalanced = false
            window.setFrameRateBoostOnTouchEnabled(true)
        }
    }
}
