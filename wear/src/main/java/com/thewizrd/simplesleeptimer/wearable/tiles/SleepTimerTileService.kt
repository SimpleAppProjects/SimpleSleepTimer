package com.thewizrd.simplesleeptimer.wearable.tiles

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.tiles.EventBuilders.TileInteractionEvent
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import com.thewizrd.shared_resources.appLib
import com.thewizrd.shared_resources.helpers.WearConnectionStatus
import com.thewizrd.shared_resources.utils.AnalyticsLogger
import com.thewizrd.shared_resources.utils.Logger
import com.thewizrd.simplesleeptimer.datastore.remoteTimerDataStore
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_10MIN
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_15MIN
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_20MIN
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_30MIN
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_5MIN
import com.thewizrd.simplesleeptimer.wearable.tiles.SleepTimerTileRenderer.Companion.ID_STOP
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

class SleepTimerTileService : BaseM3TileService() {
    companion object {
        private const val TAG = "SleepTimerTileService"

        fun requestTileUpdate(context: Context) {
            updateJob?.cancel()

            updateJob = appLib.appScope.launch {
                delay(1.seconds)
                if (isActive) {
                    Logger.debug(TAG, "requesting tile update")
                    getUpdater(context).requestUpdate(SleepTimerTileService::class.java)
                }
            }
        }

        @JvmStatic
        val isInFocus: Boolean get() = activeTiles.get() > 0

        @JvmStatic
        val isUpdating: Boolean get() = activeTileRequests.get() > 0

        private val activeTiles = AtomicInteger(0)
        private val activeTileRequests = AtomicInteger(0)

        private var updateJob: Job? = null
    }

    private lateinit var tileMessenger: TimerTileMessenger
    private lateinit var tileStateFlow: StateFlow<RemoteTimerTileState?>
    private lateinit var tileRenderer: SleepTimerTileRenderer

    override fun onCreate() {
        super.onCreate()
        Logger.debug(TAG, "creating service...")

        tileRenderer = SleepTimerTileRenderer(this)
        tileMessenger = TimerTileMessenger(this)

        tileMessenger.register()
        tileStateFlow = this.remoteTimerDataStore.data
            .combine(tileMessenger.connectionState) { cache, connectionStatus ->

                RemoteTimerTileState(
                    connectionStatus = connectionStatus,
                    isLocalTimer = cache.isLocalTimer,
                    timerModel = cache.timerModel,
                )
            }
            .stateIn(
                serviceScope,
                started = SharingStarted.Eagerly,
                initialValue = null
            )
    }

    override fun onDestroy() {
        Logger.debug(TAG, "destroying service...")
        tileMessenger.unregister()
        super.onDestroy()
    }

    override fun onTileInteractionEnterEvent(requestParams: TileInteractionEvent) {
        Logger.debug(TAG, "onTileEnterEvent called with: tileId = ${requestParams.tileId}")
        AnalyticsLogger.logEvent("on_tile_enter", Bundle().apply {
            putString("tile", TAG)
        })
        activeTiles.incrementAndGet()

        serviceScope.launch {
            tileMessenger.checkConnectionStatus()
            tileMessenger.requestUpdate()
        }
    }

    override fun onTileInteractionLeaveEvent(requestParams: TileInteractionEvent) {
        Logger.debug(TAG, "$TAG: onTileLeaveEvent called with: tileId = ${requestParams.tileId}")
        activeTiles.decrementAndGet()
    }

    override suspend fun MaterialScope.tileResponse(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        Logger.debug(TAG, "tileRequest: ${requestParams.currentState}")
        val startTime = SystemClock.elapsedRealtimeNanos()
        activeTileRequests.incrementAndGet()

        try {
            tileMessenger.checkConnectionStatus()

            if (requestParams.currentState.lastClickableId.isNotBlank()) {
                when (requestParams.currentState.lastClickableId) {
                    ID_5MIN -> tileMessenger.requestTimerStart(5)
                    ID_10MIN -> tileMessenger.requestTimerStart(10)
                    ID_15MIN -> tileMessenger.requestTimerStart(15)
                    ID_20MIN -> tileMessenger.requestTimerStart(20)
                    ID_30MIN -> tileMessenger.requestTimerStart(30)
                    ID_STOP -> tileMessenger.requestTimerStop()
                }
            }

            // Try to await for connection status change only if necessary
            if (tileStateFlow.value == null || tileStateFlow.value?.connectionStatus == WearConnectionStatus.CONNECTING) {
                withTimeoutOrNull(2.seconds) {
                    tileStateFlow.first { it?.connectionStatus == WearConnectionStatus.CONNECTED }
                }
            }

            val tileState = latestTileState()

            if (tileState.isEmpty) {
                AnalyticsLogger.logEvent("remotetile_state_empty", Bundle().apply {
                    putBoolean("isCoroutineActive", currentCoroutineContext().isActive)
                })
            }

            Logger.debug(TAG, "Rendering timeline...")
            return with(tileRenderer) {
                renderTimeline(tileState, requestParams)
            }
        } finally {
            activeTileRequests.decrementAndGet()

            val endTime = SystemClock.elapsedRealtimeNanos()
            val duration = Duration.ofNanos(endTime - startTime)
            Logger.debug(TAG, "Duration - $duration")

            AnalyticsLogger.logEvent("remotetile_tileRequest", Bundle().apply {
                putLong("duration", duration.toMillis())
            })
        }
    }

    private suspend fun latestTileState(): RemoteTimerTileState {
        var tileState = tileStateFlow.filterNotNull().first()

        if (tileState.isEmpty) {
            Logger.debug(TAG, "No tile state available. loading from remote...")
            tileMessenger.requestUpdate()

            // Try to await for full metadata change
            runCatching {
                withTimeoutOrNull(5.seconds) {
                    tileState = tileStateFlow.filterNotNull().first { newState ->
                        !newState.isEmpty
                    }
                }
            }
        }

        return tileState
    }
}