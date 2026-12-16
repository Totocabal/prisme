package fr.thomas.jellyfintv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import fr.thomas.jellyfintv.ui.AppNavigation
import fr.thomas.jellyfintv.ui.theme.PrismeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PrismeTheme {
                AppNavigation()
            }
        }
    }
}
