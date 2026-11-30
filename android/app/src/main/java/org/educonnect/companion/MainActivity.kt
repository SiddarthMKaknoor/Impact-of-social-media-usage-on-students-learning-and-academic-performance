package org.educonnect.companion

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("educonnect", Context.MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val status = TextView(this)
        val baseUrl = EditText(this).apply {
            hint = "HTTPS server URL"
            setText(prefs.getString("base_url", ""))
        }
        val apiToken = EditText(this).apply {
            hint = "Student API bearer token"
            setText(prefs.getString("api_token", ""))
        }
        val openSettings = Button(this)
        openSettings.text = "Grant Usage Access"
        openSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        val save = Button(this).apply {
            text = "Save server and account"
            setOnClickListener {
                prefs.edit()
                    .putString("base_url", baseUrl.text.toString().trim())
                    .putString("api_token", apiToken.text.toString().trim())
                    .apply()
                status.text = "Server and account saved"
            }
        }
        val pause = Button(this).apply {
            text = if (prefs.getBoolean("tracking_paused", false)) "Resume tracking" else "Pause tracking"
            setOnClickListener {
                val paused = !prefs.getBoolean("tracking_paused", false)
                prefs.edit().putBoolean("tracking_paused", paused).apply()
                text = if (paused) "Resume tracking" else "Pause tracking"
                status.text = if (paused) "Tracking paused" else "Tracking active"
            }
        }
        status.text = if (!hasUsagePermission()) {
            "Usage access not granted"
        } else if (prefs.getBoolean("tracking_paused", false)) {
            "Usage access granted · tracking paused"
        } else {
            "Usage access granted"
        }
        layout.addView(status)
        layout.addView(openSettings)
        layout.addView(baseUrl)
        layout.addView(apiToken)
        layout.addView(save)
        layout.addView(pause)
        setContentView(layout)
        if (hasUsagePermission() && !prefs.getBoolean("tracking_paused", false)) {
            scheduleSync()
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("educonnect", Context.MODE_PRIVATE)
        if (hasUsagePermission() && !prefs.getBoolean("tracking_paused", false)) scheduleSync()
    }

    private fun hasUsagePermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun scheduleSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "educonnect_usage_sync",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
