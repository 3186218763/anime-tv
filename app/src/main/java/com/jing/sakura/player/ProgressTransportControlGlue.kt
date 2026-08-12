/*
 * Copyright 2020 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.jing.sakura.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.leanback.media.MediaPlayerAdapter
import androidx.leanback.media.PlaybackTransportControlGlue
import androidx.leanback.media.PlayerAdapter
import androidx.leanback.widget.Action
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.PlaybackControlsRow.PlayPauseAction
import com.jing.sakura.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Custom [PlaybackTransportControlGlue] that exposes a callback when the progress is updated.
 *
 * The callback is triggered based on a progress interval defined in several ways depending on the
 * [PlayerAdapter].
 *
 * [LeanbackPlayerAdapter] example:
 * ```
 *     private val updateMillis = 16
 *     LeanbackPlayerAdapter(context, exoplayer, updateMillis)
 * ```
 *
 * [MediaPlayerAdapter] example:
 * ```
 *     object : MediaPlayerAdapter(context) {
 *         private val updateMillis = 16
 *         override fun getProgressUpdatingInterval(): Int {
 *             return updateMillis
 *         }
 *     }
 * ```
 */
class ProgressTransportControlGlue<T : PlayerAdapter>(
    context: Context,
    private val lifeCycleScope: CoroutineScope,
    private val activity: Activity,
    impl: T,
    private val onPlayPauseAction: (action: PlayPauseAction) -> Boolean = { false },
    private val updateProgress: () -> Unit,
    private val chooseEpisode: () -> Unit = {},
    /** 相对快进/快退（毫秒，正为前进，负为后退），回调返回实际跳转后的位置（毫秒）。 */
    private val onSeekRelative: (deltaMillis: Long) -> Long = { _ -> -1L },
    /** 数字键跳集（1..9 -> 对应集，0 -> 第10集），返回是否消费。 */
    private val onJumpEpisode: (Int) -> Boolean = { false },
    /** 打开播放设置面板。 */
    private val onOpenSettings: () -> Unit = {},
) : PlaybackTransportControlGlue<T>(context, impl) {

    private var backPressed = false

    /** OK 键连续 keyDown 计数，超过阈值视为长按 -> 打开设置面板。 */
    private var centerKeyDownCount = 0

    private val episodeListAction: Action = object : Action(10) {
        init {
            icon = ContextCompat.getDrawable(context, R.drawable.play_list)
        }
    }


    private val replayAction: Action = object : Action(20) {
        init {
            icon = ContextCompat.getDrawable(context, R.drawable.replay)
        }
    }

    private val settingsAction: Action = object : Action(30) {
        init {
            icon = ContextCompat.getDrawable(context, R.drawable.ic_settings)
        }
    }

    override fun onCreatePrimaryActions(primaryActionsAdapter: ArrayObjectAdapter) {
        // super.onCreatePrimaryActions() will create the play / pause action.
        super.onCreatePrimaryActions(primaryActionsAdapter)

        // Add the rewind and fast forward actions following the play / pause action.
        primaryActionsAdapter.apply {
            add(episodeListAction)
            add(settingsAction)
            add(replayAction)
        }
    }

    override fun onUpdateProgress() {
        super.onUpdateProgress()
        updateProgress()
    }

    override fun onActionClicked(action: Action) {
        // Primary actions are handled manually. The superclass handles default play/pause action.
        when (action) {
            replayAction -> playerAdapter.seekTo(0L)
            episodeListAction -> chooseEpisode()
            settingsAction -> onOpenSettings()
            is PlayPauseAction -> if (!onPlayPauseAction(action)) super.onActionClicked(action)
            else -> super.onActionClicked(action)
        }
    }

    override fun onKey(v: View?, keyCode: Int, keyEvent: KeyEvent): Boolean {

        if (keyEvent.keyCode == KeyEvent.KEYCODE_BACK) {
            if (keyEvent.action == KeyEvent.ACTION_DOWN) {
                return true
            }
            if (host.isControlsOverlayVisible) {
                host.hideControlsOverlay(false)
                return true
            }
            if (!playerAdapter.isPlaying) {
                backPressed = false
                activity.finish()
                return true
            }
            if (backPressed) {
                activity.finish()
                return true
            }
            backPressed = true
            Toast.makeText(context, R.string.tip_press_back_again, Toast.LENGTH_SHORT).show()
            lifeCycleScope.launch {
                delay(2000)
                backPressed = false
            }
            return true
        }
        if (keyEvent.keyCode == KeyEvent.KEYCODE_MENU && keyEvent.action == KeyEvent.ACTION_UP) {
            chooseEpisode()
            return true
        }
        // 控件隐藏时，自定义遥控行为
        if (!host.isControlsOverlayVisible) {
            // 左右键：快进/快退 ±SEEK_STEP_MILLIS
            if (keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
            ) {
                if (keyEvent.action == KeyEvent.ACTION_UP) {
                    val delta = if (keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        -SEEK_STEP_MILLIS
                    } else {
                        SEEK_STEP_MILLIS
                    }
                    seekRelativeWithToast(delta)
                }
                return true
            }
            // 上下键：调节媒体音量（走系统，会自动弹出系统音量条）
            if (keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
            ) {
                if (keyEvent.action == KeyEvent.ACTION_DOWN) {
                    val direction = if (keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP)
                        AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                    audioManager?.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC, direction, 0
                    )
                }
                return true
            }
            // 数字键跳集：1..9 -> 第1..9集, 0 -> 第10集
            if (keyEvent.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 &&
                keyEvent.action == KeyEvent.ACTION_UP
            ) {
                val number = keyEvent.keyCode - KeyEvent.KEYCODE_0
                val target = if (number == 0) 10 else number
                if (onJumpEpisode(target)) {
                    return true
                }
            }
            // OK 键：单击 toggle 播放/暂停；长按打开设置面板
            if (keyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyEvent.keyCode == KeyEvent.KEYCODE_ENTER
            ) {
                if (keyEvent.action == KeyEvent.ACTION_DOWN) {
                    centerKeyDownCount++
                    return true
                }
                // ACTION_UP
                if (keyEvent.isLongPress || centerKeyDownCount > 1) {
                    centerKeyDownCount = 0
                    onOpenSettings()
                } else {
                    centerKeyDownCount = 0
                    if (playerAdapter.isPlaying) {
                        playerAdapter.pause()
                    } else {
                        playerAdapter.play()
                    }
                }
                return true
            }
            // 快进/快退实体键（部分遥控器）
            if (keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
                keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
            ) {
                if (keyEvent.action == KeyEvent.ACTION_UP) {
                    val delta = if (keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
                        SEEK_STEP_MILLIS else -SEEK_STEP_MILLIS
                    seekRelativeWithToast(delta)
                }
                return true
            }
        }
        return super.onKey(v, keyCode, keyEvent)
    }

    private fun seekRelativeWithToast(deltaMillis: Long) {
        val newPos = onSeekRelative(deltaMillis)
        if (newPos >= 0) {
            playerAdapter.seekTo(newPos)
            val tip = if (deltaMillis >= 0) R.string.seek_forward_10 else R.string.seek_back_10
            Toast.makeText(context, tip, Toast.LENGTH_SHORT).show()
        }
    }

    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    companion object {
        // Update the player UI fairly often. The frequency of updates affects several UI components
        // such as the smoothness of the progress bar and time stamp labels updating. This value can
        // be tweaked for better performance.
        // 单次左右键快进/快退步长（毫秒）
        private const val SEEK_STEP_MILLIS = 10_000L
    }
}
