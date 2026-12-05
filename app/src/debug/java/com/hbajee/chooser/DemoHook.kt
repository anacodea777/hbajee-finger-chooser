package com.hbajee.chooser

import android.content.Intent
import com.google.android.material.button.MaterialButtonToggleGroup

/**
 * Debug builds only. `adb shell input tap` cannot hold several fingers down, so the
 * screenshot script starts the activity with extras that place fake fingers:
 *
 *   demo_fingers  "x,y;x,y;..." as fractions of the touch area (0..1)
 *   demo_mode     "single" or "teams"
 *   demo_teams    2 or 3
 *   demo_freeze   pin the countdown clock at this many ms (optional)
 */
object DemoHook {
    fun apply(activity: MainActivity, intent: Intent?) {
        val spec = intent?.getStringExtra("demo_fingers") ?: return
        val teamsGroup = activity.findViewById<MaterialButtonToggleGroup>(R.id.teamsGroup)
        val modeGroup = activity.findViewById<MaterialButtonToggleGroup>(R.id.modeGroup)
        when (intent.getIntExtra("demo_teams", 0)) {
            2 -> teamsGroup.check(R.id.teams2)
            3 -> teamsGroup.check(R.id.teams3)
        }
        when (intent.getStringExtra("demo_mode")) {
            "single" -> modeGroup.check(R.id.modeSingle)
            "teams" -> modeGroup.check(R.id.modeTeams)
        }
        val view = activity.findViewById<ChooserView>(R.id.chooserView)
        if (intent.hasExtra("demo_freeze")) view.frozenElapsed = intent.getLongExtra("demo_freeze", 0)
        view.post {
            view.reset()
            spec.split(';').forEachIndexed { i, p ->
                val xy = p.split(',').mapNotNull { it.trim().toFloatOrNull() }
                if (xy.size == 2) view.addFinger(1000 + i, xy[0] * view.width, xy[1] * view.height)
            }
        }
    }
}
