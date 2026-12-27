package com.z32.dash.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.z32.dash.core.Channel
import com.z32.dash.core.Tune
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object Palette {
    val Background = Color(0xFF0A0D11)
    val Text = Color(0xFFFFFFFF)
    val Label = Color(0xFFB8C0CC)
    val Track = Color(0xFF2A3038)
    val Green = Color(0xFF3DDC4A)
    val Amber = Color(0xFFFFB300)
    val Red = Color(0xFFFF3B30)
    val Tab = Color(0xFF22364F)
    val TabSelected = Color(0xFF3F6FB0)
}

/** One frame of decoded values for the UI. fresh[i] is false when a channel has gone quiet. */
class Snapshot(
    val values: DoubleArray,
    val fresh: BooleanArray,
    val status: String,
    val fuelAlarm: Boolean = false,
    val fuelAlarmMinPsi: Double = Double.NaN,
    /** Overboost cut for the current ethanol reading, gauge psi. */
    val boostLimitPsi: Double = Tune.OVERBOOST_PSI,
) {
    /** Like Channel.isWarn, but boost and MAP are judged against the ethanol-dependent cut. */
    fun isWarn(c: Channel): Boolean = isFresh(c) && when (c) {
        Channel.BOOST_PSI -> value(c) > boostLimitPsi
        Channel.MAP_KPA -> value(c) > Tune.psiToKpaAbs(boostLimitPsi)
        else -> c.isWarn(value(c))
    }

    fun value(c: Channel): Double = values[c.ordinal]
    fun isFresh(c: Channel): Boolean = fresh[c.ordinal]
    fun text(c: Channel): String = if (isFresh(c)) formatValue(value(c), c.decimals) else "--"
}

fun formatValue(v: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", v)

@Composable
fun Dp.asSp(): TextUnit = with(LocalDensity.current) { this@asSp.toSp() }

/** All sizes are passed in Dp derived from the screen height, so the dash scales to any head unit. */
@Composable
fun Label(
    text: String,
    size: Dp,
    modifier: Modifier = Modifier,
    color: Color = Palette.Text,
    align: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size.asSp(),
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            textAlign = align,
        ),
        softWrap = false,
        maxLines = 1,
    )
}

/** Label, unit, big number and a position bar. u = 1 % of the screen height. */
@Composable
fun Tile(c: Channel, s: Snapshot, u: Dp, modifier: Modifier = Modifier) {
    val fresh = s.isFresh(c)
    val v = s.value(c)
    val warn = s.isWarn(c)
    val fraction = if (fresh) ((v - c.min) / (c.max - c.min)).coerceIn(0.0, 1.0).toFloat() else 0f
    Column(
        modifier = modifier.padding(horizontal = u * 1.6f, vertical = u * 0.6f),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(c.label, u * 3.8f, color = Palette.Label)
            Label(c.unit, u * 3.4f, color = Palette.Label)
        }
        Label(
            text = s.text(c),
            size = u * 10f,
            modifier = Modifier.fillMaxWidth(),
            color = if (warn) Palette.Red else Palette.Text,
            align = TextAlign.Center,
        )
        Canvas(Modifier.fillMaxWidth().height(u * 0.9f)) {
            drawRect(Palette.Track)
            drawRect(
                color = if (warn) Palette.Red else Palette.Text,
                size = Size(size.width * fraction, size.height),
            )
        }
    }
}

/** Segmented rpm bar, 0 to 8000, red from the warning level up. */
@Composable
fun RpmBar(s: Snapshot, u: Dp, modifier: Modifier = Modifier) {
    val c = Channel.RPM
    val rpm = if (s.isFresh(c)) s.value(c) else 0.0
    val fraction = (rpm / c.max).coerceIn(0.0, 1.0).toFloat()
    val redFrom = (c.warnHigh / c.max).toFloat()
    Column(modifier.padding(horizontal = u * 1.6f)) {
        Canvas(Modifier.fillMaxWidth().height(u * 7f)) {
            drawRect(Palette.Track)
            drawRect(Palette.Red.copy(alpha = 0.45f), topLeft = Offset(size.width * redFrom, 0f),
                size = Size(size.width * (1f - redFrom), size.height))
            drawRect(Palette.Text, size = Size(size.width * min(fraction, redFrom), size.height))
            if (fraction > redFrom) {
                drawRect(Palette.Red, topLeft = Offset(size.width * redFrom, 0f),
                    size = Size(size.width * (fraction - redFrom), size.height))
            }
            for (i in 1..7) {
                val x = size.width * i / 8f
                drawLine(Palette.Background, Offset(x, 0f), Offset(x, size.height), strokeWidth = size.height * 0.06f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..8) {
                Label(i.toString(), u * 3.2f, color = if (i >= 7) Palette.Red else Palette.Label)
            }
        }
    }
}

/** 270-degree boost arc, -15 to +30 psi, with a tick every 5 psi. Red from the overboost cut for the current ethanol reading. */
@Composable
fun BoostArc(s: Snapshot, modifier: Modifier = Modifier) {
    val c = Channel.BOOST_PSI
    val fresh = s.isFresh(c)
    val v = s.value(c)
    val fraction = if (fresh) ((v - c.min) / (c.max - c.min)).coerceIn(0.0, 1.0).toFloat() else 0f
    val redFrom = ((s.boostLimitPsi - c.min) / (c.max - c.min)).toFloat()
    Canvas(modifier) {
        val stroke = min(size.width, size.height) * 0.11f
        val diameter = min(size.width, size.height) - stroke
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val start = 135f
        val sweep = 270f
        drawArc(Palette.Track, start, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        drawArc(Palette.Red.copy(alpha = 0.45f), start + sweep * redFrom, sweep * (1f - redFrom), false,
            topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        drawArc(Palette.Green, start, sweep * min(fraction, redFrom), false, topLeft, arcSize,
            style = Stroke(stroke, cap = StrokeCap.Butt))
        if (fraction > redFrom) {
            drawArc(Palette.Red, start + sweep * redFrom, sweep * (fraction - redFrom), false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Butt))
        }
        val center = Offset(size.width / 2f, size.height / 2f)
        val outer = diameter / 2f + stroke / 2f
        val inner = diameter / 2f - stroke / 2f
        for (i in 0..9) {
            val angle = Math.toRadians((start + sweep * i / 9f).toDouble())
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(Palette.Background, Offset(center.x + dx * inner, center.y + dy * inner),
                Offset(center.x + dx * outer, center.y + dy * outer), strokeWidth = stroke * 0.07f)
        }
    }
}

/**
 * Full-screen warning shown over every layout while FuelAlarm is active. Shows the lowest
 * differential seen in this event. Tap anywhere to hide it until the event is over.
 */
@Composable
fun FuelWarning(minPsi: Double, u: Dp, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Palette.Red).clickable(onClick = onDismiss),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Label("FUEL PRESSURE LOW", u * 11f)
        Row(verticalAlignment = Alignment.Bottom) {
            Label(if (minPsi.isNaN()) "--" else formatValue(minPsi, 0), u * 30f)
            Label(" PSI DIFF", u * 6f, modifier = Modifier.padding(bottom = u * 5f))
        }
        Label("LOWEST SEEN IN BOOST - TAP TO DISMISS", u * 4.4f)
    }
}
