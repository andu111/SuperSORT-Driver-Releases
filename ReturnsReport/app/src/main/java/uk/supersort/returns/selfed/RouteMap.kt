package uk.supersort.returns.selfed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.BitmapFactory
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.floor
import kotlin.math.tan
import kotlin.math.cos
import kotlin.math.pow

/**
 * Draws the recorded route over OpenStreetMap tiles into a bitmap (work = blue, break = amber).
 * Call off the main thread. If tiles cannot be fetched, the route is drawn on plain grey.
 * Tile use is light (a handful per report); keep the User-Agent and attribution to respect OSM's policy.
 */
object RouteMap {
    const val W = 1000
    const val H = 560
    private const val TILE = 256
    private const val UA = "ReturnsReport/0.1 (delivery returns report)"

    fun render(route: List<RoutePoint>): Bitmap? {
        if (route.size < 2) return null
        val minLat = route.minOf { it.lat }; val maxLat = route.maxOf { it.lat }
        val minLon = route.minOf { it.lon }; val maxLon = route.maxOf { it.lon }

        // Largest zoom whose bounding box fits the image with a margin.
        var zoom = 17
        while (zoom > 3) {
            val w = px(maxLon, zoom) - px(minLon, zoom)
            val h = py(minLat, zoom) - py(maxLat, zoom)
            if (w <= W * 0.85 && h <= H * 0.85) break
            zoom--
        }
        val cx = (px(minLon, zoom) + px(maxLon, zoom)) / 2
        val cy = (py(minLat, zoom) + py(maxLat, zoom)) / 2
        val left = cx - W / 2; val top = cy - H / 2

        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(232, 236, 240))

        val n = 2.0.pow(zoom).toInt()
        for (tx in floor(left / TILE).toInt()..floor((left + W) / TILE).toInt()) {
            for (ty in floor(top / TILE).toInt()..floor((top + H) / TILE).toInt()) {
                if (ty !in 0 until n) continue
                fetchTile(zoom, ((tx % n) + n) % n, ty)?.let {
                    c.drawBitmap(it, (tx * TILE - left).toFloat(), (ty * TILE - top).toFloat(), null)
                    it.recycle()
                }
            }
        }

        fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = Paint.Style.STROKE; strokeWidth = 5f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        val work = paint(Color.rgb(0, 170, 205))
        val brk = paint(Color.rgb(200, 140, 0))

        var path = Path(); var phase = route[0].phase; var started = false
        fun flush() { if (started) c.drawPath(path, if (phase == "break") brk else work); path = Path(); started = false }
        for (p in route) {
            val x = (px(p.lon, zoom) - left).toFloat(); val y = (py(p.lat, zoom) - top).toFloat()
            if (p.phase != phase || p.segmentStart) { flush(); phase = p.phase }
            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
        }
        flush()

        // Start marker
        val s = route.first()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        val sx = (px(s.lon, zoom) - left).toFloat(); val sy = (py(s.lat, zoom) - top).toFloat()
        dot.color = Color.WHITE; c.drawCircle(sx, sy, 16f, dot)
        dot.color = Color.rgb(214, 62, 62); c.drawCircle(sx, sy, 12f, dot)

        // Attribution
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = Color.DKGRAY }
        val label = "© OpenStreetMap contributors"
        c.drawRect(W - t.measureText(label) - 16f, H - 30f, W.toFloat(), H.toFloat(), Paint().apply { color = Color.argb(200, 255, 255, 255) })
        c.drawText(label, W - t.measureText(label) - 8f, H - 9f, t)
        return bmp
    }

    private fun px(lon: Double, z: Int) = (lon + 180) / 360 * TILE * 2.0.pow(z)
    private fun py(lat: Double, z: Int): Double {
        val r = Math.toRadians(lat)
        return (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * TILE * 2.0.pow(z)
    }

    private fun fetchTile(z: Int, x: Int, y: Int): Bitmap? = try {
        val c = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { if (c.responseCode == 200) c.inputStream.use { BitmapFactory.decodeStream(it) } else null } finally { c.disconnect() }
    } catch (e: Exception) { null }
}
