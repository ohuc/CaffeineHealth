package com.uc.caffeine

import android.app.Application
import android.content.Context
import com.uc.caffeine.data.DailyLocalBackup
import com.uc.caffeine.data.SettingsRepository
import com.uc.caffeine.monetization.DistributionServices
import com.uc.caffeine.monetization.FlavorServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CaffeineApplication : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(com.uc.caffeine.util.AppLocale.wrap(base))
    }
    val distributionServices: DistributionServices by lazy { FlavorServices.create(this) }

    override fun onCreate() {
        super.onCreate()
        // Helper processes (e.g. Play's icon-switch restarter) only run their own component.
        if (getProcessName() != packageName) return
        com.uc.caffeine.util.AppLocale.migrateToPlatform(this)
        distributionServices
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            distributionServices.featureAccess.snapshots
                .distinctUntilChangedBy { listOf(it.source, it.expired, it.verification) }
                .drop(1)
                .collect { com.uc.caffeine.widget.CaffeineWidgetUpdater.update(this@CaffeineApplication) }
        }
        scope.launch {
            var previous: Pair<Boolean, String?>? = null
            SettingsRepository(this@CaffeineApplication).dailyBackupStatus.map { it.enabled to it.folder?.uri }
                .distinctUntilChanged()
                .collect { destination ->
                    val restart = previous?.first == true && previous?.second != destination.second
                    DailyLocalBackup.updateSchedule(this@CaffeineApplication, destination.first, restart)
                    previous = destination
                }
        }
    }
}

val Context.distributionServices: DistributionServices
    get() = (applicationContext as CaffeineApplication).distributionServices
