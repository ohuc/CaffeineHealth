package com.uc.caffeine.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.setWidgetPreviews
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

object CaffeineWidgetUpdater {

    private const val WORK_NAME = "caffeine_widget_refresh"
    private const val TAG = "CaffeineWidgetUpdater"

    /**
     * Re-renders every placed widget with fresh data. `updateAll()` alone isn't enough: for an
     * instance whose Glance session is still alive it only recomposes against the stored state,
     * so data loaded in `provideGlance` would stay stale. Bumping the refresh token in that state
     * is what makes a live session reload (see [CaffeineGlanceWidget]).
     */
    suspend fun update(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val token = System.currentTimeMillis()
        for ((receiver, widget) in widgets()) {
            // IDs come from the manifest receiver, not GlanceAppWidgetManager.getGlanceIds(): that
            // looks widgets up by GlanceAppWidget class name, which is only as reliable as the
            // shrinker keeping those classes distinct (#63).
            val appWidgetIds = appWidgetManager.getAppWidgetIds(ComponentName(context, receiver))
            for (appWidgetId in appWidgetIds) {
                // One broken instance must not keep the others from refreshing.
                try {
                    val id = manager.getGlanceIdBy(appWidgetId)
                    updateAppWidgetState(context, id) { it[WidgetStateKeys.RefreshToken] = token }
                    widget.update(context, id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Widget update failed for $appWidgetId", e)
                }
            }
        }
    }

    /** Whether [glanceId] is an instance placed through receiver [R] (see [update] for why not getGlanceIds). */
    internal inline fun <reified R : GlanceAppWidgetReceiver> isPlacedBy(context: Context, glanceId: GlanceId): Boolean {
        val appWidgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrNull()
            ?: return false
        return appWidgetId in AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, R::class.java))
    }

    /** Each manifest receiver with the widget it hosts; a widget is only ever drawn into its own IDs. */
    private fun widgets(): List<Pair<Class<out GlanceAppWidgetReceiver>, GlanceAppWidget>> = listOf(
        CaffeineNowWidgetReceiver::class.java to CaffeineNowWidget(),
        QuickAddWidgetReceiver::class.java to QuickAddWidget(),
        CombinedWidgetReceiver::class.java to CombinedWidget(),
        CaffeineRingWidgetReceiver::class.java to CaffeineRingWidget(),
    )

    fun schedulePeriodicRefresh(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CaffeineDecayWorker>(15, TimeUnit.MINUTES).build(),
        )
    }

    /**
     * Publishes Glance-rendered previews to the system widget picker on Android 15+.
     * No-op on earlier versions — the appwidget-provider's `previewImage` drawable is used instead.
     * Rate limited by the platform (~2 calls/hour); failures are logged but not surfaced.
     */
    suspend fun publishWidgetPreviews(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return true
        val mgr = GlanceAppWidgetManager(context)
        val results = listOf(
            runCatching { mgr.setWidgetPreviews<CaffeineNowWidgetReceiver>() }
                .onFailure { Log.w(TAG, "setWidgetPreviews(CaffeineNow) failed", it) }
                .getOrNull(),
            runCatching { mgr.setWidgetPreviews<QuickAddWidgetReceiver>() }
                .onFailure { Log.w(TAG, "setWidgetPreviews(QuickAdd) failed", it) }
                .getOrNull(),
            runCatching { mgr.setWidgetPreviews<CombinedWidgetReceiver>() }
                .onFailure { Log.w(TAG, "setWidgetPreviews(Combined) failed", it) }
                .getOrNull(),
            runCatching { mgr.setWidgetPreviews<CaffeineRingWidgetReceiver>() }
                .onFailure { Log.w(TAG, "setWidgetPreviews(CaffeineRing) failed", it) }
                .getOrNull(),
        )
        // Rate-limited calls return a code rather than throwing.
        return results.all { it == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS }
    }

    /**
     * [publishWidgetPreviews] once per app version and language. The previews only change with
     * those, the platform rate-limits the call, and rendering them composes every widget, so
     * calling it on every Activity start wasted work at launch. A failed attempt is retried on
     * the next launch. Call off the main thread.
     */
    suspend fun publishWidgetPreviewsIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val key = "${com.uc.caffeine.BuildConfig.VERSION_CODE}:" +
            context.resources.configuration.locales.toLanguageTags()
        val prefs = context.getSharedPreferences(PREVIEW_PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(PREVIEW_KEY, null) == key) return
        if (publishWidgetPreviews(context)) prefs.edit().putString(PREVIEW_KEY, key).apply()
    }

    private const val PREVIEW_PREFS = "widget_previews"
    private const val PREVIEW_KEY = "published_for"
}
