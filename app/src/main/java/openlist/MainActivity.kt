package com.kaansavukduran.openlist

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity:ComponentActivity() {
    private val model by viewModels<Agenda>()
    private var unlocked by mutableStateOf(false)
    private var request by mutableStateOf<Intent?>(null)
    private var authenticating=false
    private val auth=registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        authenticating=false
        if(it.resultCode==RESULT_OK) unlocked=true else finish()
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null) request=intent
        setContent {
            val p by model.prefs.collectAsState()
            SideEffect {
                val bars=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars=p.theme==1
                bars.isAppearanceLightNavigationBars=p.theme==1
            }
            if(unlocked) OpenTheme(p.theme) { Home(model,p,request) { request=null } }
        }
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent); request=intent }
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val p=options.first()
            if(p.lock) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                if(!unlocked && !authenticating) {
                    @Suppress("DEPRECATION")
                    val prompt=getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("OpenList","Ajandanın kilidini aç")
                    if(prompt!=null) { authenticating=true; auth.launch(prompt) } else unlocked=true
                }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                unlocked=true
            }
        }
    }
    override fun onStop() {
        super.onStop()
        if(model.prefs.value.lock && !isChangingConfigurations) unlocked=false
    }
}
