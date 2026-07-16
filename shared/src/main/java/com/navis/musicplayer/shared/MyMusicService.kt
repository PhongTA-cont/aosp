package com.navis.musicplayer.shared

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.support.v4.media.MediaBrowserCompat.MediaItem
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.media.MediaBrowserServiceCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MyMusicService : MediaBrowserServiceCompat() {

    private lateinit var session: MediaSessionCompat
    private lateinit var repository: LocalMusicRepository
    private lateinit var audioManager: AudioManager
    private lateinit var audioFocusRequest: AudioFocusRequest

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scanExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var tracks: List<Track> = emptyList()

    private var player: MediaPlayer? = null
    private var currentIndex = -1
    private var currentOnlineIndex = -1
    private var currentTrack: Track? = null
    private var activeSource = PlaybackSource.OFFLINE
    private var onlineQueue: List<OnlineQueueItem> = emptyList()
    private var prepared = false

    private val sessionCallback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            playCurrentOrFirst()
        }

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            if (mediaId == null) return
            val index = tracks.indexOfFirst { it.id == mediaId }
            if (index >= 0) {
                playIndex(index)
            } else {
                refreshTracks(notifyBrowsers = false) {
                    tracks.indexOfFirst { it.id == mediaId }
                        .takeIf { it >= 0 }
                        ?.let(::playIndex)
                        ?: setErrorState("Track not found")
                }
            }
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            val text = query.orEmpty().trim()
            val index = if (text.isBlank()) {
                tracks.indices.firstOrNull() ?: -1
            } else {
                tracks.indexOfFirst { it.title.contains(text, ignoreCase = true) }
            }
            if (index >= 0) playIndex(index) else setErrorState("No matching track found")
        }

        override fun onSkipToQueueItem(queueId: Long) {
            queueId.toInt().takeIf { it in tracks.indices }?.let(::playIndex)
        }

        override fun onSeekTo(position: Long) {
            val activePlayer = player ?: return
            if (!prepared) return
            val safePosition = position.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            activePlayer.seekTo(safePosition)
            setPlaybackState(currentPlaybackState(), safePosition.toLong())
        }

        override fun onPause() {
            pausePlayback()
        }

        override fun onStop() {
            stopPlayback()
        }

        override fun onSkipToNext() {
            if (activeSource == PlaybackSource.ONLINE && onlineQueue.isNotEmpty()) {
                val next = if (currentOnlineIndex in onlineQueue.indices) {
                    (currentOnlineIndex + 1) % onlineQueue.size
                } else {
                    0
                }
                playOnlineQueueIndex(next)
                return
            }

            if (tracks.isEmpty()) return
            val next = if (currentIndex in tracks.indices) {
                (currentIndex + 1) % tracks.size
            } else {
                0
            }
            playIndex(next)
        }

        override fun onSkipToPrevious() {
            if (activeSource == PlaybackSource.ONLINE && onlineQueue.isNotEmpty()) {
                val previous = if (currentOnlineIndex in onlineQueue.indices) {
                    (currentOnlineIndex - 1 + onlineQueue.size) % onlineQueue.size
                } else {
                    0
                }
                playOnlineQueueIndex(previous)
                return
            }

            if (tracks.isEmpty()) return
            val previous = if (currentIndex in tracks.indices) {
                (currentIndex - 1 + tracks.size) % tracks.size
            } else {
                0
            }
            playIndex(previous)
        }

        override fun onCustomAction(action: String?, extras: Bundle?) {
            when (action) {
                ACTION_SCAN -> refreshTracks(notifyBrowsers = true)
                ACTION_PLAY_ONLINE -> {
                    updateOnlineQueue(extras)
                    val url = extras?.getString(EXTRA_URL).orEmpty().trim()
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        playOnlineRequest(
                            url = url,
                            requestedTitle = extras?.getString(EXTRA_TITLE).orEmpty(),
                            requestedArtist = extras?.getString(EXTRA_ARTIST).orEmpty(),
                            onlineIndex = extras?.getInt(EXTRA_ONLINE_INDEX, -1) ?: -1
                        )
                    } else {
                        setErrorState("Invalid online audio URL")
                    }
                }
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> player?.setVolume(1f, 1f)
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pausePlayback()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> player?.setVolume(0.2f, 0.2f)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = LocalMusicRepository(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(MUSIC_AUDIO_ATTRIBUTES)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()

        createNotificationChannel()

        session = MediaSessionCompat(this, "NavisMusicPlayer").apply {
            setCallback(sessionCallback)
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            isActive = true
        }
        sessionToken = session.sessionToken
        setPlaybackState(PlaybackStateCompat.STATE_STOPPED, 0L)

        Log.i(TAG, "MediaBrowserService created")
        refreshTracks(notifyBrowsers = true)
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot {
        Log.i(TAG, "Browser connected: $clientPackageName uid=$clientUid")
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        if (parentId != ROOT_ID) {
            result.sendResult(mutableListOf())
            return
        }

        result.detach()
        refreshTracks(notifyBrowsers = false) {
            result.sendResult(tracks.map(::toMediaItem).toMutableList())
        }
    }

    override fun onDestroy() {
        scanExecutor.shutdownNow()
        releasePlayer()
        abandonAudioFocus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        session.isActive = false
        session.release()
        Log.i(TAG, "MediaBrowserService destroyed")
        super.onDestroy()
    }

    private fun refreshTracks(
        notifyBrowsers: Boolean,
        afterRefresh: (() -> Unit)? = null
    ) {
        if (scanExecutor.isShutdown) return
        scanExecutor.execute {
            val scannedTracks = repository.scanTracks()
            mainHandler.post {
                tracks = scannedTracks
                updateQueue()
                if (notifyBrowsers) notifyChildrenChanged(ROOT_ID)
                afterRefresh?.invoke()
            }
        }
    }

    private fun updateQueue() {
        session.setQueue(
            tracks.mapIndexed { index, track ->
                MediaSessionCompat.QueueItem(toDescription(track), index.toLong())
            }
        )
        session.setQueueTitle("Navis local music")
    }

    private fun toMediaItem(track: Track): MediaItem {
        return MediaItem(toDescription(track), MediaItem.FLAG_PLAYABLE)
    }

    private fun toDescription(track: Track): MediaDescriptionCompat {
        val uri = if (isOnlinePath(track.path)) Uri.parse(track.path) else Uri.fromFile(File(track.path))
        return MediaDescriptionCompat.Builder()
            .setMediaId(track.id)
            .setTitle(track.title)
            .setSubtitle(visibleSubtitleFor(track))
            .setDescription(visibleSubtitleFor(track))
            .setMediaUri(uri)
            .setExtras(Bundle().apply {
                putString(EXTRA_PATH, track.path)
                putLong(EXTRA_DURATION, track.durationMs)
            })
            .build()
    }

    private fun playCurrentOrFirst() {
        val activePlayer = player
        if (activePlayer != null && prepared) {
            if (requestAudioFocus()) {
                activePlayer.start()
                setPlaybackState(
                    PlaybackStateCompat.STATE_PLAYING,
                    activePlayer.currentPosition.toLong()
                )
                showPlaybackNotification()
            }
            return
        }

        if (tracks.isNotEmpty()) {
            playIndex(if (currentIndex in tracks.indices) currentIndex else 0)
        } else {
            refreshTracks(notifyBrowsers = true) {
                if (tracks.isNotEmpty()) playIndex(0)
                else setErrorState("No local music found or audio permission is missing")
            }
        }
    }

    private fun playOnlineRequest(
        url: String,
        requestedTitle: String,
        requestedArtist: String,
        onlineIndex: Int = currentOnlineIndex
    ) {
        val loadingTitle = requestedTitle.ifBlank { titleFromUrl(url) }
        currentOnlineIndex = onlineIndex
        updateMetadata(
            Track(
                id = "online-loading:" + Uri.encode(url),
                title = loadingTitle,
                path = requestedArtist.ifBlank { "Online preview" },
                durationMs = 0L
            )
        )
        setPlaybackState(PlaybackStateCompat.STATE_BUFFERING, 0L)

        if (!url.contains("api.deezer.com", ignoreCase = true)) {
            playOnline(
                url = url,
                title = loadingTitle,
                artist = requestedArtist.ifBlank { "Online" },
                onlineIndex = onlineIndex
            )
            return
        }

        if (scanExecutor.isShutdown) return
        scanExecutor.execute {
            val result = runCatching { fetchDeezerPreview(url, loadingTitle, requestedArtist) }
                .onFailure { Log.e(TAG, "Cannot fetch Deezer preview: $url", it) }
                .getOrNull()

            mainHandler.post {
                if (result?.previewUrl.isNullOrBlank()) {
                    setErrorState("Cannot get Deezer preview, falling back to offline")
                    playCurrentOrFirst()
                } else {
                    playOnline(
                        url = result!!.previewUrl,
                        title = result.title,
                        artist = result.artist,
                        onlineIndex = onlineIndex
                    )
                }
            }
        }
    }

    private fun playOnline(
        url: String,
        title: String = titleFromUrl(url),
        artist: String = "Online",
        onlineIndex: Int = currentOnlineIndex
    ) {
        val onlineTrack = Track(
            id = "online:" + Uri.encode(url),
            title = if (artist.isBlank()) title else "$title • $artist",
            path = url,
            durationMs = 0L
        )
        playTrack(
            track = onlineTrack,
            index = -1,
            source = PlaybackSource.ONLINE,
            onlineIndex = onlineIndex
        )
    }

    private fun playIndex(index: Int) {
        val track = tracks.getOrNull(index) ?: return
        playTrack(track, index, PlaybackSource.OFFLINE, onlineIndex = -1)
    }

    private fun playTrack(
        track: Track,
        index: Int,
        source: PlaybackSource,
        onlineIndex: Int
    ) {
        if (!requestAudioFocus()) {
            setErrorState("Audio focus request was denied")
            return
        }

        releasePlayer()
        activeSource = source
        currentIndex = index
        currentOnlineIndex = onlineIndex
        currentTrack = track
        prepared = false
        updateMetadata(track)
        setPlaybackState(PlaybackStateCompat.STATE_BUFFERING, 0L)

        val newPlayer = MediaPlayer()
        player = newPlayer
        try {
            newPlayer.setAudioAttributes(MUSIC_AUDIO_ATTRIBUTES)
            newPlayer.setDataSource(track.path)
            newPlayer.setOnPreparedListener { preparedPlayer ->
                if (player !== preparedPlayer) return@setOnPreparedListener
                prepared = true
                updateMetadata(track, preparedPlayer.duration.toLong())
                preparedPlayer.start()
                setPlaybackState(PlaybackStateCompat.STATE_PLAYING, 0L)
                showPlaybackNotification()
                Log.i(TAG, "Playing ${track.path}")
            }
            newPlayer.setOnCompletionListener {
                if (activeSource == PlaybackSource.ONLINE && onlineQueue.isNotEmpty()) {
                    sessionCallback.onSkipToNext()
                } else if (currentIndex !in tracks.indices || tracks.isEmpty()) {
                    stopPlayback()
                } else {
                    sessionCallback.onSkipToNext()
                }
            }
            newPlayer.setOnErrorListener { failedPlayer, what, extra ->
                if (player === failedPlayer) {
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra path=${track.path}")
                    releasePlayer()
                    abandonAudioFocus()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    setErrorState("Cannot play ${track.title}")
                }
                true
            }
            newPlayer.prepareAsync()
        } catch (error: Exception) {
            Log.e(TAG, "Cannot prepare ${track.path}", error)
            releasePlayer()
            abandonAudioFocus()
            setErrorState("Cannot open ${track.title}")
        }
    }

    private fun pausePlayback() {
        val activePlayer = player ?: return
        if (!prepared || !activePlayer.isPlaying) return
        activePlayer.pause()
        setPlaybackState(
            PlaybackStateCompat.STATE_PAUSED,
            activePlayer.currentPosition.toLong()
        )
        showPlaybackNotification()
    }

    private fun stopPlayback() {
        val position = player?.takeIf { prepared }?.currentPosition?.toLong() ?: 0L
        releasePlayer()
        abandonAudioFocus()
        setPlaybackState(PlaybackStateCompat.STATE_STOPPED, position)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun releasePlayer() {
        prepared = false
        player?.runCatching {
            reset()
            release()
        }
        player = null
    }

    private fun requestAudioFocus(): Boolean {
        return audioManager.requestAudioFocus(audioFocusRequest) ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
    }

    private fun currentPlaybackState(): Int {
        val activePlayer = player
        return when {
            activePlayer == null -> PlaybackStateCompat.STATE_STOPPED
            !prepared -> PlaybackStateCompat.STATE_BUFFERING
            activePlayer.isPlaying -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
    }

    private fun updateMetadata(track: Track, playerDuration: Long = track.durationMs) {
        val mediaUri = if (isOnlinePath(track.path)) track.path else Uri.fromFile(File(track.path)).toString()
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, track.id)
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, track.title)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, visibleSubtitleFor(track))
                .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_URI, mediaUri)
                .putLong(
                    MediaMetadataCompat.METADATA_KEY_DURATION,
                    playerDuration.coerceAtLeast(0L)
                )
                .build()
        )
    }

    private fun setPlaybackState(state: Int, position: Long, errorMessage: String? = null) {
        val builder = PlaybackStateCompat.Builder()
            .setActions(PLAYBACK_ACTIONS)
            .addCustomAction(ACTION_SCAN, "Scan local music", android.R.drawable.ic_menu_search)
            .setState(
                state,
                position.coerceAtLeast(0L),
                if (state == PlaybackStateCompat.STATE_PLAYING) 1f else 0f
            )
            .setActiveQueueItemId(currentIndex.toLong())

        if (errorMessage != null) {
            builder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_APP_ERROR, errorMessage)
        }
        session.setPlaybackState(builder.build())
    }

    private fun setErrorState(message: String) {
        Log.w(TAG, message)
        setPlaybackState(PlaybackStateCompat.STATE_ERROR, 0L, message)
    }

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Music playback",
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    private fun showPlaybackNotification() {
        val track = currentTrack ?: tracks.getOrNull(currentIndex) ?: return
        val isPlaying = player?.takeIf { prepared }?.isPlaying == true
        val contentIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val previousIntent = MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
        )
        val playPauseIntent = MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            if (isPlaying) PlaybackStateCompat.ACTION_PAUSE else PlaybackStateCompat.ACTION_PLAY
        )
        val nextIntent = MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT
        )

        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(track.title)
            .setContentText(visibleSubtitleFor(track))
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Previous", previousIntent)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                playPauseIntent
            )
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun playOnlineQueueIndex(index: Int) {
        val item = onlineQueue.getOrNull(index) ?: return
        currentOnlineIndex = index
        playOnlineRequest(
            url = item.apiUrl,
            requestedTitle = item.title,
            requestedArtist = item.artist,
            onlineIndex = index
        )
    }

    private fun updateOnlineQueue(extras: Bundle?) {
        val titles = extras?.getStringArrayList(EXTRA_ONLINE_TITLES).orEmpty()
        val artists = extras?.getStringArrayList(EXTRA_ONLINE_ARTISTS).orEmpty()
        val urls = extras?.getStringArrayList(EXTRA_ONLINE_URLS).orEmpty()
        val size = minOf(titles.size, artists.size, urls.size)
        if (size <= 0) return

        onlineQueue = (0 until size).map { index ->
            OnlineQueueItem(
                title = titles[index],
                artist = artists[index],
                apiUrl = urls[index]
            )
        }
        currentOnlineIndex = extras?.getInt(EXTRA_ONLINE_INDEX, -1) ?: -1
    }

    private fun visibleSubtitleFor(track: Track): String {
        return if (isOnlinePath(track.path)) "Online" else "Offline"
    }

    companion object {
        const val TAG = LocalMusicRepository.TAG
        const val ROOT_ID = "navis_local_music"
        const val ACTION_SCAN = "com.navis.musicplayer.action.SCAN"
        const val ACTION_PLAY_ONLINE = "com.navis.musicplayer.action.PLAY_ONLINE"
        const val EXTRA_PATH = "com.navis.musicplayer.extra.PATH"
        const val EXTRA_DURATION = "com.navis.musicplayer.extra.DURATION"
        const val EXTRA_URL = "com.navis.musicplayer.extra.URL"
        const val EXTRA_TITLE = "com.navis.musicplayer.extra.TITLE"
        const val EXTRA_ARTIST = "com.navis.musicplayer.extra.ARTIST"
        const val EXTRA_ONLINE_INDEX = "com.navis.musicplayer.extra.ONLINE_INDEX"
        const val EXTRA_ONLINE_TITLES = "com.navis.musicplayer.extra.ONLINE_TITLES"
        const val EXTRA_ONLINE_ARTISTS = "com.navis.musicplayer.extra.ONLINE_ARTISTS"
        const val EXTRA_ONLINE_URLS = "com.navis.musicplayer.extra.ONLINE_URLS"

        private const val NOTIFICATION_CHANNEL_ID = "navis_music_playback"
        private const val NOTIFICATION_ID = 1001

        private val MUSIC_AUDIO_ATTRIBUTES = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        private const val PLAYBACK_ACTIONS =
            PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_STOP or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or
                PlaybackStateCompat.ACTION_SKIP_TO_QUEUE_ITEM or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS

        private fun isOnlinePath(path: String): Boolean {
            return path.startsWith("http://") || path.startsWith("https://")
        }

        private fun titleFromUrl(url: String): String {
            return Uri.parse(url).lastPathSegment
                ?.substringBeforeLast('.')
                ?.ifBlank { null }
                ?: "Online stream"
        }
    }

    private data class DeezerPreview(
        val title: String,
        val artist: String,
        val previewUrl: String
    )

    private data class OnlineQueueItem(
        val title: String,
        val artist: String,
        val apiUrl: String
    )

    private enum class PlaybackSource {
        ONLINE,
        OFFLINE
    }

    private fun fetchDeezerPreview(
        apiUrl: String,
        fallbackTitle: String,
        fallbackArtist: String
    ): DeezerPreview {
        val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        return connection.use {
            val body = it.inputStream.bufferedReader().use { reader -> reader.readText() }
            val first = JSONObject(body).getJSONArray("data").getJSONObject(0)
            val title = first.optString("title").ifBlank { fallbackTitle }
            val artist = first.optJSONObject("artist")?.optString("name")
                ?.ifBlank { null }
                ?: fallbackArtist
            val preview = first.optString("preview")
            DeezerPreview(title = title, artist = artist, previewUrl = preview)
        }
    }

    private inline fun <T : HttpURLConnection, R> T.use(block: (T) -> R): R {
        return try {
            block(this)
        } finally {
            disconnect()
        }
    }
}
