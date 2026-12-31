package com.exo.stream.playback

import androidx.media3.common.TrackSelectionParameters
import androidx.media3.exoplayer.ExoPlayer
import com.exo.stream.data.VideoQuality

/**
 * Applies video quality ceiling and Data Saver bandwidth limits cleanly to ExoPlayer.
 */
object VideoQualityManager {

    fun applyQuality(
        player: ExoPlayer?,
        quality: VideoQuality,
        dataSaverEnabled: Boolean
    ) {
        player ?: return
        val maxHeight = if (dataSaverEnabled) {
            minOf(quality.maxHeight, VideoQuality.Q_480P.maxHeight)
        } else {
            quality.maxHeight
        }
        val maxBitrate = if (dataSaverEnabled) {
            minOf(quality.maxBitrateBps, 650_000)
        } else {
            quality.maxBitrateBps
        }

        val paramsBuilder: TrackSelectionParameters.Builder = player.trackSelectionParameters.buildUpon()
        if (maxHeight == Int.MAX_VALUE && maxBitrate == Int.MAX_VALUE) {
            paramsBuilder.clearVideoSizeConstraints()
            paramsBuilder.setMaxVideoBitrate(Int.MAX_VALUE)
        } else {
            paramsBuilder.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
            paramsBuilder.setMaxVideoBitrate(maxBitrate)
        }
        player.trackSelectionParameters = paramsBuilder.build()
    }
}
