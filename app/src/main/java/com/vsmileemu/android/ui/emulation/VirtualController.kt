package com.vsmileemu.android.ui.emulation

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.vsmileemu.android.controller.ColorButtonAnchor
import com.vsmileemu.android.controller.ColorButtonLayout
import com.vsmileemu.android.native_bridge.ControllerInput

private data class Panel(val left: Float, val top: Float, val buttons: List<Cap>)

@Composable
fun VirtualController(
    onInputChange: (ControllerInput) -> Unit,
    modifier: Modifier = Modifier,
    colorLayout: ColorButtonLayout,
    colorAnchor: ColorButtonAnchor,
    lights: Int
) {
    val callback by rememberUpdatedState(onInputChange)
    var pressed by remember { mutableStateOf(emptySet<Key>()) }
    var knob by remember { mutableStateOf(Offset.Zero) }
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        }
    }
    val buttons = remember(colorLayout, colorAnchor) {
        val leftHanded = colorAnchor == ColorButtonAnchor.LEFT
        val action = caps(colorLayout, false)
        val stick = caps(colorLayout, true)
        val right = if (colorAnchor == ColorButtonAnchor.CENTER) action.takeLast(1) else action
        if (leftHanded) listOf(action, stick) else listOf(stick, right)
    }

    fun scaleFor(w: Int, h: Int) = minOf(w * .186f / 176f, h / 292f)
    fun panels(width: Float, height: Float): List<Panel> {
        val y = (height - 292f) / 2f
        return buildList {
            val edge = (width * .206f - 176f) / 2f
            add(Panel(edge, y, buttons.first()))
            add(Panel(width - 176f - edge, y, buttons.last()))
            if (colorAnchor == ColorButtonAnchor.CENTER) {
                val colors = caps(colorLayout, false).dropLast(1)
                add(Panel(width / 2 - 88f, height - colors.maxOf { it.y } - 28, colors))
            }
        }
    }

    Canvas(modifier.semantics { contentDescription = "V.Smile touch controller" }
        .pointerInput(buttons, colorAnchor) {
            val unit = scaleFor(size.width, size.height)
            val targets = panels(size.width / unit, size.height / unit).flatMap { panel ->
                panel.buttons.map { it.copy(x = it.x + panel.left, y = it.y + panel.top) }
            }
            val stick = targets.first { it.key == Key.STICK }
            var owner: PointerId? = null
            try {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val held = mutableSetOf<Key>()
                        var delta = Offset.Zero
                        for (change in event.changes) {
                            if (!change.pressed) {
                                if (change.id == owner) owner = null
                                continue
                            }
                            val point = change.position / unit
                            val key = targets.hit(Contact(point.x, point.y))?.key
                            if (owner == null && key == Key.STICK) owner = change.id
                            if (owner == change.id) {
                                delta = point - Offset(stick.x, stick.y)
                                held += Key.STICK
                            } else if (key != null && key != Key.STICK) held += key
                            change.consume()
                        }
                        pressed = held
                        knob = delta / maxOf(1f, delta.getDistance() / 26f)
                        callback(inputFor(held, delta.x, delta.y))
                    }
                }
            } finally {
                pressed = emptySet()
                knob = Offset.Zero
                callback(ControllerInput.EMPTY)
            }
        }
    ) {
        val unit = scaleFor(size.width.toInt(), size.height.toInt())
        scale(unit, unit, Offset.Zero) {
            panels(size.width / unit, size.height / unit).forEachIndexed { i, panel ->
                translate(panel.left, panel.top) {
                    if (i < 2) shell(minOf(28f, panel.buttons.minOf { it.y - it.radius } - 13f))
                    panel.buttons.forEach { cap ->
                        val center = Offset(cap.x, cap.y)
                        if (cap.key == Key.STICK) stick(center, knob)
                        else button(center, cap, cap.key in pressed, (cap.key.led and lights) != 0, paint)
                    }
                }
            }
        }
    }
}

private val ink = Color(0xff201540)
private val orange = Color(0xffff8216)

