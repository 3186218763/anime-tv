package com.jing.sakura.player

/**
 * 播放器画面比例选项。
 *
 * [resolution] 仅为占位：真正的比例切换由 [AnimePlayerFragment] 监听该状态后，
 * 调整 ExoPlayer 的 videoScalingMode / surface 容器实现。
 */
enum class AspectRatioMode(val label: String) {
    DEFAULT("默认"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    STRETCH("拉伸");

    companion object {
        /** SharedPreferences 中存储的序号。 */
        fun fromOrdinalSafe(ordinal: Int): AspectRatioMode =
            entries.getOrElse(ordinal) { DEFAULT }
    }
}
