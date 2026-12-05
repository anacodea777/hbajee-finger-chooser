package com.hbajee.chooser

import android.content.Context
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup

class MainActivity : AppCompatActivity() {

    private lateinit var chooserView: ChooserView
    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var teamsGroup: MaterialButtonToggleGroup

    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
        supportActionBar?.setDisplayShowTitleEnabled(false)

        chooserView = findViewById(R.id.chooserView)
        modeGroup = findViewById(R.id.modeGroup)
        teamsGroup = findViewById(R.id.teamsGroup)

        val teams = prefs.getBoolean(KEY_TEAMS, false)
        val teamCount = prefs.getInt(KEY_TEAM_COUNT, 2)
        modeGroup.check(if (teams) R.id.modeTeams else R.id.modeSingle)
        teamsGroup.check(if (teamCount == 3) R.id.teams3 else R.id.teams2)
        applyMode(teams, teamCount)

        modeGroup.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val on = id == R.id.modeTeams
            prefs.edit { putBoolean(KEY_TEAMS, on) }
            applyMode(on, chooserView.teamCount)
        }
        teamsGroup.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val n = if (id == R.id.teams3) 3 else 2
            prefs.edit { putInt(KEY_TEAM_COUNT, n) }
            applyMode(true, n)
        }

        // Debug builds can draw fake fingers for screenshots; release builds do nothing.
        DemoHook.apply(this, intent)
    }

    private fun applyMode(teams: Boolean, teamCount: Int) {
        chooserView.teamCount = teamCount
        chooserView.mode = if (teams) ChooserView.Mode.TEAMS else ChooserView.Mode.SINGLE
        teamsGroup.visibility = if (teams) View.VISIBLE else View.INVISIBLE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val current = AppCompatDelegate.getApplicationLocales()[0]?.language
            ?: resources.configuration.locales[0].language
        menu.findItem(if (current == "bn") R.id.lang_bn else R.id.lang_en)?.isChecked = true
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.lang_en -> { setLanguage("en"); true }
        R.id.lang_bn -> { setLanguage("bn"); true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun setLanguage(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    companion object {
        private const val PREFS = "hbajee_chooser"
        private const val KEY_TEAMS = "teams"
        private const val KEY_TEAM_COUNT = "team_count"
    }
}
