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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** Minimum touch target, per Android accessibility guidance. */
val MinTouchTarget = 48.dp

/** Content stays readable on tablets and in landscape instead of stretching edge to edge. */
val MaxContentWidth = 640.dp

/** Full width up to [MaxContentWidth], centered beyond that. */
fun Modifier.readableWidth(): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = MaxContentWidth)

/**
 * `.btn` in the given variant: Bootstrap proportions, at least 48dp tall. Text may wrap to a
 * second line rather than be cut off at large font sizes. [semanticsLabel] replaces what
 * screen readers announce (e.g. "Start date, Oct 19" for a button that only shows the date);
 * [contentColor] overrides outline text and border color, for use on tinted backgrounds.
 */
@Composable
fun BsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BsVariant = BsVariant.PRIMARY,
    enabled: Boolean = true,
    large: Boolean = false,
    semanticsLabel: String? = null,
    contentColor: Color? = null,
) {
    val shape = MaterialTheme.shapes.small
    val height = Modifier
        .heightIn(min = if (large) 56.dp else MinTouchTarget)
        .then(if (semanticsLabel != null) Modifier.semantics { contentDescription = semanticsLabel } else Modifier)
    val style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
    val label: @Composable () -> Unit = {
        Text(text, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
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
            ) { label() }
        }
        BsVariant.OUTLINE_PRIMARY, BsVariant.OUTLINE_SECONDARY -> {
            val color = contentColor
                ?: if (variant == BsVariant.OUTLINE_PRIMARY) bs.link else MaterialTheme.colorScheme.onSurface
            val border = contentColor
                ?: if (variant == BsVariant.OUTLINE_PRIMARY) MaterialTheme.colorScheme.primary else bs.controlBorder
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = shape,
                contentPadding = ButtonPadding,
                border = BorderStroke(1.dp, border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (contentColor == null) MaterialTheme.colorScheme.surface else Color.Transparent,
                    contentColor = color,
                ),
                modifier = modifier.then(height),
            ) { label() }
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
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .border(1.dp, primary, shape)
            .background(MaterialTheme.colorScheme.surface)
            // Lets screen readers say "1 of 2" for each option.
            .selectableGroup(),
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
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * `.form-label` above a field. When the field announces the label itself ([forField]),
 * the visible text is hidden from screen readers so it isn't read twice. A label that
 * starts a group of controls is marked as a [heading] so TalkBack users can jump to it.
 */
@Composable
fun BsLabel(text: String, modifier: Modifier = Modifier, forField: Boolean = false, heading: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
            .padding(bottom = 6.dp)
            .then(
                when {
                    forField -> Modifier.clearAndSetSemantics {}
                    heading -> Modifier.semantics { heading() }
                    else -> Modifier
                }
            ),
    )
}

/** `.form-text` / `.invalid-feedback` under a field. */
@Composable
fun BsHelp(text: String, modifier: Modifier = Modifier, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else LocalBsColors.current.muted,
        // Errors appear after a failed save; announce them without moving focus.
        modifier = modifier
            .padding(top = 4.dp)
            .then(if (error) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
    )
}

@Composable
fun bsFieldColors(): TextFieldColors {
    val bs = LocalBsColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = bs.controlBorder,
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
        BsLabel(label, forField = true)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            isError = error != null,
            placeholder = placeholder?.let { { Text(it, color = LocalBsColors.current.muted) } },
            keyboardOptions = keyboardOptions,
            shape = MaterialTheme.shapes.small,
            colors = bsFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                // The visible label sits outside the field, so attach it (and any error) here.
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                },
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
    // The active tab opens into the page, so it takes the page color.
    val surface = MaterialTheme.colorScheme.background
    val link = LocalBsColors.current.link
    val tabShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .selectableGroup()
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
                    .heightIn(min = MinTouchTarget)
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
                Text(title, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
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

    /**
     * One `.list-group-item`. [onClickLabel] completes TalkBack's "Double-tap to ...";
     * [actions] are offered in TalkBack's actions menu so users needn't find small buttons.
     */
    @Composable
    fun Item(
        onClick: (() -> Unit)? = null,
        onClickLabel: String? = null,
        actions: List<CustomAccessibilityAction> = emptyList(),
        content: @Composable RowScope.() -> Unit,
    ) {
        if (!first) HorizontalDivider(color = LocalBsColors.current.border)
        first = false
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
                .then(if (actions.isNotEmpty()) Modifier.semantics { customActions = actions } else Modifier)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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

/** `.form-switch` colors on Material's switch, which keeps its 48dp touch target. */
@Composable
fun BsSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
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
            uncheckedBorderColor = bs.controlBorder,
        ),
        modifier = modifier,
    )
}

/**
 * A labelled switch where the whole row toggles it: a bigger touch target than the switch
 * alone, and screen readers hear one control ("Vibrate, on, switch") instead of two pieces.
 */
@Composable
fun BsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    help: String? = null,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            help?.let { BsHelp(it) }
        }
        // The row handles input; the switch only shows state.
        BsSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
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
                    .clickable(role = Role.Button, onClick = onAction)
                    .heightIn(min = MinTouchTarget)
                    .wrapContentHeight()
                    .padding(horizontal = 12.dp),
            )
        }
    }
}

/** A label for a row that isn't a text field (e.g. next to a switch), matching [BsLabel]. */
@Composable
fun BsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}
