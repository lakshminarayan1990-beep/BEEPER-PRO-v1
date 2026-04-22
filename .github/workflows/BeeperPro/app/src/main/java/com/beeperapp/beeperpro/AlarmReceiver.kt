package com.beeperapp.beeperpro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * AlarmManager delivers its broadcast here even when the screen is off.
 * We immediately forward it to BeeperService (a foreground service)
 * so audio and vibration can play.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, BeeperService::class.java).apply {
            action = intent.action
            intent.extras?.let { putExtras(it) }
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
