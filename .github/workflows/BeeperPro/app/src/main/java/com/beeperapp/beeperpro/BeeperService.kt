package com.beeperapp.beeperpro

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.util.Log
import androidx.core.app.NotificationCompat

class BeeperService : Service() {

    companion object {
        const val ACTION_START_SESSION = "ACTION_START_SESSION"
        const val ACTION_TEST_BEEP     = "ACTION_TEST_BEEP"
        const val ACTION_DO_BEEP       = "ACTION_DO_BEEP"
        const val ACTION_STOP          = "ACTION_STOP"

        const val EXTRA_BEEP_DURATION  = "beep_duration"
        const val EXTRA_INITIAL_DELAY  = "initial_delay_min"
        const val EXTRA_INTERVAL_MIN   = "interval_min"
        const val EXTRA_MAX_BEEPS      = "max_beeps"
        const val EXTRA_BEEPS_DONE     = "beeps_done"

        const val CHANNEL_ID           = "beeper_channel"
        const val NOTIF_ID             = 1

        var isRunning = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private var alarmManager: AlarmManager? = null
    private var pendingBeep: PendingIntent? = null

    // Session config — persisted across alarm firings via Intent extras
    private var beepDuration = 5
    private var intervalMin  = 15
    private var maxBeeps     = -1
    private var beepsDone    = 0

    override fun onCreate() {
        super.onCreate()
        alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {

            ACTION_START_SESSION -> {
                beepDuration = intent.getIntExtra(EXTRA_BEEP_DURATION, 5)
                intervalMin  = intent.getIntExtra(EXTRA_INTERVAL_MIN, 15)
                maxBeeps     = intent.getIntExtra(EXTRA_MAX_BEEPS, -1)
                beepsDone    = 0
                val initialDelayMin = intent.getIntExtra(EXTRA_INITIAL_DELAY, 0)

                isRunning = true
                startForeground(NOTIF_ID, buildNotification("Session active — waiting for first beep"))

                val delayMs = initialDelayMin * 60 * 1000L
                scheduleNextBeep(delayMs)
            }

            ACTION_DO_BEEP -> {
                // Fired by AlarmManager — screen may be off, this still runs
                beepDuration = intent.getIntExtra(EXTRA_BEEP_DURATION, beepDuration)
                intervalMin  = intent.getIntExtra(EXTRA_INTERVAL_MIN,  intervalMin)
                maxBeeps     = intent.getIntExtra(EXTRA_MAX_BEEPS,     maxBeeps)
                beepsDone    = intent.getIntExtra(EXTRA_BEEPS_DONE,    beepsDone)

                beepsDone++
                updateNotification("🔔 BEEPING! ($beepsDone${if (maxBeeps > 0) "/$maxBeeps" else ""})")
                performBeep()

                val done = intervalMin == 0 || (maxBeeps != -1 && beepsDone >= maxBeeps)
                if (done) {
                    stopSelf()
                } else {
                    val nextDelayMs = intervalMin * 60 * 1000L
                    scheduleNextBeepWithState(nextDelayMs)
                }
            }

            ACTION_TEST_BEEP -> {
                beepDuration = intent.getIntExtra(EXTRA_BEEP_DURATION, 5)
                if (!isRunning) startForeground(NOTIF_ID, buildNotification("Test beep"))
                performBeep()
                if (!isRunning) handler.postDelayed({ stopSelf() }, (beepDuration * 1000 + 500).toLong())
            }

            ACTION_STOP -> stopSelf()
        }
        return START_STICKY
    }

    // ── Schedule next alarm using AlarmManager (survives screen off) ──────────
    private fun scheduleNextBeep(delayMs: Long) {
        val triggerAt = System.currentTimeMillis() + delayMs
        val beepIntent = buildBeepIntent()
        pendingBeep = beepIntent

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager?.canScheduleExactAlarms() == false) {
            // Fallback to inexact if exact alarms not permitted
            alarmManager?.set(AlarmManager.RTC_WAKEUP, triggerAt, beepIntent)
        } else {
            alarmManager?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, beepIntent)
        }

