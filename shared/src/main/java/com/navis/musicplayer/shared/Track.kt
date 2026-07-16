package com.navis.musicplayer.shared

data class Track(
    val id: String,
    val title: String,
    val path: String,
    val durationMs: Long = 0L
)
