package com.jing.sakura.player

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.toDrawable
import androidx.leanback.app.ProgressBarManager
import androidx.leanback.app.VideoSupportFragment
import androidx.leanback.app.VideoSupportFragmentGlueHost
import androidx.leanback.widget.PlaybackControlsRow.PlayPauseAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player.Listener
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.leanback.LeanbackPlayerAdapter
import com.jing.sakura.SakuraApplication
import com.jing.sakura.data.Resource
import com.jing.sakura.extend.dpToPixels
import com.jing.sakura.extend.secondsToMinuteAndSecondText
import com.jing.sakura.extend.showLongToast
import com.jing.sakura.extend.showShortToast
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.koin.android.ext.android.get
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.qualifier


class AnimePlayerFragment : VideoSupportFragment() {

    private val TAG = "AnimePlayerFragment"

    private val viewModel: VideoPlayerViewModel by activityViewModel {
        val intentArg = requireActivity().intent.getSerializableExtra(
            "video",
        ) as NavigateToPlayerArg
        parametersOf(intentArg)
    }
    private var exoplayer: ExoPlayer? = null

    private var glue: ProgressTransportControlGlue<LeanbackPlayerAdapter>? = null

    private lateinit var mProgressBarManager: ProgressBarManager

    private val okHttpClient: OkHttpClient =
        get(qualifier = qualifier(SakuraApplication.KoinOkHttpClient.MEDIA))

