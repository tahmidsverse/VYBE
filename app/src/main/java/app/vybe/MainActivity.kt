package app.vybe

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf

class MainActivity : ComponentActivity() {
    private val model: PlayerModel by viewModels()
    private val openPlayer = mutableStateOf(false)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { model.scan() }

    fun askPermissions() {
        val wanted = mutableListOf(Library.permission)
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        permissions.launch(wanted.toTypedArray())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        openPlayer.value = intent.getBooleanExtra("nowPlaying", false)
        setContent { VybeTheme { App(model, openPlayer, ::askPermissions) } }
        if (savedInstanceState == null && !Library.allowed(this)) askPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("nowPlaying", false)) openPlayer.value = true
    }

    override fun onResume() {
        super.onResume()
        model.scan()
    }
}
