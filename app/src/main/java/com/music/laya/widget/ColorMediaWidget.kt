package com.music.laya.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.widget.RemoteViews
import com.music.laya.MainActivity
import com.music.laya.R
import com.music.laya.playback.PlayerDeepLink
import kotlinx.coroutines.*
import kotlin.math.*

/** WidgetPod-style color cards. A single opaque bitmap keeps their colors
 * independent of system light/dark mode; the original widget styles remain. */
abstract class ColorMediaWidget : AppWidgetProvider() {
    protected abstract val wide: Boolean
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context, ids, wide)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = update(context, intArrayOf(id), wide)
    private fun update(context: Context, ids: IntArray, wide: Boolean) {
        val pending = goAsync()
        scope.launch { try { withTimeoutOrNull(8000) { render(context.applicationContext, ids, wide) } } finally { pending.finish() } }
    }
    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            scope.launch {
                for ((type, wide) in listOf(ColorMediaWidgetWide::class.java to true, ColorMediaWidgetSquare::class.java to false)) {
                    val ids = manager.getAppWidgetIds(ComponentName(context, type))
                    if (ids.isNotEmpty()) withTimeoutOrNull(8000) { render(context, ids, wide) }
                }
            }
        }
        private suspend fun render(context: Context, ids: IntArray, wide: Boolean) {
            val snapshot = MediaWidgetSnapshot.load(context)
            val cover = MediaWidgetArt.loadArtwork(context, snapshot.artworkUrl, 512)
            val image = colorSurface(cover, wide)
            val art = coverCard(cover)
            val manager = AppWidgetManager.getInstance(context)
            for (id in ids) {
                // One layout per orientation, and the launcher shows the one it is in (#58). Fitted to the portrait size
                // only, a tablet on its side padded the card for a box taller than the widget: the cover shrank to a
                // thumbnail, the buttons were pushed out and only the title was left. The card is not redrawn on a
                // rotation, so both are handed over up front.
                val options = manager.getAppWidgetOptions(id)
                val portrait = views(context, snapshot, image, art, wide, WidgetBox.portrait(options))
                val landscape = views(context, snapshot, image, art, wide, WidgetBox.landscape(options))
                manager.updateAppWidget(id, RemoteViews(landscape, portrait))
            }
        }

        private fun views(context: Context, snapshot: MediaWidgetSnapshot, image: Bitmap, art: Bitmap?, wide: Boolean, box: WidgetBox?): RemoteViews {
            val views = RemoteViews(context.packageName, if (wide) R.layout.widget_color_wide else R.layout.widget_color_square)
            views.setImageViewBitmap(R.id.color_surface, image)
            if (art != null) views.setImageViewBitmap(R.id.color_cover, art) else views.setImageViewResource(R.id.color_cover, R.drawable.widget_music_glyph)
            views.setTextViewText(R.id.color_title, snapshot.title.ifBlank { "Laya" })
            views.setTextViewText(R.id.color_artist, snapshot.artist)
            views.setImageViewResource(R.id.color_play, if (snapshot.isPlaying) R.drawable.ic_pod_pause else R.drawable.ic_pod_play)
            fitDesign(context, views, box, wide)
            for ((view, action) in listOf(R.id.color_play to MediaWidgetActions.ACTION_TOGGLE, R.id.color_previous to MediaWidgetActions.ACTION_PREVIOUS, R.id.color_next to MediaWidgetActions.ACTION_NEXT)) {
                views.setOnClickPendingIntent(view, MediaWidgetActions.pendingIntent(context, action))
            }
            val intent = Intent(context, MainActivity::class.java).putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(R.id.color_root, PendingIntent.getActivity(context, 9400, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return views
        }
        /**
         * The iOS card's sizing: its design box (338x158 or 158x158 points) scaled by min(width, height) and centred,
         * as PosterWidgetViews does with `scale`. The layout places everything by weights inside color_box; this
         * gives color_box that aspect and sets what weights can't: text sizes and the glyphs' size in their boxes.
         */
        private fun fitDesign(context: Context, views: RemoteViews, box: WidgetBox?, wide: Boolean) {
            val fit = DesignFit.of(box, wide)
            val scale = fit.scale
            val density = context.resources.displayMetrics.density
            fun px(dp: Float) = (dp * density).roundToInt()
            if (box != null) {
                val padX = px(fit.padX); val padY = px(fit.padY)
                views.setViewPadding(R.id.color_box, padX, padY, padX, padY)
            }
            val unit = android.util.TypedValue.COMPLEX_UNIT_DIP // points, as iOS pins Dynamic Type for the card
            views.setTextViewTextSize(R.id.color_title, unit, (if (wide) 14f else 12.5f) * scale)
            views.setTextViewTextSize(R.id.color_artist, unit, (if (wide) 13.5f else 12.5f) * scale)
            // Box minus glyph, halved: backward/forward 24 (wide, 18 pt) or 22 (small, 16.5 pt) wide; play/pause 21 tall.
            val box = if (wide) 38f else 36f
            val skip = px((box - (if (wide) 24f else 22f)) / 2 * scale)
            val toggle = px((box - 21f) / 2 * scale)
            views.setViewPadding(R.id.color_previous, skip, skip, skip, skip)
            views.setViewPadding(R.id.color_next, skip, skip, skip, skip)
            views.setViewPadding(R.id.color_play, toggle, toggle, toggle, toggle)
        }

        internal fun colorSurface(cover: Bitmap?, wide: Boolean): Bitmap {
            val w = if (wide) 676 else 316; val h = 316
            val small = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            Canvas(small).apply {
                drawColor(Color.rgb(70, 75, 80))
                cover?.let { drawBitmap(it, null, Rect(0, 0, 96, 96), Paint(Paint.FILTER_BITMAP_FLAG)) }
            }
            val pixels = IntArray(96 * 96); small.getPixels(pixels, 0, 96, 0, 0, 96, 96)
            val accent = dominantAccent(pixels)
            MediaWidgetArt.blurInPlace(pixels, IntArray(pixels.size), 96, 96, 11)
            for (i in pixels.indices) {
                val p = pixels[i]; val channels = floatArrayOf(Color.red(p)/255f, Color.green(p)/255f, Color.blue(p)/255f)
                val gray = channels[0]*0.2126f + channels[1]*0.7152f + channels[2]*0.0722f
                fun channel(v: Float): Int {
                    val saturated = (gray + (v-gray)*1.6f).coerceIn(0f,1f)
                    return ((saturated.toDouble().pow(2.2) * 2.0.pow(-1.5)).pow(1/2.2)*255).roundToInt().coerceIn(0,255)
                }
                pixels[i] = Color.rgb(channel(channels[0]), channel(channels[1]), channel(channels[2]))
            }
            small.setPixels(pixels, 0, 96, 0, 0, 96, 96)
            val result = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result);val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(small,null,Rect(0,0,w,h),paint)
            paint.shader=RadialGradient(w*.58f,0f,w*.82f,intArrayOf((accent and 0x00ffffff) or (178 shl 24),accent and 0x00ffffff),null,Shader.TileMode.CLAMP)
            canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint)
            paint.shader=RadialGradient(w*.54f,h*1.02f,w*.8f,intArrayOf(0x40000000,0),null,Shader.TileMode.CLAMP)
            canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint);paint.shader=null
            small.recycle()
            return result
        }

        /**
         * The cover as a square card with WidgetPod's curved corners, for its own ImageView. It used to be painted
         * into [colorSurface] at fixed spots of a 676x316 bitmap that fitXY then stretched to the widget: on a
         * taller widget the cover came out a tall rectangle and off its place.
         */
        internal fun coverCard(cover: Bitmap?): Bitmap? {
            cover ?: return null
            val side = 288
            val result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val rect = RectF(0f, 0f, side.toFloat(), side.toFloat())
            val shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = max(rect.width() / cover.width, rect.height() / cover.height)
            shader.setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(rect.centerX() - cover.width * scale / 2, rect.centerY() - cover.height * scale / 2) })
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
            Canvas(result).drawRoundRect(rect, side * .115f, side * .115f, paint)
            return result
        }
        private fun dominantAccent(pixels: IntArray): Int {
            val counts=IntArray(512);val sums=Array(512){IntArray(3)}
            for(p in pixels) {
                val hsv=FloatArray(3);Color.colorToHSV(p,hsv)
                if(hsv[1]<.2f || hsv[2]<.18f || hsv[2]>.98f) continue
                val index=(Color.red(p)/32)*64+(Color.green(p)/32)*8+Color.blue(p)/32
                counts[index]++;sums[index][0]+=Color.red(p);sums[index][1]+=Color.green(p);sums[index][2]+=Color.blue(p)
            }
            val index=counts.indices.maxByOrNull{counts[it]} ?: 0
            return if(counts[index]==0) Color.rgb(90,110,105) else Color.rgb(sums[index][0]/counts[index],sums[index][1]/counts[index],sums[index][2]/counts[index])
        }
    }
}
class ColorMediaWidgetWide : ColorMediaWidget() { override val wide = true }
class ColorMediaWidgetSquare : ColorMediaWidget() { override val wide = false }

