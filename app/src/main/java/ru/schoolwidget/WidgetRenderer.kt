package ru.schoolwidget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.ceil

object WidgetRenderer {
    private const val H = 160f
    private const val PAD = 14f
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val GRAY = 0xFF9FB3D1.toInt()
    private const val RED = 0xFFFF5A5F.toInt()
    private const val DARK = 0xFF0D1830.toInt()

    private fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    private fun Canvas.txt(
        s: String, x: Float, y: Float, size: Float, color: Int,
        bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = size
        p.color = color
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.textAlign = align
        drawText(s, x, y, p)
    }

    /** Подбирает размер шрифта, потом обрезает с многоточием. */
    private fun fit(s: String, maxW: Float, start: Float, min: Float, bold: Boolean): Pair<String, Float> {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        var sz = start
        p.textSize = sz
        while (p.measureText(s) > maxW && sz > min) { sz -= 1f; p.textSize = sz }
        var out = s
        while (p.measureText(out) > maxW && out.length > 1) out = out.dropLast(1)
        if (out.length < s.length) out = out.dropLast(1) + "…"
        return out to sz
    }

    fun render(
        wPx: Int, hPx: Int, info: NowInfo, day: List<Lesson>, bellCount: Int,
        accent: Int, winter: Boolean, weekend: Boolean
    ): Bitmap {
        val u = hPx / H
        val w = wPx / u
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(u, u)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.shader = LinearGradient(0f, 0f, w, H, 0xFF0D1830.toInt(), 0xFF1B3358.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, w, H), 26f, 26f, bg)

        val wide = w >= 250f
        val leftW = if (wide) minOf(w * 0.5f, 200f) else w
        val textMaxW = leftW - 2 * PAD

        // --- бейдж и время ---
        val pill = when (info.kind) {
            Kind.LESSON -> "УРОК ${info.number}"
            Kind.WINDOW -> "ОКНО"
            Kind.BREAK -> "ПЕРЕМЕНА"
            Kind.BEFORE -> "СКОРО"
            Kind.DONE -> "ГОТОВО"
            Kind.FREE -> if (weekend) "ВЫХОДНОЙ" else "СВОБОДНО"
        }
        val pp = Paint(Paint.ANTI_ALIAS_FLAG)
        pp.textSize = 11f
        pp.typeface = Typeface.DEFAULT_BOLD
        val pillW = pp.measureText(pill) + 16f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        pillPaint.color = if (info.kind == Kind.LESSON && info.remainingSec < 300) RED else accent
        c.drawRoundRect(RectF(PAD, 12f, PAD + pillW, 31f), 9f, 9f, pillPaint)
        c.txt(pill, PAD + 8f, 25.5f, 11f, DARK, bold = true)
        info.untilTime?.let {
            c.txt("до %02d:%02d".format(it.hour, it.minute), leftW - PAD, 25.5f, 11f, WHITE, align = Paint.Align.RIGHT)
        }

        // --- заголовок ---
        val title = when (info.kind) {
            Kind.LESSON -> info.subject
            Kind.WINDOW -> "Окно"
            Kind.BREAK -> "Перемена"
            Kind.BEFORE -> "Уроки скоро"
            Kind.DONE -> "Уроки закончились"
            Kind.FREE -> if (weekend) "Выходной" else "Уроков нет"
        }
        val (tTxt, tSize) = fit(title, textMaxW, 26f, 13f, true)
        c.txt(tTxt, PAD, 60f, tSize, WHITE, bold = true)

        val sub = when (info.kind) {
            Kind.LESSON -> if (info.room.isNotBlank()) "Каб. ${info.room}" else ""
            Kind.BREAK, Kind.BEFORE -> "Далее: урок ${info.nextNumber}"
            Kind.DONE -> "Хорошего отдыха!"
            Kind.FREE -> "Отдыхай"
            Kind.WINDOW -> ""
        }
        if (sub.isNotEmpty()) {
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            dot.color = accent
            if (info.kind == Kind.LESSON) {
                c.drawCircle(PAD + 4f, 73f, 3.5f, dot)
                val (sTxt, sSize) = fit(sub, textMaxW - 14f, 13f, 9f, false)
                c.txt(sTxt, PAD + 13f, 78f, sSize, GRAY)
            } else {
                val (sTxt, sSize) = fit(sub, textMaxW, 13f, 9f, false)
                c.txt(sTxt, PAD, 78f, sSize, GRAY)
            }
        }

