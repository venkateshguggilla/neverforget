package com.venky.reminder.ui.bs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.venky.reminder.ui.theme.LocalBsColors

/*
 * A small set of Bootstrap 5 look-alikes on top of Material 3: square-ish 6dp corners,
 * solid and outline buttons, btn-group, form-label + form-control, nav-tabs, list-group,
 * badges and form-switch.
 */

enum class BsVariant { PRIMARY, OUTLINE_PRIMARY, OUTLINE_SECONDARY, DANGER }

private val ButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

/** `.btn` in the given variant. 44dp tall for touch, otherwise Bootstrap proportions. */
@Composable
fun BsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BsVariant = BsVariant.PRIMARY,
    enabled: Boolean = true,
    large: Boolean = false,
) {
    val shape = MaterialTheme.shapes.small
    val height = Modifier.heightIn(min = if (large) 56.dp else 44.dp)
    val style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
    val bs = LocalBsColors.current
    when (variant) {
        BsVariant.PRIMARY, BsVariant.DANGER -> {
            val color = if (variant == BsVariant.PRIMARY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                contentPadding = ButtonPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = color,
                    contentColor = Color.White,
                    disabledContainerColor = color.copy(alpha = 0.65f),
                    disabledContentColor = Color.White,
                ),
                modifier = modifier.then(height),
            ) { Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        BsVariant.OUTLINE_PRIMARY, BsVariant.OUTLINE_SECONDARY -> {
            val color = if (variant == BsVariant.OUTLINE_PRIMARY) bs.link else MaterialTheme.colorScheme.onSurface
            val border = if (variant == BsVariant.OUTLINE_PRIMARY) MaterialTheme.colorScheme.primary else bs.border
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                contentPadding = ButtonPadding,
                border = BorderStroke(1.dp, border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
                modifier = modifier.then(height),
            ) { Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** `.btn-group` of `.btn-outline-primary` where the chosen one is filled. */
@Composable
fun <T> BsButtonGroup(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val link = LocalBsColors.current.link
    val shape = MaterialTheme.shapes.small
    Row(
        modifier
            .height(IntrinsicSize.Min)
            .heightIn(min = 44.dp)
            .clip(shape)
            .border(1.dp, primary, shape),
    ) {
        options.forEachIndexed { index, (value, label) ->
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(primary))
            val isSelected = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSelected) primary else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) Color.White else link,
                    maxLines = 1,
                )
            }
        }
    }
}

/** `.form-label` above the field. */
@Composable
fun BsLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(bottom = 6.dp),
    )
}

/** `.form-text` / `.invalid-feedback` under a field. */
@Composable
fun BsHelp(text: String, error: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else LocalBsColors.current.muted,
        modifier = modifier.padding(top = 4.dp),
    )
}

@Composable
fun bsFieldColors(): TextFieldColors {
    val bs = LocalBsColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = bs.border,
        errorBorderColor = MaterialTheme.colorScheme.error,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        cursorColor = MaterialTheme.colorScheme.primary,
    )
}

/** `.form-control` with its label above and feedback below. */
@Composable
fun BsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(modifier) {
        BsLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            isError = error != null,
            placeholder = placeholder?.let { { Text(it, color = LocalBsColors.current.muted) } },
            keyboardOptions = keyboardOptions,
            shape = MaterialTheme.shapes.small,
            colors = bsFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { BsHelp(it, error = true) }
    }
}

/** `.nav.nav-tabs.nav-justified`: the active tab joins the page below its line. */
@Composable
fun BsNavTabs(
    tabs: List<Pair<String, Int>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = LocalBsColors.current.border
    val surface = MaterialTheme.colorScheme.surface
    val link = LocalBsColors.current.link
    val tabShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(border, Offset(-16.dp.toPx(), y), Offset(size.width + 16.dp.toPx(), y), 1.dp.toPx())
            },
    ) {
        tabs.forEachIndexed { index, (title, icon) ->
            val active = index == selected
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(
                        if (active) {
                            Modifier
                                .background(surface, tabShape)
                                .border(1.dp, border, tabShape)
                                .drawWithContent {
                                    drawContent()
                                    // Erase this tab's bottom edge so it opens into the page.
                                    val y = size.height - 0.5.dp.toPx()
                                    drawLine(surface, Offset(1.dp.toPx(), y), Offset(size.width - 1.dp.toPx(), y), 1.5.dp.toPx())
                                }
                        } else {
                            Modifier
                        }
                    )
                    .clip(tabShape)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                val color = if (active) MaterialTheme.colorScheme.onSurface else link
                Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}

/** `.list-group`: a bordered, rounded box whose items are split by lines. */
@Composable
fun BsListGroup(modifier: Modifier = Modifier, content: @Composable BsListGroupScope.() -> Unit) {
    val shape = MaterialTheme.shapes.small
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, LocalBsColors.current.border, shape)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        BsListGroupScope().content()
    }
}

class BsListGroupScope internal constructor() {
    private var first = true

    /** One `.list-group-item`. */
    @Composable
    fun Item(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
        if (!first) HorizontalDivider(color = LocalBsColors.current.border)
        first = false
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content,
        )
    }
}

/** `.badge` (`rounded-pill` when [pill]). */
@Composable
fun BsBadge(text: String, color: Color, modifier: Modifier = Modifier, pill: Boolean = true) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (color == LocalBsColors.current.warning) Color(0xFF212529) else Color.White,
        modifier = modifier
            .background(color, if (pill) RoundedCornerShape(50) else MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** `.form-switch`: Bootstrap-colored and a little smaller than Material's. */
@Composable
fun BsSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val bs = LocalBsColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedThumbColor = Color.White,
            checkedBorderColor = MaterialTheme.colorScheme.primary,
            uncheckedTrackColor = MaterialTheme.colorScheme.surface,
            uncheckedThumbColor = bs.muted,
            uncheckedBorderColor = bs.border,
        ),
        modifier = modifier.scale(0.85f),
    )
}

/** `.alert.alert-warning`, with an optional `.alert-link` style action. */
@Composable
fun BsWarningAlert(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val dark = isSystemInDarkTheme()
    val bg = if (dark) Color(0xFF332701) else Color(0xFFFFF3CD)
    val border = if (dark) Color(0xFF997404) else Color(0xFFFFE69C)
    val fg = if (dark) Color(0xFFFFDA6A) else Color(0xFF664D03)
    val shape = MaterialTheme.shapes.small
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(bg, shape)
            .border(1.dp, border, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable(onClick = onAction)
                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
            )
        }
    }
}

/** A label for a row that isn't a text field (e.g. next to a switch), matching [BsLabel]. */
@Composable
fun BsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = modifier)
}