/** A widget's size in dp for one orientation; null when the launcher has not said. */
internal data class WidgetBox(val width: Float, val height: Float) {
    companion object {
        /** The launcher's convention: upright, the narrowest width and the tallest height it gives the widget. */
        fun portrait(options: Bundle) = of(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

        /** On its side, the widest width and the shortest height. */
        fun landscape(options: Bundle) = of(options, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

        private fun of(options: Bundle, widthKey: String, heightKey: String): WidgetBox? {
            val w = options.getInt(widthKey).toFloat()
            val h = options.getInt(heightKey).toFloat()
            return if (w > 0 && h > 0) WidgetBox(w, h) else null
        }
    }
}

/**
 * The iOS card's design box (338x158, or 158x158 square) scaled into [WidgetBox] by min(width, height) and centred:
 * the scale, and the padding on each side in dp.
 */
internal data class DesignFit(val scale: Float, val padX: Float, val padY: Float) {
    companion object {
        fun of(box: WidgetBox?, wide: Boolean): DesignFit {
            val designW = if (wide) 338f else 158f
            val designH = 158f
            if (box == null) return DesignFit(1f, 0f, 0f)
            val scale = min(box.width / designW, box.height / designH)
            return DesignFit(scale, (box.width - designW * scale) / 2, (box.height - designH * scale) / 2)
        }
    }
}
