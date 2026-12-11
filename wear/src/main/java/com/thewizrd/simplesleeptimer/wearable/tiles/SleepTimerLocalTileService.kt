package com.thewizrd.simplesleeptimer.wearable.tiles

import android.content.Context
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import com.thewizrd.shared_resources.services.BaseTimerService
import com.thewizrd.shared_resources.sleeptimer.TimerDataModel
import com.thewizrd.shared_resources.utils.Logger
import com.thewizrd.simplesleeptimer.services.TimerService
import com.thewizrd.simplesleeptimer.utils.connectService

class SleepTimerLocalTileService : BaseM3TileService() {
    companion object {
        private const val TAG = "SleepTimerLocalTileService"

        fun requestTileUpdate(context: Context) {
            getUpdater(context).requestUpdate(SleepTimerLocalTileService::class.java)
        }
    }

    private val tileRenderer = SleepTimerTileRenderer(this)

    override fun onCreate() {
        super.onCreate()
        Logger.debug(TAG, "creating service...")
    }

    override fun onDestroy() {
        Logger.debug(TAG, "destroying service...")
        super.onDestroy()
    }

    override suspend fun MaterialScope.tileResponse(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        val connectionPair = connectService<TimerService, BaseTimerService.LocalBinder>()
        val timerBinder = connectionPair.first
        val serviceConnection = connectionPair.second

        if (requestParams.currentState.lastClickableId.isNotBlank()) {
            when (requestParams.currentState.lastClickableId) {
                SleepTimerTileRenderer.ID_5MIN -> timerBinder.startTimer(5)
                SleepTimerTileRenderer.ID_10MIN -> timerBinder.startTimer(10)
                SleepTimerTileRenderer.ID_15MIN -> timerBinder.startTimer(15)
                SleepTimerTileRenderer.ID_20MIN -> timerBinder.startTimer(20)
                SleepTimerTileRenderer.ID_30MIN -> timerBinder.startTimer(30)
                SleepTimerTileRenderer.ID_STOP -> timerBinder.cancelTimer()
            }
        }

        runCatching {
            unbindService(serviceConnection)
        }

        val model = TimerDataModel.getDataModel().toModel()
        val state = TimerTileState(true, model)

        return with(tileRenderer) {
            renderTimeline(state, requestParams)
        }
    }
}