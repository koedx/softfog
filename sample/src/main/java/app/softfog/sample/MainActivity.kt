package app.softfog.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.softfog.core.SoftFog
import app.softfog.core.about.AboutScreen
import app.softfog.core.about.LicensesScreen
import app.softfog.core.about.VersionLabel
import app.softfog.core.update.ui.UpdateBanner

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) SoftFog.updater.checkOnOpen()
        setContent {
            MaterialTheme {
                var screen by rememberSaveable { mutableStateOf("main") }
                when (screen) {
                    "about" -> AboutScreen(onBack = { screen = "main" }, onLicenses = { screen = "licenses" })
                    "licenses" -> LicensesScreen(onBack = { screen = "about" })
                    else -> Column(Modifier.padding(24.dp)) {
                        UpdateBanner(onOpen = { screen = "about" })
                        Button(onClick = { screen = "about" }) { Text("About") }
                        VersionLabel(onOpenAbout = { screen = "about" })
                    }
                }
            }
        }
    }
}
