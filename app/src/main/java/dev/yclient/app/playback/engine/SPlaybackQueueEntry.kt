package dev.yclient.app.playback.engine

/** Позиция трека в медиаконтроллере, включая очередь с перемешиванием. */
data class SPlaybackQueueEntry(val index: Int, val track: NowPlayingTrack)
