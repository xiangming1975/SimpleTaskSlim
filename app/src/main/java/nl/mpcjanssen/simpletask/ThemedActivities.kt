package nl.mpcjanssen.simpletask

import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat

fun Activity.setAppearanceStatusBars() {
    if (Build.VERSION.SDK_INT >= 35) {
        val isDarkTheme = TodoApplication.config.isDarkTheme || TodoApplication.config.isBlackTheme
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !isDarkTheme
    }
}

abstract class ThemedNoActionBarActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(TodoApplication.config.activeTheme)
        setAppearanceStatusBars()
        super.onCreate(savedInstanceState)
    }
}

abstract class ThemedActionBarActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(TodoApplication.config.activeActionBarTheme)
        setAppearanceStatusBars()
        super.onCreate(savedInstanceState)
    }
}

abstract class ThemedPreferenceActivity : AppCompatPreferenceActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(TodoApplication.config.activeActionBarTheme)
        setAppearanceStatusBars()
        super.onCreate(savedInstanceState)
    }
}
