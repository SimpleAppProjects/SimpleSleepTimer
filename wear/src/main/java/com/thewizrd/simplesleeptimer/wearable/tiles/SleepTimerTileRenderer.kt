package com.thewizrd.simplesleeptimer.wearable.tiles

import android.content.Context
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_CENTER
import androidx.wear.protolayout.layout.box
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import com.thewizrd.shared_resources.helpers.WearConnectionStatus
import com.thewizrd.simplesleeptimer.wearable.tiles.layouts.StartTimerLayout
import com.thewizrd.simplesleeptimer.wearable.tiles.layouts.TimerProgressLayout
import com.thewizrd.simplesleeptimer.wearable.tiles.layouts.WearConnectionStatusLayout
import com.thewizrd.simplesleeptimer.wearable.tiles.layouts.getTapAction

class SleepTimerTileRenderer(context: Context, debugResourceMode: Boolean = false) :
    SingleTileLayoutRendererWithState<TimerState, Unit>(context, debugResourceMode) {
    companion object {
        internal const val ID_5MIN = "id_5m"
        internal const val ID_10MIN = "id_10m"
        internal const val ID_15MIN = "id_15m"
        internal const val ID_20MIN = "id_20m"
        internal const val ID_30MIN = "id_30m"
        internal const val ID_STOP = "id_stop"

        // Resource IDs
        internal const val ID_LOCAL_TIMER = "id_local_timer_ico"
        internal const val ID_REMOTE_TIMER = "id_remote_timer_ico"
    }

    override fun MaterialScope.renderTile(
        state: TimerState,
        deviceParameters: DeviceParametersBuilders.DeviceParameters
    ): LayoutElement {
        return box(
            modifier = LayoutModifier.clickable(
                id = if (state.isLocalTimer) ID_LOCAL_TIMER else ID_REMOTE_TIMER,
                action = getTapAction(context, state.isLocalTimer)
            ),
            height = expand(),
            width = expand(),
            horizontalAlignment = HORIZONTAL_ALIGN_CENTER,
            verticalAlignment = VERTICAL_ALIGN_CENTER,
            contents = arrayOf(
                if (state is RemoteTimerTileState) {
                    if (state.connectionStatus == WearConnectionStatus.CONNECTED) {
                        renderNormalTile(state)
                    } else {
                        renderTileForConnectionStatus(
                            state.connectionStatus
                        )
                    }
                } else {
                    renderNormalTile(state)
                }
            )
        )
    }

    private fun MaterialScope.renderNormalTile(
        state: TimerState
    ): LayoutElement {
        return if (state.timerModel?.isRunning == true) {
            TimerProgressLayout(context = context, state)
        } else {
            StartTimerLayout(context = context, state)
        }
    }

    private fun MaterialScope.renderTileForConnectionStatus(
        connectionStatus: WearConnectionStatus
    ): LayoutElement {
        return WearConnectionStatusLayout(context, connectionStatus)
    }

    override fun getResourcesVersionForTileState(state: TimerState): String {
        return "isLocalTimer=${state.isLocalTimer}"
    }
}

internal enum class TimerTileDuration {
    DURATION_5,
    DURATION_10,
    DURATION_15,
    DURATION_20,
    DURATION_25,
    DURATION_30,
}