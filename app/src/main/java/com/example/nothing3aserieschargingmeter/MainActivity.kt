package com.example.nothing3aserieschargingmeter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.nothing3aserieschargingmeter.ui.theme.Nothing3aSeriesChargingMeterTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Nothing3aSeriesChargingMeterTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ChargingMeterScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun ChargingMeterScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isServiceRunning by remember { mutableStateOf(false) }
    var batteryLevel by remember { mutableIntStateOf(0) }
    var isCharging by remember { mutableStateOf(false) }
    val selectedModel by ModelSettings.getSelectedModel(context).collectAsState(initial = "")

    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                if (intent.action == android.content.Intent.ACTION_BATTERY_CHANGED) {
                    val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
                    batteryLevel = ((level * 100) / scale.toFloat()).toInt()
                    val status = intent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
                    isCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == android.os.BatteryManager.BATTERY_STATUS_FULL
                }
            }
        }
        context.registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startChargingService(context)
            isServiceRunning = true
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Nothing Charging Meter",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "Battery: $batteryLevel% ${if (isCharging) "(Charging)" else "(Not Charging)"}",
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(text = "Select Phone Model:", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        ModelSettings.models.forEach { (name, value) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                RadioButton(
                    selected = (selectedModel == value),
                    onClick = {
                        scope.launch {
                            ModelSettings.saveSelectedModel(context, value)
                        }
                    }
                )
                Text(text = name, style = MaterialTheme.typography.bodyLarge)
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val selectedModel = ModelSettings.getSelectedModel(context).first()
                    val intent = Intent(context, ChargingService::class.java).apply {
                        action = "TEST_PULSE"
                    }
                    context.startService(intent)
                }
            }
        ) {
            Text("Test Lights (Pulse)")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (isServiceRunning) {
                    stopChargingService(context)
                    isServiceRunning = false
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            startChargingService(context)
                            isServiceRunning = true
                        }
                    } else {
                        startChargingService(context)
                        isServiceRunning = true
                    }
                }
            }
        ) {
            Text(if (isServiceRunning) "Stop Meter" else "Start Meter")
        }
    }
}

private fun startChargingService(context: android.content.Context) {
    val intent = Intent(context, ChargingService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun stopChargingService(context: android.content.Context) {
    val intent = Intent(context, ChargingService::class.java)
    context.stopService(intent)
}

@Preview(showBackground = true)
@Composable
fun ChargingMeterPreview() {
    Nothing3aSeriesChargingMeterTheme {
        ChargingMeterScreen()
    }
}