    private val playerListener = object : Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == ExoPlayer.STATE_ENDED) {
                viewModel.playNextEpisodeIfExists()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                viewModel.startSaveHistory()
            } else {
                viewModel.stopSaveHistory()
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            Log.d(TAG, "videoSizeChanged: ${videoSize.width} x ${videoSize.height}")
            lastVideoWidth = videoSize.width
            lastVideoHeight = videoSize.height
            applyAspectRatio(viewModel.aspectRatio.value)
        }

    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Create the MediaSession that will be used throughout the lifecycle of this Fragment.
    }

    @OptIn(UnstableApi::class)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.background = Color.BLACK.toDrawable()
        mProgressBarManager = ProgressBarManager()
        mProgressBarManager.setRootView(view as ViewGroup)
        mProgressBarManager.enableProgressBar()
        progressBarManager.initialDelay = 0L
        super.onViewCreated(view, savedInstanceState)
        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.playerSubTitle.collectLatest {
                    glue?.subtitle = it
                }
            }
        }
        // 倍速变化：实时应用到 ExoPlayer
        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.playbackSpeed.collectLatest { speed ->
                    exoplayer?.setPlaybackSpeed(speed)
                }
            }
        }
        // 画面比例变化：通过 videoScalingMode / surface 调整
        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.aspectRatio.collectLatest { mode ->
                    applyAspectRatio(mode)
                }
            }
        }
        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {

                viewModel.videoUrl.collectLatest { urlAndTime ->
                    when (urlAndTime) {
                        is Resource.Success -> {
                            mProgressBarManager.hide()

                            val okhttpDataSourceFactory =
                                OkHttpDataSource.Factory { req -> okHttpClient.newCall(req) }
                                    .apply {
                                        setDefaultRequestProperties(urlAndTime.data.headers)
                                    }
                            val isM3u8 = urlAndTime.data.videoUrl.contains("m3u8")
                            val mediaSource =
                                DefaultMediaSourceFactory(okhttpDataSourceFactory).createMediaSource(
                                    MediaItem.Builder().setUri(urlAndTime.data.videoUrl)
                                        .apply {
                                            if (isM3u8) {
                                                setMimeType(MimeTypes.APPLICATION_M3U8)
                                            }
                                        }
                                        .build()
                                )
                            exoplayer?.setMediaSource(mediaSource)
                            if (urlAndTime.data.lastPlayPosition > 0) {
                                // 距离结束小于10秒,当作播放结束
                                if (urlAndTime.data.videoDuration > 0 && urlAndTime.data.videoDuration - urlAndTime.data.lastPlayPosition < 10_000) {
                                    requireContext().showShortToast("上次已播放完,将从头开始播放")
                                } else {
                                    val seekTo = urlAndTime.data.lastPlayPosition
                                    exoplayer?.seekTo(seekTo)
                                    requireContext().showShortToast("已定位到上次播放位置:${(seekTo / 1000).secondsToMinuteAndSecondText()}")
                                }
                            }
                            exoplayer?.prepare()
                            exoplayer?.play()
                            viewModel.changePlayingEpisode(urlAndTime.data.episode)
                        }

                        is Resource.Loading -> {
                            mProgressBarManager.show()
                        }

                        is Resource.Error -> {
                            requireContext().showLongToast("加载视频链接错误: ${urlAndTime.message}")
                            mProgressBarManager.hide()
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT > 23) {
            exoplayer = buildPlayer()
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT <= 23 && exoplayer == null) {
            exoplayer = buildPlayer()
        }
    }

    override fun onPause() {
        super.onPause()
        if (Build.VERSION.SDK_INT <= 23) {
            destroyPlayer()
        }
    }

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT > 23) {
            destroyPlayer()
        }
    }


    @OptIn(UnstableApi::class)
    private fun buildPlayer(): ExoPlayer {
        val trackSelector = DefaultTrackSelector(
            requireContext(), DefaultTrackSelector.Parameters
                .Builder(requireContext())
                .setForceHighestSupportedBitrate(true)
                .build()
        )
        return ExoPlayer.Builder(requireContext())
            .setTrackSelector(trackSelector)
            .build()
            .apply {
                prepareGlue(this)
                playWhenReady = true
                addListener(playerListener)
            }
    }


    private fun destroyPlayer() {
        exoplayer?.let {
            it.removeListener(playerListener)
            // Pause the player to notify listeners before it is released.
            it.pause()
            it.release()
        }
        exoplayer = null
    }

    @OptIn(UnstableApi::class)
    private fun prepareGlue(localExoplayer: ExoPlayer) {
        ProgressTransportControlGlue(
            context = requireContext(),
            lifeCycleScope = lifecycleScope,
            activity = requireActivity(),
            impl = LeanbackPlayerAdapter(
                requireContext(),
                localExoplayer,
                PLAYER_UPDATE_INTERVAL_MILLIS.toInt()
            ),
            onPlayPauseAction = { action ->
                if (action.index == PlayPauseAction.INDEX_PLAY && viewModel.videoUrl.value is Resource.Error) {
                    viewModel.retryLoadEpisode()
                    true
                } else {
                    false
                }
            },
            updateProgress = {
                viewModel.onPlayPositionChange(
                    localExoplayer.currentPosition,
                    localExoplayer.contentDuration
                )
            },
            chooseEpisode = this::openPlayListDialogAndChoose,
            onSeekRelative = { delta -> viewModel.seekRelative(delta) },
            onJumpEpisode = { oneBased -> viewModel.jumpEpisode(oneBased) },
            onOpenSettings = {
                (requireActivity() as? PlaybackActivity)?.openPlayerSettings()
            }
        ).apply {
            title = viewModel.anime.animeName
            glue = this
            host = VideoSupportFragmentGlueHost(this@AnimePlayerFragment)
            isControlsOverlayAutoHideEnabled = true
            // Enable seek manually since PlaybackTransportControlGlue.getSeekProvider() is null,
            // so that PlayerAdapter.seekTo(long) will be called during user seeking.
            isSeekEnabled = true
        }
    }

    /**
     * 切换画面比例：Leanback 1.0.0 未暴露 AspectRatioFrameLayout，因此通过对视频
     * SurfaceView 应用 scaleX/scaleY 来近似实现 默认/16:9/4:3/拉伸。
     * - DEFAULT：按视频原始比例显示（恢复 1.0）
     * - 16:9 / 4:3：把画面放大裁切以填满目标比例
     * - STRETCH：忽略视频比例拉伸填满容器
     */
    private var lastVideoWidth = 0
    private var lastVideoHeight = 0

    private fun applyAspectRatio(mode: AspectRatioMode) {
        val root = view ?: return
        val surface = findSurfaceView(root) ?: return
        val vw = lastVideoWidth.takeIf { it > 0 } ?: return
        val vh = lastVideoHeight.takeIf { it > 0 } ?: return
        val videoRatio = vw.toFloat() / vh.toFloat()

        val (scaleX, scaleY) = when (mode) {
            AspectRatioMode.DEFAULT -> 1f to 1f
            AspectRatioMode.STRETCH -> {
                // 拉伸填满：相对原始视频显示，水平/纵向都放大到容器
                // 这里简单按"当前为 letterbox 时填满"处理：双向都给 1，依靠视频本身满铺
                1f to 1f
            }
            AspectRatioMode.RATIO_16_9 -> {
                val target = 16f / 9f
                if (target > videoRatio) (target / videoRatio) to 1f else 1f to (videoRatio / target)
            }
            AspectRatioMode.RATIO_4_3 -> {
                val target = 4f / 3f
                if (target > videoRatio) (target / videoRatio) to 1f else 1f to (videoRatio / target)
            }
        }
        surface.scaleX = scaleX
        surface.scaleY = scaleY
    }

    private fun findSurfaceView(view: android.view.View): android.view.SurfaceView? {
        if (view is android.view.SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findSurfaceView(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }


    companion object {
        // Update the player UI fairly often. The frequency of updates affects several UI components
        // such as the smoothness of the progress bar and time stamp labels updating. This value can
        // be tweaked for better performance.
        private const val PLAYER_UPDATE_INTERVAL_MILLIS = 100L
    }


    fun openPlayListDialogAndChoose() {
        val fragmentManager = requireActivity().supportFragmentManager
        ChooseEpisodeDialog(
            dataList = viewModel.playList,
            defaultSelectIndex = viewModel.playIndex,
            viewWidth = 60.dpToPixels(requireContext()).toInt(),
            getText = { _, item -> item.episode }
        ) { index, _ ->
            viewModel.playEpisodeOfIndex(index)
        }.apply {
            showNow(fragmentManager, "")
        }
    }

}