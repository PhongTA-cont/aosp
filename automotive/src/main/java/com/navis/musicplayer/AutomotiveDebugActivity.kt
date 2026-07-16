package com.navis.musicplayer

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.StringRes
import com.navis.musicplayer.shared.MyMusicService
import kotlin.math.max

class AutomotiveDebugActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var sectionTitleView: TextView
    private lateinit var trackListView: ListView
    private lateinit var onlineTabButton: Button
    private lateinit var offlineTabButton: Button
    private lateinit var playPauseButton: Button
    private lateinit var miniTitleView: TextView
    private lateinit var miniSubtitleView: TextView
    private lateinit var progressSeekBar: SeekBar
    private lateinit var currentTimeView: TextView
    private lateinit var durationTimeView: TextView
    private lateinit var browser: MediaBrowser

    private val mainHandler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var offlineTracks: List<MediaBrowser.MediaItem> = emptyList()
    private var mode = Mode.OFFLINE
    private var currentOnlineIndex = -1
    private var currentOfflineIndex = -1
    private var userSeeking = false

    private val progressTicker = object : Runnable {
        override fun run() {
            updateProgress()
            mainHandler.postDelayed(this, 1000)
        }
    }

    private val connectionCallback = object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            val connectedController = MediaController(
                this@AutomotiveDebugActivity,
                browser.sessionToken
            )
            controller = connectedController
            setMediaController(connectedController)
            connectedController.registerCallback(controllerCallback)
            updateStatus(connectedController.playbackState, connectedController.metadata)
            browser.subscribe(MyMusicService.ROOT_ID, subscriptionCallback)
            showOfflineFragment()
            scan()
            startProgressTicker()
        }

        override fun onConnectionSuspended() {
            statusView.setText(R.string.service_suspended)
            Log.w(TAG, "MediaBrowser connection suspended")
        }

        override fun onConnectionFailed() {
            statusView.setText(R.string.service_connection_failed)
            Log.w(TAG, "MediaBrowser connection failed")
        }
    }

    private val subscriptionCallback = object : MediaBrowser.SubscriptionCallback() {
        override fun onChildrenLoaded(
            parentId: String,
            children: MutableList<MediaBrowser.MediaItem>
        ) {
            offlineTracks = children
            if (mode == Mode.OFFLINE) renderOfflineList()
        }

        override fun onError(parentId: String) {
            statusView.text = getString(R.string.load_music_failed, parentId)
        }
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            updateStatus(state, controller?.metadata)
            updateProgress()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            updateStatus(controller?.playbackState, metadata)
            updateProgress()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        setContentView(createView())

        browser = MediaBrowser(
            this,
            ComponentName(this, MyMusicService::class.java),
            connectionCallback,
            null
        )
        requestAudioPermissionIfNeeded()
    }

    override fun onStart() {
        super.onStart()
        browser.connect()
        startProgressTicker()
    }

    override fun onStop() {
        stopProgressTicker()
        if (browser.isConnected) {
            browser.unsubscribe(MyMusicService.ROOT_ID, subscriptionCallback)
        }
        controller?.unregisterCallback(controllerCallback)
        controller = null
        browser.disconnect()
        super.onStop()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != AUDIO_PERMISSION_REQUEST) return

        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            scan()
        } else {
            statusView.setText(R.string.permission_denied)
        }
    }

    private fun createView(): LinearLayout {
        statusView = TextView(this).apply {
            setText(R.string.connecting)
            textSize = 16f
            setPadding(24, 8, 24, 8)
        }
        sectionTitleView = TextView(this).apply {
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(24, 12, 24, 8)
        }
        trackListView = ListView(this).apply {
            clipToPadding = false
            setPadding(0, 0, 0, 12)
            setOnItemClickListener { _, _, position, _ ->
                when (mode) {
                    Mode.OFFLINE -> playOfflineAt(position)
                    Mode.ONLINE -> playOnlineAt(position)
                }
            }
        }

        val header = TextView(this).apply {
            setText(R.string.app_name)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 35, 45))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 14, 24, 14)
        }

        onlineTabButton = weightedButton(R.string.online_tab) { showOnlineFragment() }
        offlineTabButton = weightedButton(R.string.offline_tab) { showOfflineFragment() }
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 10, 16, 4)
            addView(onlineTabButton)
            addView(offlineTabButton)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(245, 245, 245))
            addView(header)
            addView(tabs)
            addView(statusView)
            addView(sectionTitleView)
            addView(
                trackListView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )
            addView(createMiniPlayer())
        }
        root.setOnApplyWindowInsetsListener { view: View, insets ->
            view.setPadding(
                0,
                max(insets.systemWindowInsetTop, dp(12)),
                0,
                max(insets.systemWindowInsetBottom, dp(28))
            )
            insets
        }
        root.setPadding(0, dp(12), 0, dp(28))
        return root
    }

    private fun createMiniPlayer(): LinearLayout {
        val label = TextView(this).apply {
            setText(R.string.now_playing)
            setTextColor(Color.rgb(160, 230, 255))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(18, 10, 18, 0)
        }
        miniTitleView = TextView(this).apply {
            setText(R.string.mini_player_empty)
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine(true)
        }
        miniSubtitleView = TextView(this).apply {
            text = ""
            setTextColor(Color.LTGRAY)
            textSize = 13f
            setSingleLine(true)
        }
        progressSeekBar = SeekBar(this).apply {
            max = 0
            progress = 0
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    userSeeking = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    controller?.transportControls?.seekTo(seekBar.progress.toLong())
                    userSeeking = false
                }

                override fun onProgressChanged(
                    seekBar: SeekBar,
                    progress: Int,
                    fromUser: Boolean
                ) = Unit
            })
        }
        currentTimeView = TextView(this).apply {
            text = formatTime(0L)
            setTextColor(Color.LTGRAY)
        }
        durationTimeView = TextView(this).apply {
            text = formatTime(0L)
            setTextColor(Color.LTGRAY)
            gravity = Gravity.END
        }

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 10, 18, 4)
            addView(miniTitleView)
            addView(miniSubtitleView)
        }
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(18, 0, 18, 0)
            addView(currentTimeView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(durationTimeView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        playPauseButton = weightedButton(R.string.play) { playPause() }
        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 0, 12, 10)
            addView(weightedButton(R.string.previous) {
                playPreviousFromVisibleMode()
            })
            addView(playPauseButton)
            addView(weightedButton(R.string.next) {
                playNextFromVisibleMode()
            })
            addView(weightedButton(R.string.stop) {
                controller?.transportControls?.stop()
            })
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(28, 28, 36))
            addView(label)
            addView(textColumn)
            addView(progressSeekBar)
            addView(timeRow)
            addView(buttonRow)
        }
    }

    private fun showOnlineFragment() {
        mode = Mode.ONLINE
        updateTabs()
        sectionTitleView.setText(R.string.online_section_title)
        if (!hasWifi()) {
            trackListView.adapter = ArrayAdapter<String>(
                this,
                android.R.layout.simple_list_item_1,
                emptyList()
            )
            statusView.setText(R.string.need_wifi_for_online)
            Log.w(TAG, getString(R.string.need_wifi_for_online))
            return
        }

        val rows = ONLINE_SONGS.map { "${it.title}\n${it.artist} • Deezer preview" }
        trackListView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        statusView.text = resources.getQuantityString(
            R.plurals.online_tracks_found,
            ONLINE_SONGS.size,
            ONLINE_SONGS.size
        )
    }

    private fun showOfflineFragment() {
        mode = Mode.OFFLINE
        updateTabs()
        sectionTitleView.setText(R.string.offline_section_title)
        renderOfflineList()
        scan()
    }

    private fun renderOfflineList() {
        val rows = offlineTracks.map { item ->
            val title = item.description.title ?: getString(R.string.untitled_track)
            title.toString()
        }
        trackListView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        if (offlineTracks.isEmpty()) {
            statusView.setText(
                if (hasAudioPermission()) R.string.no_tracks_found
                else R.string.audio_permission_required
            )
        } else {
            statusView.text = resources.getQuantityString(
                R.plurals.tracks_found,
                offlineTracks.size,
                offlineTracks.size
            )
        }
    }

    private fun updateTabs() {
        onlineTabButton.isEnabled = mode != Mode.ONLINE
        offlineTabButton.isEnabled = mode != Mode.OFFLINE
        onlineTabButton.setBackgroundColor(if (mode == Mode.ONLINE) Color.rgb(70, 130, 180) else Color.LTGRAY)
        offlineTabButton.setBackgroundColor(if (mode == Mode.OFFLINE) Color.rgb(70, 130, 180) else Color.LTGRAY)
        onlineTabButton.setTextColor(if (mode == Mode.ONLINE) Color.WHITE else Color.BLACK)
        offlineTabButton.setTextColor(if (mode == Mode.OFFLINE) Color.WHITE else Color.BLACK)
    }

    private fun playOfflineAt(position: Int) {
        offlineTracks.getOrNull(position)?.let { item ->
            currentOfflineIndex = position
            updateMiniPlayer(
                title = item.description.title?.toString().orEmpty()
                    .ifBlank { getString(R.string.untitled_track) },
                subtitle = getString(R.string.state_loading) + " • " +
                    getString(R.string.offline_source),
                isPlaying = false
            )
            controller?.transportControls?.playFromMediaId(item.mediaId, null)
        }
    }

    private fun playOnlineAt(position: Int) {
        if (!hasWifi()) {
            statusView.setText(R.string.need_wifi_for_online)
            Log.w(TAG, getString(R.string.need_wifi_for_online))
            return
        }
        val song = ONLINE_SONGS.getOrNull(position) ?: return
        currentOnlineIndex = position
        updateMiniPlayer(
            title = song.title,
            subtitle = getString(R.string.state_loading) + " • " + song.artist,
            isPlaying = false
        )
        controller?.transportControls?.sendCustomAction(
            MyMusicService.ACTION_PLAY_ONLINE,
            Bundle().apply {
                putString(MyMusicService.EXTRA_URL, song.apiUrl)
                putString(MyMusicService.EXTRA_TITLE, song.title)
                putString(MyMusicService.EXTRA_ARTIST, song.artist)
                putInt(MyMusicService.EXTRA_ONLINE_INDEX, position)
                putStringArrayList(
                    MyMusicService.EXTRA_ONLINE_TITLES,
                    ArrayList(ONLINE_SONGS.map { it.title })
                )
                putStringArrayList(
                    MyMusicService.EXTRA_ONLINE_ARTISTS,
                    ArrayList(ONLINE_SONGS.map { it.artist })
                )
                putStringArrayList(
                    MyMusicService.EXTRA_ONLINE_URLS,
                    ArrayList(ONLINE_SONGS.map { it.apiUrl })
                )
            }
        )
        statusView.text = getString(R.string.playing_online_named, song.title)
    }

    private fun playPreviousFromVisibleMode() {
        when (mode) {
            Mode.ONLINE -> {
                if (!hasWifi()) {
                    statusView.setText(R.string.need_wifi_for_online)
                    Log.w(TAG, getString(R.string.need_wifi_for_online))
                    return
                }
                if (ONLINE_SONGS.isEmpty()) return
                val base = currentOnlineIndex.takeIf { it in ONLINE_SONGS.indices } ?: 0
                playOnlineAt((base - 1 + ONLINE_SONGS.size) % ONLINE_SONGS.size)
            }

            Mode.OFFLINE -> {
                if (offlineTracks.isEmpty()) return
                val base = currentOfflineIndex.takeIf { it in offlineTracks.indices } ?: 0
                playOfflineAt((base - 1 + offlineTracks.size) % offlineTracks.size)
            }
        }
    }

    private fun playNextFromVisibleMode() {
        when (mode) {
            Mode.ONLINE -> {
                if (!hasWifi()) {
                    statusView.setText(R.string.need_wifi_for_online)
                    Log.w(TAG, getString(R.string.need_wifi_for_online))
                    return
                }
                if (ONLINE_SONGS.isEmpty()) return
                val base = currentOnlineIndex.takeIf { it in ONLINE_SONGS.indices } ?: -1
                playOnlineAt((base + 1) % ONLINE_SONGS.size)
            }

            Mode.OFFLINE -> {
                if (offlineTracks.isEmpty()) return
                val base = currentOfflineIndex.takeIf { it in offlineTracks.indices } ?: -1
                playOfflineAt((base + 1) % offlineTracks.size)
            }
        }
    }

    private fun scan() {
        val activeController = controller
        if (!browser.isConnected || activeController == null) {
            statusView.setText(R.string.waiting_for_service)
            return
        }
        activeController.transportControls.sendCustomAction(MyMusicService.ACTION_SCAN, null)
        if (mode == Mode.OFFLINE) statusView.setText(R.string.scanning_music)
    }

    private fun playPause() {
        if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) {
            controller?.transportControls?.pause()
        } else {
            controller?.transportControls?.play()
        }
    }

    private fun updateStatus(
        state: PlaybackState?,
        metadata: MediaMetadata?
    ) {
        val stateText = when (state?.state) {
            PlaybackState.STATE_PLAYING -> getString(R.string.state_playing)
            PlaybackState.STATE_PAUSED -> getString(R.string.state_paused)
            PlaybackState.STATE_BUFFERING -> getString(R.string.state_loading)
            PlaybackState.STATE_ERROR -> state.errorMessage?.toString()
                ?: getString(R.string.state_error)
            else -> getString(R.string.state_stopped)
        }
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val subtitle = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_URI)
            ?: ""
        val cleanSubtitle = cleanMediaSubtitle(subtitle)

        statusView.text = if (title.isNullOrBlank()) {
            stateText
        } else {
            getString(R.string.state_with_title, stateText, title)
        }
        updateMiniPlayer(
            title = title?.takeIf { it.isNotBlank() } ?: getString(R.string.mini_player_empty),
            subtitle = stateText + if (cleanSubtitle.isBlank()) "" else " • $cleanSubtitle",
            isPlaying = state?.state == PlaybackState.STATE_PLAYING
        )
        playPauseButton.setText(
            if (state?.state == PlaybackState.STATE_PLAYING) R.string.pause else R.string.play
        )
    }

    private fun updateMiniPlayer(title: String, subtitle: String, isPlaying: Boolean) {
        miniTitleView.text = title
        miniSubtitleView.text = subtitle
        miniTitleView.setTextColor(if (isPlaying) Color.WHITE else Color.rgb(220, 220, 220))
    }

    private fun cleanMediaSubtitle(subtitle: String): String {
        val text = subtitle.trim()
        return when {
            text.isBlank() -> ""
            text.startsWith("http://") || text.startsWith("https://") -> getString(R.string.online_source)
            text.startsWith("file:") || text.startsWith("/") -> getString(R.string.offline_source)
            else -> text
        }
    }

    private fun updateProgress() {
        val activeController = controller ?: return
        val state = activeController.playbackState
        val metadata = activeController.metadata
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val position = currentPosition(state).coerceIn(0L, if (duration > 0) duration else Long.MAX_VALUE)

        progressSeekBar.max = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (!userSeeking) {
            progressSeekBar.progress = position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        currentTimeView.text = formatTime(position)
        durationTimeView.text = if (duration > 0L) formatTime(duration) else "--:--"
        progressSeekBar.isEnabled = duration > 0L
    }

    private fun currentPosition(state: PlaybackState?): Long {
        if (state == null) return 0L
        var position = state.position
        if (state.state == PlaybackState.STATE_PLAYING) {
            val elapsed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            position += (elapsed * state.playbackSpeed).toLong()
        }
        return position.coerceAtLeast(0L)
    }

    private fun startProgressTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.post(progressTicker)
    }

    private fun stopProgressTicker() {
        mainHandler.removeCallbacks(progressTicker)
    }

    private fun hasWifi(): Boolean {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun requestAudioPermissionIfNeeded() {
        if (!hasAudioPermission()) {
            requestPermissions(arrayOf(requiredAudioPermission()), AUDIO_PERMISSION_REQUEST)
        }
    }

    private fun hasAudioPermission(): Boolean {
        return checkSelfPermission(requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED
    }

    private fun requiredAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    private fun button(@StringRes label: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            setText(label)
            setOnClickListener { onClick() }
        }
    }

    private fun weightedButton(@StringRes label: Int, onClick: () -> Unit): Button {
        return button(label, onClick).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0L)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d".format(minutes, seconds)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private enum class Mode {
        ONLINE,
        OFFLINE
    }

    private data class OnlineSong(
        val title: String,
        val artist: String,
        val apiUrl: String
    )

    companion object {
        private const val TAG = "NavisMusicPlayer"
        private const val AUDIO_PERMISSION_REQUEST = 1001

        private val ONLINE_SONGS = listOf(
            OnlineSong(
                title = "Blinding Lights",
                artist = "The Weeknd",
                apiUrl = "https://api.deezer.com/search/track?q=artist:%22The%20Weeknd%22%20track:%22Blinding%20Lights%22"
            ),
            OnlineSong(
                title = "Save Your Tears",
                artist = "The Weeknd",
                apiUrl = "https://api.deezer.com/search/track?q=artist:%22The%20Weeknd%22%20track:%22Save%20Your%20Tears%22"
            ),
            OnlineSong(
                title = "Levitating",
                artist = "Dua Lipa",
                apiUrl = "https://api.deezer.com/search/track?q=artist:%22Dua%20Lipa%22%20track:%22Levitating%22"
            ),
            OnlineSong(
                title = "Shape of You",
                artist = "Ed Sheeran",
                apiUrl = "https://api.deezer.com/search/track?q=artist:%22Ed%20Sheeran%22%20track:%22Shape%20of%20You%22"
            ),
            OnlineSong(
                title = "As It Was",
                artist = "Harry Styles",
                apiUrl = "https://api.deezer.com/search/track?q=artist:%22Harry%20Styles%22%20track:%22As%20It%20Was%22"
            )
        )
    }
}
