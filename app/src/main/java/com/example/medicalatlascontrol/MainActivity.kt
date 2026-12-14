package com.example.medicalatlascontrol

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.medicalatlascontrol.ui.ControlApp
import com.example.medicalatlascontrol.ui.theme.MedicalAtlasControlTheme

class MainActivity : ComponentActivity() {
    private lateinit var vm: ControlViewModel
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")
        enableEdgeToEdge()
        vm = ViewModelProvider(this)[ControlViewModel::class.java]
        setContent {
            MedicalAtlasControlTheme(darkTheme = false, dynamicColor = false) {
                ControlApp(vm)
            }
        }
    }
    override fun onRestart() { super.onRestart(); Log.d(TAG, "onRestart") }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        Log.d(TAG, "onSaveInstanceState")
    }
    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        Log.d(TAG, "onRestoreInstanceState")
    }
    override fun onStart() { super.onStart(); Log.d(TAG, "onStart"); vm.setForeground(true) }
    override fun onResume() { super.onResume(); Log.d(TAG, "onResume") }
    override fun onPause() { Log.d(TAG, "onPause"); super.onPause() }
    override fun onStop() { Log.d(TAG, "onStop"); vm.setForeground(false); super.onStop() }
    override fun onDestroy() { Log.d(TAG, "onDestroy"); super.onDestroy() }
    companion object { const val TAG = "AtlasLifecycle" }
}