        val secLeft = delayMs / 1000
        updateNotification("Next beep in ${formatSec(secLeft)}")
    }

    private fun scheduleNextBeepWithState(delayMs: Long) {
        val triggerAt = System.currentTimeMillis() + delayMs
        val beepIntent = buildBeepIntentWithState()
        pendingBeep = beepIntent

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager?.canScheduleExactAlarms() == false) {
            alarmManager?.set(AlarmManager.RTC_WAKEUP, triggerAt, beepIntent)
        } else {
            alarmManager?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, beepIntent)
        }

        val secLeft = delayMs / 1000
        updateNotification("Next beep in ${formatSec(secLeft)} (${beepsDone}${if (maxBeeps > 0) "/$maxBeeps" else ""} done)")
    }

    private fun buildBeepIntent(): PendingIntent {
        val i = Intent(this, AlarmReceiver::class.java).apply {
            action = ACTION_DO_BEEP
            putExtra(EXTRA_BEEP_DURATION, beepDuration)
            putExtra(EXTRA_INTERVAL_MIN,  intervalMin)
            putExtra(EXTRA_MAX_BEEPS,     maxBeeps)
            putExtra(EXTRA_BEEPS_DONE,    beepsDone)
        }
        return PendingIntent.getBroadcast(this, 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildBeepIntentWithState(): PendingIntent {
        val i = Intent(this, AlarmReceiver::class.java).apply {
            action = ACTION_DO_BEEP
            putExtra(EXTRA_BEEP_DURATION, beepDuration)
            putExtra(EXTRA_INTERVAL_MIN,  intervalMin)
            putExtra(EXTRA_MAX_BEEPS,     maxBeeps)
            putExtra(EXTRA_BEEPS_DONE,    beepsDone)
        }
        return PendingIntent.getBroadcast(this, 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    // ── Beep using ToneGenerator (works with screen off, respects ringer) ─────
    private fun performBeep() {
        try {
            // Acquire a partial wake lock so CPU stays on for the beep duration
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BeeperPro::BeepLock")
            wl.acquire((beepDuration * 1000 + 2000).toLong())

            // Use STREAM_ALARM so volume controls affect it and it plays even in Do Not Disturb
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100) // 100 = max volume

            // Play a repeated CDMA loud beep pattern for full duration
            val beepMs = beepDuration * 1000
            val singleBeepMs = 500
            var elapsed = 0
            val r = Runnable {
                toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, singleBeepMs)
            }

            // Schedule beep pulses across the full duration
            var t = 0L
            while (t < beepMs) {
                val delay = t
                handler.postDelayed({
                    try { toneGen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, singleBeepMs) } catch (_: Exception) {}
                }, delay)
                t += 600
            }

            // Release wake lock after beep finishes
            handler.postDelayed({
                try { toneGen.release() } catch (_: Exception) {}
                if (wl.isHeld) wl.release()
            }, (beepMs + 800).toLong())

            // Also vibrate
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 400, 200, 400, 200, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }

        } catch (e: Exception) {
            Log.e("BeeperService", "Beep error: ${e.message}")
        }
    }

    // ── Notifications ─────────────────────────────────────────────────────────
    private fun createNotificationChannel() {
        val chan = NotificationChannel(CHANNEL_ID, "Beeper Pro", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Beeper Pro session status"
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = PendingIntent.getService(this, 99,
            Intent(this, BeeperService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Beeper Pro")
            .setContentText(text)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_delete, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    private fun formatSec(sec: Long): String {
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return when {
            h > 0  -> "${h}h ${m}m"
            m > 0  -> "${m}m ${s}s"
            else   -> "${s}s"
        }
    }

    override fun onDestroy() {
        isRunning = false
        alarmManager?.cancel(pendingBeep)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}
