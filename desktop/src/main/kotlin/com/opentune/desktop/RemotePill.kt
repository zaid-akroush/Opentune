package com.opentune.desktop

import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opentune.data.connect.meant

/** What another of your devices has on, and one click to carry on here from the same place. */
@Composable
internal fun RemotePill(modifier: Modifier) {
    val view by DesktopConnect.view.collectAsState()
    val wants by Player.wantsPlay.collectAsState()
    val queue by Player.queue.collectAsState()
    val here = view ?: return
    if (wants) return
    // One that's playing; with nothing loaded here, a paused one too.
    val device = here.devices.firstOrNull { it.state?.meant == true && it.state?.track != null }
        ?: here.devices.firstOrNull { queue.isEmpty() && it.state?.track != null } ?: return
    val state = device.state ?: return
    val track = state.track ?: return
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.width(340.dp).shadow(16.dp, shape).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.75.dp, Ink.hairline, shape).clickable(onClickLabel = "Play here") { DesktopConnect.transferTo(here.myId) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track.thumb, Modifier.size(44.dp), RoundedCornerShape(8.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.calloutEmph, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${if (state.meant) "Playing" else "Paused"} on ${device.name}",
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.subhead, color = keyColour(),
            )
        }
        Text(
            "Play here", style = Type.subhead, color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
