package com.jing.sakura.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.FragmentActivity
import com.jing.sakura.R
import com.jing.sakura.compose.theme.SakuraTheme
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf

class PlaybackActivity : FragmentActivity() {

    private var showSettings by mutableStateOf(false)

    private val viewModel: VideoPlayerViewModel by viewModel {
        val intentArg = intent.getSerializableExtra("video") as NavigateToPlayerArg
        parametersOf(intentArg)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_playback)

        // 在 content 之上叠加一层 ComposeView 用于承载播放设置浮层
        val content = findViewById<ViewGroup>(android.R.id.content)
        val overlay = ComposeView(this).apply {
            // 不拦截底层播放控件的触摸/焦点，仅在 visible 时显示
            isFocusable = false
            setContent {
                SakuraTheme {
                    SettingsOverlayHost(
                        visible = showSettings,
                        viewModel = viewModel,
                        onChooseEpisode = { openEpisodeDialogFromOverlay() },
                        onDismiss = { showSettings = false }
                    )
                }
            }
        }
        content.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /** 供 Fragment 的 Glue 调用：打开播放设置浮层。 */
    fun openPlayerSettings() {
        showSettings = true
        // 让设置浮层能获取焦点接收遥控事件
        window.decorView.post {
            (findViewById<ViewGroup>(android.R.id.content)
                .getChildAt(1) as? ComposeView)?.requestFocus()
        }
    }

    /** 供 Fragment 调用：关闭设置浮层（例如切集后）。 */
    fun closePlayerSettings() {
        showSettings = false
    }

    private fun openEpisodeDialogFromOverlay() {
        showSettings = false
        (supportFragmentManager.findFragmentById(R.id.playback_fragment_container)
            as? AnimePlayerFragment)?.openPlayListDialogAndChoose()
    }

    companion object {
        fun startActivity(context: Context, arg: NavigateToPlayerArg) {
            Intent(context, PlaybackActivity::class.java).apply {
                putExtra("video", arg)
                context.startActivity(this)
            }
        }
    }
}

@Composable
private fun SettingsOverlayHost(
    visible: Boolean,
    viewModel: VideoPlayerViewModel,
    onChooseEpisode: () -> Unit,
    onDismiss: () -> Unit
) {
    // 透明全屏载体；只在 visible 时显示浮层，不影响底层播放 Fragment
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        if (visible) {
            // 半透明遮罩聚焦注意力到设置面板
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.55f)
            ) {}
            PlayerSettingsOverlay(
                currentSpeed = viewModel.playbackSpeed.value,
                currentAspect = viewModel.aspectRatio.value,
                onSpeedChange = { viewModel.setPlaybackSpeed(it) },
                onAspectChange = { viewModel.setAspectRatio(it) },
                onChooseEpisode = onChooseEpisode,
                onDismiss = onDismiss
            )
        }
    }
}