private fun DrawScope.shell(top: Float) {
    fun layer(inset: Float, y: Float, bottom: Float, colors: List<Color>) {
        drawRoundRect(Brush.verticalGradient(colors, y, bottom), Offset(inset, y),
            Size(176 - 2 * inset, bottom - y), CornerRadius(77f - inset))
    }
    layer(1f, top + 4, 284f, listOf(Color(0xffad4413), Color(0xff913200)))
    layer(1f, top, 279f, listOf(Color(0xffffce72), orange, Color(0xfff56a09)))
    layer(7f, top + 6, 271f, listOf(Color(0xff855226), Color(0xffffbf51)))
    layer(9f, top + 8, 269f, listOf(Color.White, Color(0xffd2d3e2), Color(0xff9694af)))
}

private fun DrawScope.dome(p: Offset, r: Float, color: Color, down: Boolean) {
    drawCircle(ink.copy(alpha = .5f), r + 2.5f, p + Offset(0f, 1.5f))
    drawCircle(lerp(color, ink, .52f), r, p)
    val face = p - Offset(0f, if (down) 0f else r * .10f)
    val fill = if (down) lerp(color, ink, .26f) else color
    drawCircle(Brush.radialGradient(listOf(lerp(fill, Color.White, .45f), fill,
        lerp(fill, ink, .28f)), face - Offset(r * .3f, r * .45f), r * 1.5f), r * .94f, face)
    drawArc(Color.White.copy(alpha = .5f), 211f, 73f, false,
        face - Offset(r * .82f, r * .82f), Size(r * 1.64f, r * 1.64f),
        style = Stroke(r * .06f, cap = StrokeCap.Round))
}

private fun DrawScope.stick(p: Offset, delta: Offset) {
    drawCircle(Color(0xfff9f7ff), 72f, p)
    drawCircle(ink, 71f, p)
    drawCircle(Color(0xff543897), 68f, p)
    drawCircle(ink, 51f, p)
    drawCircle(Color(0xff362665), 48f, p)
    repeat(8) { i ->
        rotate(45f * i, p) {
            val arrow = Path().apply {
                moveTo(p.x, p.y - 65)
                lineTo(p.x + 6, p.y - 56)
                lineTo(p.x - 6, p.y - 56)
                close()
            }
            drawPath(arrow, if (i % 2 == 0) Color.White else Color(0xffb6a0f1))
        }
    }
    dome(p + delta, 40f, Color(0xff7941d1), false)
    drawCircle(Color.White.copy(alpha = .28f), 27f, p + delta - Offset(0f, 4f), style = Stroke(1f))
}

private fun DrawScope.button(p: Offset, cap: Cap, down: Boolean, lit: Boolean, paint: Paint) {
    val (color, label) = when (cap.key) {
        Key.ENTER -> orange to "ENTER"
        Key.HELP -> Color(0xff7240bd) to "?"
        Key.EXIT -> Color(0xff7240bd) to "EXIT"
        Key.ABC -> Color(0xff7240bd) to "ABC"
        Key.RED -> Color(0xffff283c) to ""
        Key.YELLOW -> Color(0xffffdb00) to ""
        Key.BLUE -> Color(0xff1685ff) to ""
        Key.GREEN -> Color(0xff08cf65) to ""
        Key.STICK -> return
    }
    if (lit) {
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)),
            p, cap.radius * 1.65f), cap.radius * 1.65f, p)
    }
    dome(p, cap.radius, if (lit) lerp(color, Color.White, .32f) else color, down)
    if (lit) drawCircle(Color.White, cap.radius, p, style = Stroke(2.5f))
    if (label.isEmpty()) return
    paint.textSize = when (cap.key) {
        Key.ENTER -> cap.radius * .37f
        Key.HELP -> 23f
        else -> 11f
    }
    paint.color = if (cap.key == Key.ENTER) ink.toArgb() else Color.White.toArgb()
    drawContext.canvas.nativeCanvas.drawText(label, p.x,
        p.y - (paint.ascent() + paint.descent()) / 2 - if (down) 0f else cap.radius * .08f, paint)
}
