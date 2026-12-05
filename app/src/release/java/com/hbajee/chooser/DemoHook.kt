package com.hbajee.chooser

import android.content.Intent

/** Release builds ignore the screenshot extras. See src/debug for the real hook. */
object DemoHook {
    @Suppress("UNUSED_PARAMETER")
    fun apply(activity: MainActivity, intent: Intent?) = Unit
}
