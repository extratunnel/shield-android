// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.insights.charts

import ai.extratunnel.insights.predict.Forecast
import ai.extratunnel.insights.theme.InsightsType
import ai.extratunnel.insights.theme.ix
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * History as a solid line, then the forecast as a dashed line inside a shaded band, with "Today" and
 * "Forecast" labelled in place (KaDeep's predictive style, in ink and orange). Drag to read any day.
 */
@Composable
fun ForecastChart(
    history: List<Float>,
    historyLabels: List<String>,
    forecast: List<Forecast.Point>,
    forecastLabels: List<String>,
    modifier: Modifier = Modifier,
    name: String = "Value",
    historyColor: Color = ix.ink,
    forecastColor: Color = ix.orange,
    height: Dp = 210.dp,
    yMin: Float = 0f,
    yMax: Float? = null,
    valueFmt: (Float) -> String = ::compact,
    forecastName: String = "Forecast",
) {
    val c = ix
    val tm = rememberTextMeasurer()
    val entry = rememberEntry(history to forecast, 1300)
    val touch = rememberTouch(history to forecast)
    val labels = historyLabels + forecastLabels
    Spacer(modifier.fillMaxWidth().height(height).chartTouch(touch).drawWithCache {
        val axis = InsightsType.tiny.copy(color = c.muted)
        val top = 22.dp.toPx(); val bottom = size.height - 24.dp.toPx()
        val n = history.size + forecast.size
        val rawMax = maxOf(history.maxOrNull() ?: 0f, forecast.maxOfOrNull { it.high } ?: 0f)
        val (max, ticks) = if (yMax != null) yMax to (listOf(4, 3, 5, 2).firstOrNull { ((yMax - yMin) / it) % 5f == 0f } ?: 4) else niceScale(rawMax.coerceAtLeast(1f))
        val span = (max - yMin).takeIf { it > 0f } ?: 1f
        val left = (0..ticks).maxOf { tm.measure(valueFmt(yMin + span * it / ticks), axis).size.width } + 8.dp.toPx()
        val right = size.width - 4.dp.toPx()
        fun x(i: Int) = if (n <= 1) left else left + (right - left) * i / (n - 1)
        fun y(v: Float) = bottom - (bottom - top) * ((v - yMin) / span).coerceIn(0f, 1.04f)
        val hPts = history.mapIndexed { i, v -> Offset(x(i), y(v)) }
        val last = history.lastIndex
        // forecast starts from the last real point so the line is continuous
        val fPts = listOfNotNull(hPts.lastOrNull()) + forecast.mapIndexed { j, p -> Offset(x(last + 1 + j), y(p.value)) }
        val band = Path().apply {
            if (forecast.isNotEmpty() && hPts.isNotEmpty()) {
                moveTo(hPts.last().x, hPts.last().y)
                forecast.forEachIndexed { j, p -> lineTo(x(last + 1 + j), y(p.high)) }
                for (j in forecast.indices.reversed()) lineTo(x(last + 1 + j), y(forecast[j].low))
                close()
            }
        }
        val hPath = smoothPath(hPts)
        val fPath = Path().apply { fPts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val todayX = if (hPts.isNotEmpty()) hPts.last().x else left
        onDrawBehind {
            if (n == 0) return@onDrawBehind
            for (k in 0..ticks) {
                val gy = bottom - (bottom - top) * k / ticks
                drawLine(if (k == 0) c.line2 else c.grid, Offset(left, gy), Offset(right, gy), 1.dp.toPx())
                label(tm, valueFmt(yMin + span * k / ticks), Offset(left - 8.dp.toPx(), gy), axis, alignX = 1f, alignY = 0.5f)
            }
            // forecast zone tint + labels in place
            if (forecast.isNotEmpty()) {
                drawRect(c.surface2.copy(alpha = 0.6f), Offset(todayX, top - 18.dp.toPx()), Size(right - todayX, bottom - top + 18.dp.toPx()))
                label(tm, forecastName, Offset(todayX + 6.dp.toPx(), top - 18.dp.toPx()), InsightsType.tiny.copy(color = forecastColor, fontWeight = FontWeight.SemiBold))
                drawLine(c.ink.copy(alpha = 0.5f), Offset(todayX, top - 18.dp.toPx()), Offset(todayX, bottom), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                label(tm, "Today", Offset(todayX - 6.dp.toPx(), top - 18.dp.toPx()), InsightsType.tiny.copy(color = c.ink, fontWeight = FontWeight.SemiBold), alignX = 1f)
            }
            val xs = listOf(0, history.size / 2, n - 1).distinct()
            xs.forEach { i -> label(tm, labels.getOrElse(i) { "" }, Offset(x(i), bottom + 6.dp.toPx()), axis, alignX = when (i) { 0 -> 0f; n - 1 -> 1f; else -> 0.5f }) }
            val p = entry.value
            clipRect(left = left - 4.dp.toPx(), right = left + (right - left) * p + 6.dp.toPx(), top = 0f, bottom = size.height) {
                drawPath(band, forecastColor.copy(alpha = 0.16f))
                drawPath(hPath, historyColor, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(fPath, forecastColor, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))))
            }
            if (p > 0.98f && hPts.isNotEmpty()) {
                drawCircle(c.surface, 5.5.dp.toPx(), hPts.last()); drawCircle(historyColor, 3.8.dp.toPx(), hPts.last())
                fPts.lastOrNull()?.takeIf { forecast.isNotEmpty() }?.let { e ->
                    drawCircle(c.surface, 5.5.dp.toPx(), e); drawCircle(forecastColor, 3.8.dp.toPx(), e)
                }
            }
            val t = touch.value
            if (t != null && p > 0.98f) {
                val i = nearestIndex(t.x, left, right, n)
                val cx = x(i)
                drawLine(c.ink.copy(alpha = 0.35f), Offset(cx, top), Offset(cx, bottom), 1.dp.toPx())
                if (i <= last) {
                    val pt = hPts[i]
                    drawCircle(c.surface, 6.dp.toPx(), pt); drawCircle(historyColor, 4.dp.toPx(), pt)
                    drawTip(tm, pt, labels.getOrElse(i) { "" }, listOf(TipLine("$name  ${valueFmt(history[i])}", historyColor)), c)
                } else {
                    val f = forecast[i - last - 1]
                    val pt = Offset(cx, y(f.value))
                    drawCircle(c.surface, 6.dp.toPx(), pt); drawCircle(forecastColor, 4.dp.toPx(), pt)
                    drawTip(tm, Offset(cx, y(f.high)), labels.getOrElse(i) { "" }, listOf(
                        TipLine("$forecastName  ${valueFmt(f.value)}", forecastColor),
                        TipLine("Likely ${valueFmt(f.low)} to ${valueFmt(f.high)}")), c)
                }
            }
        }
    })
}
