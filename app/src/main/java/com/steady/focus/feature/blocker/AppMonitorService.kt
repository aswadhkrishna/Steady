package com.steady.focus.feature.blocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.steady.focus.MainActivity
import com.steady.focus.core.data.AppLockMode
import com.steady.focus.core.data.SteadyPreferences
import com.steady.focus.core.data.SteadyState
import com.steady.focus.feature.tutor.ui.BreakGateQuizActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var preferences: SteadyPreferences
    private lateinit var usageStatsManager: UsageStatsManager

    private val latestState = MutableStateFlow(SteadyState())
    private var monitorJob: Job? = null

    private var lastEventQueryTime = 0L
    private var currentForegroundPackage: String? = null
    private var lastRoastPackage: String? = null
    private var lastRoastTimeMillis = 0L

    override fun onCreate() {
        super.onCreate()
        preferences = SteadyPreferences(applicationContext)
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        createNotificationChannel()

        serviceScope.launch {
            preferences.stateFlow.collect { state ->
                latestState.value = state
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        lastEventQueryTime = System.currentTimeMillis() - 5_000L

        monitorJob = serviceScope.launch {
            while (isActive) {
                val state = latestState.value
                val now = System.currentTimeMillis()

                if (state.sessionEndTimeMillis in 1..now) {
                    val finishedEndMillis = state.sessionEndTimeMillis
                    preferences.stopSession()
                    if (state.breakGateEnabled && state.isAiConfigured) {
                        BreakGateQuizActivity.launchIfNeeded(this@AppMonitorService, finishedEndMillis)
                    }
                    if (!state.alwaysGuardApps) {
                        stopSelf()
                        break
                    }
                }

                if (state.temporaryUnlocks.values.any { it <= now }) {
                    preferences.clearExpiredUnlocks(now)
                }

                val shouldGuard = (state.isSessionActive || state.alwaysGuardApps) &&
                    state.blockedPackages.isNotEmpty()

                if (shouldGuard && PermissionUtils.hasUsageStatsPermission(this@AppMonitorService)) {
                    val fgPkg = queryForegroundPackage(now)
                    if (fgPkg != null &&
                        fgPkg != packageName &&
                        fgPkg in state.blockedPackages
                    ) {
                        val effectiveMode = if (state.isSessionActive && state.strictModeEnabled) {
                            AppLockMode.HARD_BLOCK
                        } else {
                            state.appLockMode
                        }

                        val isUnlocked = effectiveMode == AppLockMode.QUIZ_PASSWORD &&
                            state.isTemporarilyUnlocked(fgPkg, now)

                        if (isUnlocked) {
                            lastRoastPackage = null
                        } else {
                            val shouldTrigger = fgPkg != lastRoastPackage ||
                                (now - lastRoastTimeMillis) > ROAST_COOLDOWN_MS
                            if (shouldTrigger) {
                                lastRoastPackage = fgPkg
                                lastRoastTimeMillis = now
                                val remaining = if (state.isSessionActive) {
                                    (state.sessionEndTimeMillis - now).coerceAtLeast(0L)
                                } else {
                                    0L
                                }
                                launchRoastOverlay(fgPkg, remaining, effectiveMode)
                            }
                        }
                    } else if (fgPkg != null && fgPkg !in state.blockedPackages) {
                        lastRoastPackage = null
                    }
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun queryForegroundPackage(now: Long): String? {
        val begin = (lastEventQueryTime - 1_500L).coerceAtLeast(0L)
        val events = usageStatsManager.queryEvents(begin, now)
        val event = UsageEvents.Event()
        var latestPkg = currentForegroundPackage

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResumed && !event.packageName.isNullOrBlank()) {
                latestPkg = event.packageName
            }
        }

        lastEventQueryTime = now
        currentForegroundPackage = latestPkg
        return latestPkg
    }

    private fun launchRoastOverlay(
        blockedPkg: String,
        remainingMillis: Long,
        lockMode: AppLockMode
    ) {
        val intent = Intent(this, RoastActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(RoastActivity.EXTRA_BLOCKED_PACKAGE, blockedPkg)
            putExtra(RoastActivity.EXTRA_REMAINING_MILLIS, remainingMillis.coerceAtLeast(0L))
            putExtra(RoastActivity.EXTRA_LOCK_MODE, lockMode.name)
        }
        startActivity(intent)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Steady Focus Guard",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Steady app blocking active during focus sessions."
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Steady Focus Active")
            .setContentText("Distracting apps are locked during your session.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "steady_focus_channel"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 1_200L
        private const val ROAST_COOLDOWN_MS = 2_500L
        private const val ACTION_STOP = "com.steady.focus.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
