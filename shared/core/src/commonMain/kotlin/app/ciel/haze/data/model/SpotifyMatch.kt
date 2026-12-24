package app.ciel.haze.data.model

const val SPOTIFY_PENDING_PREFIX = "sp:"

val Song.isMatchPending: Boolean get() = videoId.startsWith(SPOTIFY_PENDING_PREFIX)
