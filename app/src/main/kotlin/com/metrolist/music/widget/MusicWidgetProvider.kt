package com.metrolist.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.RemoteViews
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.metrolist.music.MainActivity
import com.metrolist.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MusicWidgetProvider : AppWidgetProvider() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    companion object {
        const val ACTION_PLAY_PAUSE = "com.metrolist.music.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.metrolist.music.widget.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.metrolist.music.widget.ACTION_PREVIOUS"
        const val ACTION_UPDATE_WIDGET = "com.metrolist.music.widget.ACTION_UPDATE_WIDGET"
        
        const val EXTRA_SONG_TITLE = "extra_song_title"
        const val EXTRA_ARTIST_NAME = "extra_artist_name"
        const val EXTRA_ALBUM_ART_URI = "extra_album_art_uri"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        fun updateWidget(context: Context, title: String?, artist: String?, artworkUri: Uri?, isPlaying: Boolean) {
            val intent = Intent(context, MusicWidgetProvider::class.java).apply {
                action = ACTION_UPDATE_WIDGET
                putExtra(EXTRA_SONG_TITLE, title)
                putExtra(EXTRA_ARTIST_NAME, artist)
                putExtra(EXTRA_ALBUM_ART_URI, artworkUri?.toString())
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            context.sendBroadcast(intent)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateAppWidget(context, appWidgetManager, appWidgetId, null, null, null, false)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        Log.d("MusicWidget", "onReceive: action=${intent.action}")

        when (intent.action) {
            ACTION_PLAY_PAUSE -> {
                Log.d("MusicWidget", "Play/Pause button clicked")
                // Send broadcast that the app can listen to
                val broadcastIntent = Intent("com.metrolist.music.WIDGET_PLAY_PAUSE")
                context.sendBroadcast(broadcastIntent)
            }
            ACTION_NEXT -> {
                Log.d("MusicWidget", "Next button clicked")
                val broadcastIntent = Intent("com.metrolist.music.WIDGET_NEXT")
                context.sendBroadcast(broadcastIntent)
            }
            ACTION_PREVIOUS -> {
                Log.d("MusicWidget", "Previous button clicked")
                val broadcastIntent = Intent("com.metrolist.music.WIDGET_PREVIOUS")
                context.sendBroadcast(broadcastIntent)
            }
            ACTION_UPDATE_WIDGET -> {
                val title = intent.getStringExtra(EXTRA_SONG_TITLE)
                val artist = intent.getStringExtra(EXTRA_ARTIST_NAME)
                val artworkUriString = intent.getStringExtra(EXTRA_ALBUM_ART_URI)
                val artworkUri = artworkUriString?.let { Uri.parse(it) }
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(
                    ComponentName(context, MusicWidgetProvider::class.java)
                )
                appWidgetIds.forEach { appWidgetId ->
                    updateAppWidget(context, appWidgetManager, appWidgetId, title, artist, artworkUri, isPlaying)
                }
            }
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val appWidgetIds = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                    ?: appWidgetManager.getAppWidgetIds(
                        ComponentName(context, MusicWidgetProvider::class.java)
                    )
                onUpdate(context, appWidgetManager, appWidgetIds)
            }
        }
    }

    private fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        songTitle: String?,
        artistName: String?,
        artworkUri: Uri?,
        isPlaying: Boolean
    ) {
        Log.d("MusicWidget", "updateAppWidget called - title: $songTitle, isPlaying: $isPlaying")
        val views = RemoteViews(context.packageName, R.layout.widget_music_player)

        // Set up click intents for buttons
        Log.d("MusicWidget", "Setting up button click handlers")
        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            getPendingIntent(context, ACTION_PLAY_PAUSE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_next,
            getPendingIntent(context, ACTION_NEXT)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_previous,
            getPendingIntent(context, ACTION_PREVIOUS)
        )

        // Open app when clicking on the widget
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_album_art, openAppPendingIntent)

        // Update UI with provided data
        views.setTextViewText(
            R.id.widget_song_title,
            songTitle ?: context.getString(R.string.no_song_playing)
        )
        views.setTextViewText(
            R.id.widget_artist_name,
            artistName ?: context.getString(R.string.unknown_artist)
        )
        
        // Update play/pause button
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (isPlaying) R.drawable.pause else R.drawable.play
        )

        // Load album art if provided
        if (artworkUri != null) {
            scope.launch {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(artworkUri)
                        .size(Size(200, 200))
                        .allowHardware(false)
                        .build()

                    val result = context.imageLoader.execute(request)
                    val bitmap = result.image?.toBitmap()

                    if (bitmap != null) {
                        views.setImageViewBitmap(R.id.widget_album_art, bitmap)
                    } else {
                        views.setImageViewResource(
                            R.id.widget_album_art,
                            R.drawable.ic_launcher_foreground
                        )
                    }
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                } catch (e: Exception) {
                    views.setImageViewResource(
                        R.id.widget_album_art,
                        R.drawable.ic_launcher_foreground
                    )
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            }
        } else {
            views.setImageViewResource(
                R.id.widget_album_art,
                R.drawable.ic_launcher_foreground
            )
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun getPendingIntent(context: Context, action: String): PendingIntent {
        val intent = Intent(context, MusicWidgetProvider::class.java).apply {
            this.action = action
        }
        Log.d("MusicWidget", "Creating PendingIntent for action: $action")
        return PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        scope.cancel()
    }
}
