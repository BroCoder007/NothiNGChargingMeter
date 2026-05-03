package com.example.nothing3aserieschargingmeter

import android.app.*
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphException
import com.nothing.ketchum.GlyphManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ChargingService : Service() {

    private var mGM: GlyphManager? = null
    private var mCallback: GlyphManager.Callback? = null
    private var isSessionOpen = false
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val batteryPct = ((level * 100) / scale.toFloat()).toInt()
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                status == BatteryManager.BATTERY_STATUS_FULL

                updateGlyphProgress(batteryPct, isCharging)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service onCreate")
        initGlyph()
        registerBatteryReceiver()
        startForegroundService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service onStartCommand: action=${intent?.action}")
        if (intent?.action == "TEST_PULSE") {
            testPulse()
        }
        return START_STICKY
    }

    private fun testPulse() {
        if (mGM == null) return
        serviceScope.launch {
            try {
                if (!isSessionOpen) {
                    mGM?.openSession()
                    isSessionOpen = true
                }
                val builder = mGM!!.glyphFrameBuilder
                val frame = builder.buildChannelC().buildPeriod(2000).buildCycles(3).build()
                Log.d(TAG, "Starting test pulse...")
                mGM!!.animate(frame)
            } catch (e: Exception) {
                Log.e(TAG, "Test pulse failed: ${e.message}")
            }
        }
    }

    private fun initGlyph() {
        mCallback = object : GlyphManager.Callback {
            override fun onServiceConnected(componentName: ComponentName) {
                Log.d(TAG, "Glyph service connected. Registering device...")
                serviceScope.launch {
                    try {
                        val selectedModel = ModelSettings.getSelectedModel(applicationContext).first()
                        Log.d(TAG, "Registering with model preference: $selectedModel")
                        mGM?.register(selectedModel)
                        
                        mGM?.openSession()
                        isSessionOpen = true
                        Log.d(TAG, "Glyph session opened successfully.")
                    } catch (e: GlyphException) {
                        Log.e(TAG, "Glyph registration/session error: ${e.message}")
                    }
                }
            }

            override fun onServiceDisconnected(componentName: ComponentName) {
                Log.d(TAG, "Glyph service disconnected.")
                isSessionOpen = false
            }
        }
        mGM = GlyphManager.getInstance(applicationContext)
        mGM?.init(mCallback)
    }

    private fun registerBatteryReceiver() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        registerReceiver(batteryReceiver, filter)
    }

    private fun startForegroundService() {
        val channelId = "charging_meter_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Charging Meter Service",
                NotificationManager.IMPORTANCE_LOW,
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Charging Meter Active")
            .setContentText("Monitoring battery and updating Glyphs")
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    private fun updateGlyphProgress(progress: Int, isCharging: Boolean) {
        Log.d(TAG, "updateGlyphProgress: progress=$progress, isCharging=$isCharging, sessionOpen=$isSessionOpen")
        if (mGM == null) return

        try {
            if (isCharging) {
                if (!isSessionOpen) {
                    Log.d(TAG, "Session not open, opening session before update...")
                    mGM?.openSession()
                    isSessionOpen = true
                }

                serviceScope.launch {
                    val selectedModel = ModelSettings.getSelectedModel(applicationContext).first()
                    
                    // Define clockwise LED sequences based on indices from README
                    val sequence = when (selectedModel) {
                        Glyph.DEVICE_24111 -> {
                            // Phone (3a): A1..A11 (20..30), B1..B5 (31..35), C1..C20 (0..19)
                            (20..30).toList() + (31..35).toList() + (0..19).toList()
                        }
                        Glyph.DEVICE_23111, Glyph.DEVICE_23113 -> {
                            // Phone (2a) / 2a Plus: 
                            // C24..C1 (23 down to 0) - This is clockwise top-right to bottom-left
                            // A (25) is top, B (24) is bottom-right? 
                            // README: C1 is bottom-left, C24 is top-right.
                            // Clockwise for 2a: C24..C1 (23..0), then A(25), then B(24)?
                            // Actually, looking at the 2a layout: A, B, and C circle.
                            (23 downTo 0).toList() + listOf(25, 24)
                        }
                        Glyph.DEVICE_22111 -> {
                            // Phone (2): 
                            // A1-A2 (0-1), B1 (2), C1_16..C1_1 (18 down to 3), C2-C6 (19-23), D1_8..D1_1 (32 down to 25), E1 (24)
                            listOf(0, 1, 2) + (18 downTo 3).toList() + (19..23).toList() + (32 downTo 25).toList() + listOf(24)
                        }
                        Glyph.DEVICE_20111 -> {
                            // Phone (1): 
                            // A1 (0), B1 (1), C1..C4 (2..5), D1_8..D1_1 (14 down to 7), E1 (6)
                            listOf(0, 1) + (2..5).toList() + (14 downTo 7).toList() + listOf(6)
                        }
                        Glyph.DEVICE_25111 -> {
                            // Phone (4a): A1..A6 (0..5)
                            (0..5).toList()
                        }
                        else -> (0..10).toList() // Fallback
                    }

                    val totalLeds = sequence.size
                    val numOn = (progress * totalLeds) / 100
                    
                    val builder = mGM!!.glyphFrameBuilder
                    Log.d(TAG, "Turning on $numOn out of $totalLeds LEDs for $progress% charge")
                    
                    for (i in 0 until numOn) {
                        builder.buildChannel(sequence[i])
                    }
                    
                    val frame = builder.build()
                    mGM!!.toggle(frame)
                }
            } else {
                Log.d(TAG, "Not charging, turning off Glyphs.")
                mGM!!.turnOff()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error updating Glyph: ${e.message}")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        unregisterReceiver(batteryReceiver)
        try {
            if (isSessionOpen) {
                mGM?.turnOff()
                mGM?.closeSession()
            }
        } catch (e: GlyphException) {
            Log.e(TAG, "Error closing Glyph session: ${e.message}")
        }
        mGM?.unInit()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ChargingService"
    }
}
