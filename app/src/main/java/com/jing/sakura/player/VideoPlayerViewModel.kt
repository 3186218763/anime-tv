package com.jing.sakura.player

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jing.sakura.data.AnimePlayListEpisode
import com.jing.sakura.data.Resource
import com.jing.sakura.repo.WebPageRepository
import com.jing.sakura.room.VideoHistoryDao
import com.jing.sakura.room.VideoHistoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.regex.Pattern


class VideoPlayerViewModel(
    val anime: NavigateToPlayerArg,
    private val repository: WebPageRepository,
    private val videoHistoryDao: VideoHistoryDao,
    private val playerPrefs: PlayerPreferences = PlayerPreferences()
) : ViewModel() {

    private val TAG = VideoPlayerViewModel::class.java.simpleName

    private var _playList = emptyList<AnimePlayListEpisode>()

    private var _saveHistoryJob: Job? = null

    @Volatile
    private var currentPlayPosition: Long = 0L

    @Volatile
    private var videoDuration: Long = 0L

    val playList: List<AnimePlayListEpisode>
        get() = _playList

    private val _playIndex = MutableStateFlow(-1)
    val playIndex: Int
        get() = _playIndex.value

    private val _playerSubTitle = MutableStateFlow("")

    val playerSubTitle: MutableStateFlow<String>
        get() = _playerSubTitle

    private val _videoUrl = MutableStateFlow<Resource<EpisodeUrlAndHistory>>(Resource.Loading)
    val videoUrl: StateFlow<Resource<EpisodeUrlAndHistory>>
        get() = _videoUrl

    /** 当前播放倍速，默认从持久化偏好恢复。 */
    private val _playbackSpeed = MutableStateFlow(playerPrefs.speed)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    /** 当前画面比例模式，默认从持久化偏好恢复。 */
    private val _aspectRatio = MutableStateFlow(playerPrefs.aspectRatio)
    val aspectRatio: StateFlow<AspectRatioMode> = _aspectRatio.asStateFlow()

    @Volatile
    private var playingEpisode: AnimePlayListEpisode? = null

    private var loadVideoJob: Pair<AnimePlayListEpisode, Job>? = null


    init {
        viewModelScope.launch {
            _playIndex.collectLatest { index ->
                if (index >= 0) {
                    val episode = _playList[index]
                    _playerSubTitle.emit(episode.episode)
                    fetchVideoUrl(episode)
                }
            }
        }
        init()
    }

    fun changePlayingEpisode(episode: AnimePlayListEpisode) {
        this.playingEpisode = episode
    }

    fun init() {
        viewModelScope.launch {
            this@VideoPlayerViewModel._playList = anime.playlist
            _playIndex.emit(anime.playIndex)
        }
    }

    private fun fetchVideoUrl(episode: AnimePlayListEpisode) {
        val job = loadVideoJob
        if (job != null && job.first == episode) {
            return
        }
        job?.second?.cancel()
        loadVideoJob = episode to viewModelScope.launch(Dispatchers.IO) {
            try {
                _videoUrl.emit(Resource.Loading)
                val resp = repository.fetchVideoUrl(
                    episode.episodeId,
                    animeId = anime.animeId,
                    sourceId = anime.sourceId
                )
                val history = videoHistoryDao.queryHistoryByEpisodeId(
                    animeId = anime.animeId,
                    episodeId = episode.episodeId,
                    sourceId = anime.sourceId
                )
                when (resp) {
                    is Resource.Error -> _videoUrl.emit(Resource.Error(resp.message))
                    is Resource.Success -> _videoUrl.emit(
                        Resource.Success(
                            EpisodeUrlAndHistory(
                                videoUrl = resp.data.url,
                                videoDuration = history?.videoDuration ?: 0L,
                                lastPlayPosition = history?.lastPlayTime ?: 0L,
                                headers = resp.data.headers,
                                episode = episode
                            )
                        )
                    )

                    else -> {}
                }
            } catch (e: Exception) {
                if (e is CancellationException) {
                    throw e
                }
                Log.e(TAG, "fetchVideoUrl: ${e.message}", e)
                _videoUrl.emit(Resource.Error(e.message ?: ""))
            } finally {
                loadVideoJob = null
            }
        }
    }

    fun playEpisodeOfIndex(index: Int) {
        viewModelScope.launch {
            _playIndex.emit(index)
        }
    }

    fun startSaveHistory() {
        stopSaveHistory()
        _saveHistoryJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                playingEpisode?.let { ep ->
                    val history = VideoHistoryEntity(
                        animeId = anime.animeId,
                        animeName = anime.animeName,
                        episodeId = ep.episodeId,
                        lastEpisodeName = ep.episode,
                        updateTime = System.currentTimeMillis(),
                        lastPlayTime = currentPlayPosition,
                        coverUrl = anime.coverUrl,
                        videoDuration = videoDuration,
                        sourceId = anime.sourceId
                    )
                    videoHistoryDao.saveHistory(history)
                    delay(5000L)
                } ?: delay(2000L)
            }
        }
    }

    fun stopSaveHistory() {
        _saveHistoryJob?.cancel()
        _saveHistoryJob = null
    }

    fun playNextEpisodeIfExists() {
        val nextIndex = findNextEpisodeIndex()
        if (nextIndex == null || _videoUrl.value !is Resource.Success) return
        playEpisodeOfIndex(nextIndex)
    }

    private fun findNextEpisodeIndex(): Int? {
        if (_playList.size < 2) {
            return null
        }
        val idx = _playIndex.value
        if (idx < 0) {
            return null
        }
        val episode = _playList[idx]
        val num = extractNumberFromText(episode.episode)
        if (num != null) {
            if (idx + 1 < _playList.size) {
                val nextNum = extractNumberFromText(_playList[idx + 1].episode)
                if (nextNum != null && nextNum > num) {
                    return idx + 1
                }
            }
            if (idx > 0) {
                val prevNum = extractNumberFromText(_playList[idx - 1].episode)
                if (prevNum != null && prevNum > num) {
                    return idx - 1
                }
            }
        }
        return null
    }

    private fun extractNumberFromText(text: String): Int? {
        return Pattern.compile("\\d+").matcher(text)
            .takeIf { it.find() }
            ?.run {
                group().toInt()
            }
    }

    fun onPlayPositionChange(currentPosition: Long, duration: Long) {
        this.currentPlayPosition = currentPosition
        this.videoDuration = duration
    }

    fun retryLoadEpisode() {
        fetchVideoUrl(playList[_playIndex.value])
    }

    /**
     * 相对当前播放位置快进/快退（毫秒），返回应跳转到的绝对位置；超出 [0, duration] 范围会被裁剪。
     */
    fun seekRelative(deltaMillis: Long): Long {
        val duration = if (videoDuration > 0) videoDuration else 0L
        var target = currentPlayPosition + deltaMillis
        if (target < 0) target = 0L
        if (duration > 0 && target > duration) target = duration
        return target
    }

    /**
     * 按数字键跳集（1-based，1..playList.size）。返回是否成功。
     */
    fun jumpEpisode(oneBasedIndex: Int): Boolean {
        val target = oneBasedIndex - 1
        if (target < 0 || target >= _playList.size) return false
        if (target == _playIndex.value) return true
        playEpisodeOfIndex(target)
        return true
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        playerPrefs.speed = speed
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _aspectRatio.value = mode
        playerPrefs.aspectRatio = mode
    }
}

/**
 * 播放器偏好（倍速 / 比例）的全局持久化。轻量封装，避免引入 DataStore 依赖。
 *
 * 使用静态持有 Application SharedPreferences，由 Koin 注入时填充 [prefs]。
 */
class PlayerPreferences(
    private var prefs: android.content.SharedPreferences? = null
) {
    var speed: Float
        get() = prefs?.getFloat(KEY_SPEED, 1.0f) ?: 1.0f
        set(value) = prefs?.edit()?.putFloat(KEY_SPEED, value)?.apply() ?: Unit

    var aspectRatio: AspectRatioMode
        get() = AspectRatioMode.fromOrdinalSafe(
            prefs?.getInt(KEY_ASPECT, AspectRatioMode.DEFAULT.ordinal)
                ?: AspectRatioMode.DEFAULT.ordinal
        )
        set(value) = prefs?.edit()?.putInt(KEY_ASPECT, value.ordinal)?.apply() ?: Unit

    fun attach(prefs: android.content.SharedPreferences) {
        this.prefs = prefs
    }

    companion object {
        private const val KEY_SPEED = "player_speed"
        private const val KEY_ASPECT = "player_aspect"
        const val PREFS_NAME = "player_preferences"
    }
}