        // --- кольцо до звонка и «Далее» ---
        val hasRing = info.kind == Kind.LESSON || info.kind == Kind.WINDOW ||
            info.kind == Kind.BREAK || info.kind == Kind.BEFORE
        if (hasRing) {
            val r = 17f
            val cx = PAD + r + 2f
            val cy = 108f
            val ring = Paint(Paint.ANTI_ALIAS_FLAG)
            ring.style = Paint.Style.STROKE
            ring.strokeWidth = 4f
            ring.strokeCap = Paint.Cap.ROUND
            ring.color = alpha(accent, 70)
            c.drawCircle(cx, cy, r, ring)
            val frac = if (info.totalSec > 0) (info.remainingSec.toFloat() / info.totalSec).coerceIn(0f, 1f) else 1f
            ring.color = if (info.kind == Kind.LESSON && info.remainingSec < 300) RED else accent
            c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -90f, 360f * frac, false, ring)

            val mins = ceil(info.remainingSec / 60.0).toInt()
            if (mins >= 60) {
                c.txt("%d:%02d".format(mins / 60, mins % 60), cx, cy + 4f, 11f, WHITE, true, Paint.Align.CENTER)
            } else {
                c.txt("$mins", cx, cy + 3f, 14f, WHITE, true, Paint.Align.CENTER)
                c.txt("мин", cx, cy + 11f, 7f, GRAY, false, Paint.Align.CENTER)
            }

            if (info.nextNumber > 0) {
                val nx = cx + r + 12f
                val nMax = leftW - PAD - nx
                val head = if (info.nextRoom.isNotBlank()) "Далее · ${info.nextRoom}" else "Далее"
                val (hTxt, hSize) = fit(head, nMax, 11f, 8f, false)
                c.txt(hTxt, nx, cy - 3f, hSize, GRAY)
                val (sTxt, sSize) = fit(info.nextSubject, nMax, 15f, 9f, true)
                c.txt(sTxt, nx, cy + 14f, sSize, WHITE, bold = true)
            }
        }

        // --- список на день (широкий виджет) ---
        if (wide) {
            val first = day.indexOfFirst { !it.isWindow }
            val n = minOf(day.size, bellCount)
            if (first >= 0 && n > first) {
                val x0 = leftW + 4f
                val x1 = w - PAD
                val rows = minOf(n - first, 8)
                val rowH = minOf(18f, 124f / rows)
                val top = 14f + (124f - rowH * rows) / 2f
                for (k in 0 until rows) {
                    val i = first + k
                    val y = top + k * rowH
                    val cur = i == info.index
                    if (cur) {
                        val hp = Paint(Paint.ANTI_ALIAS_FLAG)
                        hp.color = alpha(accent, 48)
                        c.drawRoundRect(RectF(x0, y, x1, y + rowH), 6f, 6f, hp)
                    }
                    val col = if (cur) accent else GRAY
                    val base = y + rowH / 2f + 3.5f
                    val l = day[i]
                    c.txt("${i + 1}", x0 + 7f, base, 10f, col, cur)
                    if (l.isWindow) {
                        c.txt("—", x0 + 22f, base, 10f, col)
                    } else {
                        val roomW = 34f
                        val (sTxt, sSize) = fit(l.subject, x1 - x0 - 22f - roomW - 6f, 10f, 7f, cur)
                        c.txt(sTxt, x0 + 22f, base, sSize, if (cur) accent else WHITE, cur)
                        val (rTxt, rSize) = fit(l.room, roomW, 9f, 6f, false)
                        c.txt(rTxt, x1 - 5f, base, rSize, col, cur, Paint.Align.RIGHT)
                    }
                }
            }
        }

        // --- зимнее оформление ---
        if (winter) {
            val icons = listOf("🍪", "⛄", "🎄", "🔥")
            val span = leftW - 2 * PAD
            icons.forEachIndexed { k, e ->
                val x = PAD + span * (k + 0.5f) / icons.size
                c.txt(e, x, 153f, 14f, WHITE, align = Paint.Align.CENTER)
            }
        }
        return bmp
    }
}
