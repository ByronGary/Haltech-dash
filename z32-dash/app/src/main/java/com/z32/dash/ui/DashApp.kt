package com.z32.dash.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.z32.dash.core.Channel
import com.z32.dash.core.FuelAlarm
import com.z32.dash.core.Tune
import com.z32.dash.data.DashRepository
import kotlinx.coroutines.delay

/** A channel that has not updated for this long shows "--" instead of a frozen number. */
private const val STALE_AFTER_MS = 2000L
private const val REFRESH_MS = 33L

private val TABS = listOf("MAIN", "RACE", "GAUGES")

@Composable
private fun rememberSnapshot(alarm: FuelAlarm): State<Snapshot> {
    val empty = Snapshot(DoubleArray(Channel.COUNT), BooleanArray(Channel.COUNT), "STARTING")
    return produceState(initialValue = empty) {
        val values = DoubleArray(Channel.COUNT)
        val updated = LongArray(Channel.COUNT)
        while (true) {
            DashRepository.state.snapshot(values, updated)
            val now = SystemClock.elapsedRealtime()
            val fresh = BooleanArray(Channel.COUNT) { updated[it] != 0L && now - updated[it] < STALE_AFTER_MS }
            val alarmShowing = alarm.update(
                now,
                fresh[Channel.FUEL_DIFF_PSI.ordinal] && fresh[Channel.BOOST_PSI.ordinal],
                values[Channel.FUEL_DIFF_PSI.ordinal],
                values[Channel.BOOST_PSI.ordinal],
            )
            // Overboost cut follows the flex fuel sensor; with no reading, use the lowest cut.
            val ethanol = if (fresh[Channel.ETHANOL.ordinal]) values[Channel.ETHANOL.ordinal] else Double.NaN
            value = Snapshot(values.copyOf(), fresh, DashRepository.status, alarmShowing, alarm.minPsi(), Tune.overboostPsi(ethanol))
            delay(REFRESH_MS)
        }
    }
}

@Composable
fun DashApp() {
    val alarm = remember { FuelAlarm() }
    val snapshot = rememberSnapshot(alarm)
    val tab = rememberSaveable { mutableStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Background)) {
        val u: Dp = maxHeight / 100f // 1 % of screen height; every size below is a multiple of it
        val s = snapshot.value
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (tab.value) {
                    0 -> MainLayout(s, u)
                    1 -> RaceLayout(s, u)
                    else -> GaugesLayout(s, u)
                }
            }
            TabBar(selected = tab.value, status = s.status, u = u, onSelect = { tab.value = it })
        }
        // Over every tab, including the tab bar.
        if (s.fuelAlarm) FuelWarning(s.fuelAlarmMinPsi, u, onDismiss = { alarm.acknowledge() })
    }
}

@Composable
private fun TabBar(selected: Int, status: String, u: Dp, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(u * 11f).padding(horizontal = u * 1.6f, vertical = u * 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEachIndexed { index, name ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = u * 0.8f)
                    .background(if (index == selected) Palette.TabSelected else Palette.Tab)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Label(name, u * 4.2f)
            }
        }
        // Tap the status to switch between the car, demo data and the recorded capture.
        Box(
            Modifier.weight(2f).fillMaxHeight().clickable { DashRepository.nextMode() },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Label(status, u * 4.6f, color = if (status == "LIVE") Palette.Green else Palette.Amber)
        }
    }
}

@Composable
private fun TileColumn(channels: List<Channel>, s: Snapshot, u: Dp, modifier: Modifier) {
    Column(modifier.fillMaxHeight()) {
        for (c in channels) Tile(c, s, u, Modifier.fillMaxWidth().weight(1f))
    }
}

private fun gearText(s: Snapshot): String {
    if (!s.isFresh(Channel.GEAR)) return "-"
    val g = s.value(Channel.GEAR).toInt()
    return if (g == 0) "N" else g.toString()
}

/** Gear, rpm and speed stacked in the middle of a layout. */
@Composable
private fun CenterStack(s: Snapshot, u: Dp, gearSize: Dp, showRpm: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Label("GEAR", u * 3.4f, color = Palette.Label)
        Label(gearText(s), gearSize, align = TextAlign.Center)
        if (showRpm) {
            Row(verticalAlignment = Alignment.Bottom) {
                Label(s.text(Channel.RPM), u * 8f)
                Label(" RPM", u * 3.6f, color = Palette.Label, modifier = Modifier.padding(bottom = u * 1.2f))
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Label(s.text(Channel.SPEED_MPH), u * 12f)
            Label(" MPH", u * 3.6f, color = Palette.Label, modifier = Modifier.padding(bottom = u * 2f))
        }
    }
}

@Composable
private fun MainLayout(s: Snapshot, u: Dp) {
    Row(Modifier.fillMaxSize()) {
        TileColumn(listOf(Channel.AFR1, Channel.OIL_PSI, Channel.FUEL_PSI, Channel.IAT_F), s, u, Modifier.weight(1f))
        Box(Modifier.weight(1.5f).fillMaxHeight().padding(u * 2f), contentAlignment = Alignment.Center) {
            BoostArc(s, Modifier.fillMaxSize())
            CenterStack(s, u, gearSize = u * 20f, showRpm = true)
            // The overboost cut the car is run up to, in the gap at the bottom of the arc.
            Row(Modifier.align(Alignment.BottomCenter), verticalAlignment = Alignment.Bottom) {
                Label("TARGET ", u * 3.4f, color = Palette.Label, modifier = Modifier.padding(bottom = u * 0.7f))
                Label(formatValue(s.boostLimitPsi, 1), u * 6f)
                Label(" PSI", u * 3.4f, color = Palette.Label, modifier = Modifier.padding(bottom = u * 0.7f))
            }
        }
        TileColumn(listOf(Channel.BOOST_PSI, Channel.COOLANT_F, Channel.ETHANOL, Channel.BATTERY), s, u, Modifier.weight(1f))
    }
}

@Composable
private fun RaceLayout(s: Snapshot, u: Dp) {
    Column(Modifier.fillMaxSize()) {
        RpmBar(s, u, Modifier.fillMaxWidth().padding(top = u * 1.5f))
        Row(Modifier.fillMaxWidth().weight(1f)) {
            TileColumn(listOf(Channel.BOOST_PSI, Channel.AFR1, Channel.FUEL_PSI), s, u, Modifier.weight(1f))
            CenterStack(s, u, gearSize = u * 34f, showRpm = false, modifier = Modifier.weight(1.4f).fillMaxHeight())
            TileColumn(listOf(Channel.OIL_PSI, Channel.FUEL_DIFF_PSI, Channel.COOLANT_F), s, u, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GaugesLayout(s: Snapshot, u: Dp) {
    val rows = listOf(
        listOf(Channel.TPS, Channel.TIMING, Channel.INJ_DUTY, Channel.KNOCK),
        listOf(Channel.MAP_KPA, Channel.AFR2, Channel.AFR_TARGET, Channel.IAT_F),
        listOf(Channel.FUEL_DIFF_PSI, Channel.OIL_PSI, Channel.ETHANOL, Channel.BATTERY),
    )
    Column(Modifier.fillMaxSize()) {
        RpmBar(s, u, Modifier.fillMaxWidth().padding(top = u * 1.5f))
        for (row in rows) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (c in row) Tile(c, s, u, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}
