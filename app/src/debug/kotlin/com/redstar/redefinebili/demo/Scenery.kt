package com.redstar.redefinebili.demo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import kotlin.math.roundToInt

internal data class Film(val title: String, val author: String, val duration: String, val sunset: Int, val sea: Int)

internal val films = listOf(
    Film("风从海上来，灯塔亮了", "沿岸散步", "04:28", 0xFFFFA880.toInt(), 0xFF426795.toInt()),
    Film("沿着山脊，追一场日落", "山野来信", "08:15", 0xFFFF91A0.toInt(), 0xFF814F84.toInt()),
    Film("去湖边等月亮升起", "小岛电台", "12:06", 0xFF8CD5DA.toInt(), 0xFF306979.toInt()),
    Film("晴空下的风车与麦田", "旅途手记", "06:30", 0xFFFFDC92.toInt(), 0xFF657957.toInt()),
    Film("海岛蓝调时刻", "沿岸散步", "03:52", 0xFFB8B4F7.toInt(), 0xFF525491.toInt()),
    Film("最后一班渡轮驶出港口", "小岛电台", "07:21", 0xFFF4ABCC.toInt(), 0xFF675574.toInt())
)

/** A local 16:9 still. No network, media session, images or client resources. */
internal class Scenery(context: Context, private val index: Int) : View(context) {
    private val film = films[index]
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val sky = LinearGradient(0f, 0f, 0f, 136f, SKY, film.sunset, Shader.TileMode.CLAMP)
    private val sea = LinearGradient(0f, 130f, 0f, 206f, film.sea, SKY, Shader.TileMode.CLAMP)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, resolveSize((width * 9f / 16f).roundToInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) = with(canvas) {
        val factor = this@Scenery.width / 360f
        scale(factor, factor)
        fun fill(tint: Int) { brush.color = tint }
        fun shape(vararg points: Int) {
            path.rewind()
            path.moveTo(points[0].toFloat(), points[1].toFloat())
            for (i in 2 until points.size step 2) path.lineTo(points[i].toFloat(), points[i + 1].toFloat())
            path.close()
            drawPath(path, brush)
        }
        if (index % 2 != 0) { translate(360f, 0f); scale(-1f, 1f) }
        brush.shader = sky
        drawRect(0f, 0f, 360f, 134f, brush)
        brush.shader = null
        fill(0xFFFFF1C6.toInt())
        val sunX = 229f + index * 9f
        drawCircle(sunX, 101f - index * 7, 26f, brush)
        fill(0x75FFFFFF)
        repeat(21) { drawCircle((it * 97 % 346 + 6).toFloat(), (it * 17 % 61 + 5).toFloat(), if (it % 3 == 0) .95f else .55f, brush) }
        fill(0x55FFFFFF)
        drawRoundRect(136f, 90f, 208f, 92f, 1f, 1f, brush)
        drawRoundRect(257f, 72f, 301f, 74f, 1f, 1f, brush)
        fill(0x68203052)
        shape(0, 102, 40, 86, 126, 106, 144, 100, 227, 133, 0, 137)
        shape(290, 123, 328, 101, 361, 88, 361, 137, 239, 137)
        brush.shader = sea
        drawRect(0f, 132f, 360f, 204f, brush)
        brush.shader = null
        fill(0x8BFFF3C8.toInt())
        repeat(16) {
            val y = 134f + it * 3.5f
            val x = sunX + it * 11 % 17 - 9f
            drawRoundRect(x - (15 - it * .8f), y, x + 11f, y + 1f, 1f, 1f, brush)
        }
        fill(SKY)
        shape(0, 121, 74, 133, 105, 143, 118, 158, 166, 176, 0, 176)
        when (index) {
            0 -> {
                fill(Color.WHITE); shape(67, 140, 75, 74, 87, 74, 96, 142)
                fill(0xFFEB7164.toInt()); shape(72, 93, 89, 93, 91, 105, 71, 105)
                fill(SKY); drawRect(70f, 70f, 92f, 76f, brush); shape(69, 59, 81, 50, 93, 59)
                drawRect(73f, 58f, 89f, 70f, brush); fill(0xFFFFD583.toInt()); drawRect(76f, 60f, 86f, 69f, brush)
                fill(0x42FFF0BA); shape(86, 60, 211, 32, 211, 84, 86, 69)
            }
            1 -> {
                fill(0xFF42436D.toInt())
                shape(0, 129, 93, 58, 162, 120, 194, 130, 237, 146, 0, 154)
                fill(0xFFFFD4CC.toInt())
                shape(53, 89, 93, 58, 130, 91, 98, 76, 91, 84, 78, 79)
                fill(SKY); shape(0, 127, 93, 58, 77, 104, 151, 144, 23, 140)
            }
            3 -> {
                repeat(2) {
                    val x = 59f + 40f * it
                    val y = 74f + 25f * it
                    fill(Color.WHITE); drawRect(x - 1.5f, y, x + 1.5f, 144f, brush)
                    save(); translate(x, y); rotate(14f + 50f * it)
                    repeat(3) { shape(0, 0, -4, -14, 0, -35, 1, -16); rotate(120f) }
                    restore()
                }
            }
            else -> {
                fill(Color.WHITE); shape(169, 160, 188, 128, 188, 160); shape(191, 160, 191, 136, 203, 160)
                fill(SKY); shape(163, 162, 207, 162, 199, 169, 173, 169)
            }
        }
        fill(0xFF111E39.toInt()); shape(0, 133, 75, 137, 132, 164, 175, 174, 203, 204, 0, 204)
        shape(237, 204, 310, 177, 361, 167, 361, 204)
    }
}
