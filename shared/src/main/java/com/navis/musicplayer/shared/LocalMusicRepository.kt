package com.navis.musicplayer.shared

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import java.io.File
import java.util.Locale

class LocalMusicRepository(private val context: Context) {

    fun scanTracks(): List<Track> {
        if (!hasAudioPermission()) {
            Log.w(TAG, "Cannot scan: audio permission has not been granted")
            return emptyList()
        }

        val tracksByPath = linkedMapOf<String, Track>()
        val scanDirs = musicDirs()
        Log.i(TAG, "Scanning music dirs: ${scanDirs.joinToString()}")
        scanMediaStore().forEach { track ->
            tracksByPath[canonicalPath(track.path)] = track
        }
        scanFiles(scanDirs).forEach { track ->
            tracksByPath.putIfAbsent(canonicalPath(track.path), track)
        }

        val tracks = tracksByPath.values.sortedWith(
            compareBy<Track> { it.title.lowercase(Locale.getDefault()) }
                .thenBy { it.path.lowercase(Locale.getDefault()) }
        )
        Log.i(TAG, "Local scan completed: ${tracks.size} track(s)")
        return tracks
    }

    fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun scanMediaStore(): List<Track> {
        val result = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DURATION
        )

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val displayNameColumn =
                    cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val path = cursor.getString(dataColumn).orEmpty()
                    if (!isWantedPath(path, musicDirs()) || !isSupportedAudio(path)) continue

                    val mediaTitle = cursor.getString(titleColumn).orEmpty()
                    val displayName = cursor.getString(displayNameColumn).orEmpty()
                    result += newTrack(
                        path = path,
                        title = mediaTitle.ifBlank {
                            titleFromPath(displayName.ifBlank { path })
                        },
                        durationMs = cursor.getLong(durationColumn)
                    )
                }
            }
        } catch (error: Exception) {
            Log.w(TAG, "MediaStore scan failed; direct file scan will still be used", error)
        }
        return result
    }

    private fun scanFiles(scanDirs: List<String>): List<Track> {
        val result = mutableListOf<Track>()
        val visitedRoots = mutableSetOf<String>()

        scanDirs.map(::File)
            .filter { it.isDirectory }
            .forEach { directory ->
                val rootPath = canonicalPath(directory.absolutePath)
                if (!visitedRoots.add(rootPath)) return@forEach

                try {
                    directory.walkTopDown()
                        .maxDepth(MAX_SCAN_DEPTH)
                        .filter { it.isFile && isSupportedAudio(it.name) }
                        .forEach { file ->
                            result += newTrack(
                                path = canonicalPath(file.absolutePath),
                                title = titleFromPath(file.name),
                                durationMs = readDuration(file.absolutePath)
                            )
                        }
                } catch (error: Exception) {
                    Log.w(TAG, "Cannot scan ${directory.absolutePath}", error)
                }
            }
        return result
    }

    private fun musicDirs(): List<String> {
        val currentExternal = Environment.getExternalStorageDirectory().absolutePath
        val publicMusic = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_MUSIC
        ).absolutePath
        val publicDownload = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS
        ).absolutePath

        return (
            listOf(
                "$currentExternal/Music/Navis",
                "$currentExternal/Music",
                "$currentExternal/Download",
                "$publicMusic/Navis",
                publicMusic,
                publicDownload
            ) + LEGACY_MUSIC_DIRS
            ).map(::canonicalPath).distinct()
    }

    private fun newTrack(path: String, title: String, durationMs: Long): Track {
        return Track(
            id = idForPath(path),
            title = title.ifBlank { titleFromPath(path) },
            path = path,
            durationMs = durationMs.coerceAtLeast(0L)
        )
    }

    private fun readDuration(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: 0L
        } catch (error: RuntimeException) {
            Log.w(TAG, "Cannot read metadata from $path", error)
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun canonicalPath(path: String): String {
        return runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }
    }

    companion object {
        const val TAG = "NavisMusicPlayer"
        private const val MAX_SCAN_DEPTH = 8

        private val LEGACY_MUSIC_DIRS = listOf(
            "/sdcard/Music/Navis",
            "/sdcard/Music",
            "/sdcard/Download",
            "/storage/self/primary/Music/Navis",
            "/storage/self/primary/Music",
            "/storage/self/primary/Download",
            "/storage/emulated/0/Music/Navis",
            "/storage/emulated/0/Music",
            "/storage/emulated/0/Download"
        )

        private val SUPPORTED_EXTENSIONS = setOf(
            "mp3",
            "wav",
            "m4a",
            "aac",
            "ogg",
            "flac"
        )

        fun idForPath(path: String): String {
            val encoded = Base64.encodeToString(
                path.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP or Base64.URL_SAFE
            )
            return "track:$encoded"
        }

        fun isWantedPath(path: String, musicDirs: List<String>): Boolean {
            val normalized = runCatching { File(path).canonicalPath }
                .getOrElse { File(path).absolutePath }
            return musicDirs.any { directory ->
                val normalizedDirectory = runCatching { File(directory).canonicalPath }
                    .getOrElse { File(directory).absolutePath }
                normalized == normalizedDirectory || normalized.startsWith("$normalizedDirectory/")
            }
        }

        fun isSupportedAudio(path: String): Boolean {
            return path.substringAfterLast('.', missingDelimiterValue = "")
                .lowercase(Locale.US) in SUPPORTED_EXTENSIONS
        }

        fun titleFromPath(pathOrName: String): String {
            return File(pathOrName).name.substringBeforeLast('.').ifBlank { pathOrName }
        }
    }
}
