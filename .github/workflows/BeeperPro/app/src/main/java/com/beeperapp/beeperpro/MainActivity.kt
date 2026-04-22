package com.beeperapp.beeperpro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var spinnerBeepDuration: Spinner
    private lateinit var spinnerInitialDelay: Spinner
    private lateinit var spinnerRepeatInterval: Spinner
    private lateinit var spinnerRepeatCount: Spinner
    private lateinit var layoutRepeatCount: android.view.View
    private lateinit var btnTestBeep: Button
    private lateinit var btnStartStop: Button
    private lateinit var tvStatus: TextView

    private val beepDurationValues = intArrayOf(1, 2, 3, 5, 10, 15, 30, 60)
    private val beepDurationLabels = arrayOf("1 Second","2 Seconds","3 Seconds","5 Seconds","10 Seconds","15 Seconds","30 Seconds","1 Minute")

    private val initialDelayValues = intArrayOf(0,5,10,15,20,30,45,60,90,120,180)
    private val initialDelayLabels = arrayOf("None (Start Now)","5 Minutes","10 Minutes","15 Minutes","20 Minutes","30 Minutes","45 Minutes","1 Hour","1.5 Hours","2 Hours","3 Hours")

    private val repeatIntervalValues = intArrayOf(0,1,2,5,10,15,20,30,45,60)
    private val repeatIntervalLabels = arrayOf("Once (No Repeat)","1 Minute","2 Minutes","5 Minutes","10 Minutes","15 Minutes","20 Minutes","30 Minutes","45 Minutes","1 Hour")

    private val repeatCountValues = intArrayOf(-1,2,3,4,5,10)
    private val repeatCountLabels = arrayOf("Unlimited","2 Times","3 Times","4 Times","5 Times","10 Times")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spinnerBeepDuration  = findViewById(R.id.spinnerBeepDuration)
        spinnerInitialDelay  = findViewById(R.id.spinnerInitialDelay)
        spinnerRepeatInterval = findViewById(R.id.spinnerRepeatInterval)
        spinnerRepeatCount   = findViewById(R.id.spinnerRepeatCount)
        layoutRepeatCount    = findViewById(R.id.layoutRepeatCount)
        btnTestBeep          = findViewById(R.id.btnTestBeep)
        btnStartStop         = findViewById(R.id.btnStartStop)
        tvStatus             = findViewById(R.id.tvStatus)

        setupSpinner(spinnerBeepDuration, beepDurationLabels, 3)   // default 5s
        setupSpinner(spinnerInitialDelay, initialDelayLabels, 0)
        setupSpinner(spinnerRepeatInterval, repeatIntervalLabels, 5) // default 15 min
        setupSpinner(spinnerRepeatCount, repeatCountLabels, 0)

        // Show/hide "Repeat How Many Times" based on interval selection
        spinnerRepeatInterval.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                layoutRepeatCount.visibility = if (repeatIntervalValues[pos] == 0)
                    android.view.View.GONE else android.view.View.VISIBLE
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        layoutRepeatCount.visibility = android.view.View.VISIBLE

        btnTestBeep.setOnClickListener { testBeep() }
        btnStartStop.setOnClickListener { toggleSession() }

        requestNotificationPermission()
        syncUI()
    }

    override fun onResume() {
        super.onResume()
        syncUI()
    }

    private fun syncUI() {
        val running = BeeperService.isRunning
        btnStartStop.text = if (running) "STOP SESSION" else "START SESSION"
        btnStartStop.setBackgroundColor(
            if (running) getColor(R.color.red) else getColor(R.color.green)
        )
        btnStartStop.setTextColor(
            if (running) getColor(android.R.color.white) else getColor(android.R.color.black)
        )
        tvStatus.text = if (running) "🟢 Session running in background" else ""
    }

    private fun setupSpinner(spinner: Spinner, labels: Array<String>, defaultIndex: Int) {
        val adapter = ArrayAdapter(this, R.layout.spinner_item, labels)
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(defaultIndex)
    }

    private fun testBeep() {
        val dur = beepDurationValues[spinnerBeepDuration.selectedItemPosition]
        val intent = Intent(this, BeeperService::class.java).apply {
            action = BeeperService.ACTION_TEST_BEEP
            putExtra(BeeperService.EXTRA_BEEP_DURATION, dur)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun toggleSession() {
        if (BeeperService.isRunning) {
            stopService(Intent(this, BeeperService::class.java))
            syncUI()
            return
        }

        val beepDur      = beepDurationValues[spinnerBeepDuration.selectedItemPosition]
        val initialDelay = initialDelayValues[spinnerInitialDelay.selectedItemPosition]
        val intervalMin  = repeatIntervalValues[spinnerRepeatInterval.selectedItemPosition]
        val maxBeeps     = repeatCountValues[spinnerRepeatCount.selectedItemPosition]

        val intent = Intent(this, BeeperService::class.java).apply {
            action = BeeperService.ACTION_START_SESSION
            putExtra(BeeperService.EXTRA_BEEP_DURATION,  beepDur)
            putExtra(BeeperService.EXTRA_INITIAL_DELAY,  initialDelay)
            putExtra(BeeperService.EXTRA_INTERVAL_MIN,   intervalMin)
            putExtra(BeeperService.EXTRA_MAX_BEEPS,      maxBeeps)
        }
        ContextCompat.startForegroundService(this, intent)
        syncUI()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
    }
}
