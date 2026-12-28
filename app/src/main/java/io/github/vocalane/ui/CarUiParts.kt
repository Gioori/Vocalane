package io.github.vocalane.ui

import io.github.vocalane.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Round coloured initials, same colours as on the car display. */
@Composable
fun ContactAvatar(name: String, size: Dp = 44.dp, favorite: Boolean = false) {
    Box {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(AvatarPalette.colorFor(name))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                AvatarPalette.initials(name),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.38f).sp
            )
        }
        if (favorite) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.36f).clip(CircleShape)
                    .background(Color(0xFFFFC107)).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("★", color = Color.White, fontSize = (size.value * 0.2f).sp) }
        }
    }
}

/** Small rounded label, e.g. "3 of 4". */
@Composable
fun StatusPill(text: String, good: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = if (good) colors.primaryContainer else colors.errorContainer,
        contentColor = if (good) colors.onPrimaryContainer else colors.onErrorContainer
    ) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/** One setup step: numbered circle (or check), title, explanation and an action while not done. */
@Composable
fun SetupStep(index: Int, title: String, detail: String, done: Boolean, action: String = stringResource(R.string.activate), open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .background(if (done) colors.primary else colors.surface)
                .border(2.dp, if (done) colors.primary else colors.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (done) "✓" else index.toString(),
                color = if (done) colors.onPrimary else colors.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (!done) FilledTonalButton(onClick = open) { Text(action) }
    }
}
