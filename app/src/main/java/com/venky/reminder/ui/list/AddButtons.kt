package com.venky.reminder.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.venky.reminder.R

/**
 * The list's main action as one split button: "+ New reminder" on the left, and a mic on the
 * right for saying it instead. One shape keeps the two ways to add together, at the same
 * size and color, rather than a lone mic floating above.
 */
@Composable
fun AddReminderButtons(onNew: () -> Unit, onVoice: () -> Unit, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.large
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = ButtonHeight)
                    .clickable(role = Role.Button, onClick = onNew)
                    .semantics(mergeDescendants = true) {}
                    .padding(start = 16.dp, end = 20.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text("New reminder", style = MaterialTheme.typography.labelLarge)
            }
            VerticalDivider(
                color = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxHeight().padding(vertical = 12.dp),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .widthIn(min = ButtonHeight)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onVoice)
                    .semantics { contentDescription = "Add by voice" },
            ) {
                Icon(painterResource(R.drawable.ic_mic), contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
    }
}

private val ButtonHeight = 56.dp
