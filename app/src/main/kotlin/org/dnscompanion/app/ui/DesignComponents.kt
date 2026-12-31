// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.dnscompanion.app.R
import org.dnscompanion.app.accounts.domain.ProfileRef
import org.dnscompanion.app.accounts.domain.ProfileScope
import org.dnscompanion.app.accounts.ui.label
import java.text.NumberFormat

internal val LocalProfileColorTags = compositionLocalOf<Map<String, ProfileColorTag>> { emptyMap() }

internal fun profileTagStorageKey(scope: ProfileScope): String = "${scope.accountId.value}:${scope.profileId.value}"

@Composable
internal fun resolveProfileTagColors(scope: ProfileScope): Pair<Color, Color> {
    val tags = LocalProfileColorTags.current
    val tag = tags[profileTagStorageKey(scope)] ?: ProfileColorTag.NONE
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val container =
        (if (isDark) tag.darkContainer else tag.lightContainer)
            ?: MaterialTheme.colorScheme.primaryContainer
    val content =
        (if (isDark) tag.darkContent else tag.lightContent)
            ?: MaterialTheme.colorScheme.onPrimaryContainer
    return container to content
}

@Composable
internal fun DashboardSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun TonalIconBadge(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(100),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ProfileHeaderCard(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: (() -> Unit)? = null,
    enabled: Boolean = true,
    showProfileId: Boolean = false,
    onQuickSwitch: (() -> Unit)? = null,
) {
    DashboardSectionCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val headerRowModifier =
            if (onQuickSwitch != null && enabled) {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onQuickSwitch)
                    .padding(vertical = 2.dp)
            } else {
                Modifier.fillMaxWidth()
            }
        Row(
            modifier = headerRowModifier,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (badgeContainer, badgeContent) = resolveProfileTagColors(profile.scope)
            TonalIconBadge(
                iconRes = R.drawable.ic_ui_shield,
                containerColor = badgeContainer,
                contentColor = badgeContent,
                size = 44.dp,
                iconSize = 22.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = profile.name ?: stringResource(R.string.unnamed_profile),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.profiles_account, accountLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusPill(
                text = stringResource(profile.role.label()),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (showProfileId) {
                StatusPill(
                    text = profile.scope.profileId.value,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onSelectProfile != null) {
                FilledTonalButton(
                    onClick = onSelectProfile,
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Text(
                        stringResource(R.string.dashboard_manage_profiles),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ProportionBarRow(
    label: String,
    countText: String,
    fraction: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = countText,
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(100))
                    .background(trackColor),
        ) {
            val clamped = fraction.coerceIn(0f, 1f)
            if (clamped > 0f) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(clamped)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(100))
                            .background(barColor),
                )
            }
        }
    }
}

@Composable
internal fun CategoryRowItem(
    @DrawableRes iconRes: Int,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.5f
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIconBadge(
            iconRes = iconRes,
            containerColor = iconContainerColor.copy(alpha = iconContainerColor.alpha * alpha),
            contentColor = iconContentColor.copy(alpha = iconContentColor.alpha * alpha),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_ui_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun GroupLabel(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(title),
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun BackActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @StringRes labelRes: Int = R.string.navigate_back,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ui_back),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(labelRes))
    }
}

@Composable
internal fun EmptyProfilePromptCard(
    @StringRes body: Int,
    onSelectProfile: () -> Unit,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int = R.drawable.ic_ui_accounts,
) {
    DashboardSectionCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TonalIconBadge(iconRes = iconRes)
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        Button(
            onClick = onSelectProfile,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            Text(stringResource(R.string.dashboard_manage_profiles))
        }
    }
}

@Composable
internal fun CompactProfileBar(
    profile: ProfileRef,
    accountLabel: String,
    onSelectProfile: () -> Unit,
    enabled: Boolean = true,
    showProfileId: Boolean = false,
    onQuickSwitch: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val identityModifier =
                    if (onQuickSwitch != null && enabled) {
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onQuickSwitch)
                    } else {
                        Modifier.weight(1f)
                    }
                Row(
                    modifier = identityModifier,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (badgeContainer, badgeContent) = resolveProfileTagColors(profile.scope)
                    TonalIconBadge(
                        iconRes = R.drawable.ic_ui_shield,
                        containerColor = badgeContainer,
                        contentColor = badgeContent,
                        size = 34.dp,
                        iconSize = 18.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.name ?: stringResource(R.string.unnamed_profile),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.profiles_account, accountLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TextButton(
                    onClick = onSelectProfile,
                    enabled = enabled,
                ) {
                    Text(
                        stringResource(R.string.dashboard_manage_profiles),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = stringResource(profile.role.label()),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (showProfileId) {
                    StatusPill(
                        text = profile.scope.profileId.value,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GroupedCardItem(
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    val topRadius = if (isFirst) 20.dp else 6.dp
    val bottomRadius = if (isLast) 20.dp else 6.dp
    val shape =
        RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius,
        )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun QueryDonutChart(
    blocked: Long?,
    allowed: Long?,
    total: Long,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    strokeWidth: Dp = 12.dp,
) {
    val blockedColor = MaterialTheme.colorScheme.error
    val allowedColor = MaterialTheme.colorScheme.primary
    val otherColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val locale = LocalConfiguration.current.locales[0]
    val percentText =
        if (total > 0L && blocked != null) {
            NumberFormat
                .getPercentInstance(locale)
                .apply { maximumFractionDigits = 0 }
                .format(blocked.toDouble() / total.toDouble())
        } else {
            stringResource(R.string.home_metric_no_data)
        }
    val safeBlocked = (blocked ?: 0L).coerceAtLeast(0L)
    val safeAllowed = (allowed ?: 0L).coerceAtLeast(0L)
    val safeOther = (total - safeBlocked - safeAllowed).coerceAtLeast(0L)
    var animated by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animated = true }
    val sweepProgress by animateFloatAsState(
        targetValue = if (animated) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "donutSweep",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx),
            )
            if (total > 0L) {
                var startAngle = -90f
                val segments =
                    listOf(
                        safeBlocked to blockedColor,
                        safeAllowed to allowedColor,
                        safeOther to otherColor,
                    )
                segments.forEach { (value, color) ->
                    if (value > 0L) {
                        val sweep = (value.toFloat() / total.toFloat()) * 360f * sweepProgress
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                        )
                        startAngle += sweep
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentText,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.chart_blocked_share),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullScreenToolSurface(
    @StringRes titleRes: Int,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(titleRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, enabled = !busy) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ui_back),
                                contentDescription = stringResource(R.string.navigate_back),
                            )
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                content = content,
            )
        }
    }
}

@Composable
internal fun NumberedStepRow(
    stepNumber: String,
    @StringRes textRes: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.labelMedium.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

internal enum class MascotMood { HAPPY, CALM, CURIOUS }

@Composable
internal fun DnsShieldArtwork(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    mood: MascotMood = MascotMood.HAPPY,
) {
    val outerRing = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val midRing = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
    val dotPrimary = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val dotTertiary = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
    val bodyTop = Color.White
    val bodyBottom = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
    val shadowColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
    val outlineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val eyeColor = Color(0xFF1A2742)
    val blushColor = Color(0xA6FF9BAE)
    val glossColor = Color(0x99FFFFFF)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val radius = minOf(w, h) / 2f
        val center = Offset(w / 2f, h / 2f)

        // Tonal radar rings & orbital dots
        drawCircle(color = outerRing, radius = radius, center = center)
        drawCircle(color = midRing, radius = radius * 0.80f, center = center, style = Stroke(width = (w * 0.024f)))
        drawCircle(
            color = dotPrimary,
            radius = radius * 0.075f,
            center = Offset(center.x + radius * 0.74f, center.y - radius * 0.34f),
        )
        drawCircle(
            color = dotTertiary,
            radius = radius * 0.06f,
            center = Offset(center.x - radius * 0.68f, center.y + radius * 0.42f),
        )

        // Normalized helper mapping 0..108 coordinates onto the centered mascot box
        val scale = minOf(w, h) / 96f
        val ox = center.x - 54f * scale
        val oy = center.y - 54f * scale

        fun sx(x: Float) = ox + x * scale

        fun sy(y: Float) = oy + y * scale

        fun buildShieldPath(yOffset: Float = 0f): Path =
            Path().apply {
                moveTo(sx(54f), sy(25f + yOffset))
                cubicTo(sx(64f), sy(25f + yOffset), sx(73f), sy(28f + yOffset), sx(79f), sy(32f + yOffset))
                cubicTo(sx(81f), sy(33.5f + yOffset), sx(82f), sy(36f + yOffset), sx(82f), sy(39f + yOffset))
                cubicTo(sx(82f), sy(61f + yOffset), sx(70f), sy(75f + yOffset), sx(56.5f), sy(82.5f + yOffset))
                cubicTo(sx(55f), sy(83.3f + yOffset), sx(53f), sy(83.3f + yOffset), sx(51.5f), sy(82.5f + yOffset))
                cubicTo(sx(38f), sy(75f + yOffset), sx(26f), sy(61f + yOffset), sx(26f), sy(39f + yOffset))
                cubicTo(sx(26f), sy(36f + yOffset), sx(27f), sy(33.5f + yOffset), sx(29f), sy(32f + yOffset))
                cubicTo(sx(35f), sy(28f + yOffset), sx(44f), sy(25f + yOffset), sx(54f), sy(25f + yOffset))
                close()
            }

        // Soft drop shadow & shield body
        drawPath(path = buildShieldPath(yOffset = 3.2f), color = shadowColor)
        val shieldPath = buildShieldPath()
        drawPath(
            path = shieldPath,
            brush = Brush.verticalGradient(colors = listOf(bodyTop, bodyBottom), startY = sy(25f), endY = sy(83f)),
        )
        drawPath(
            path = shieldPath,
            color = outlineColor,
            style = Stroke(width = 1.6f * scale, join = StrokeJoin.Round),
        )

        // Subtle inner top gloss arc
        val glossPath =
            Path().apply {
                moveTo(sx(34f), sy(37.5f))
                cubicTo(sx(40f), sy(33.2f), sx(47f), sy(30.8f), sx(54f), sy(30.8f))
                cubicTo(sx(60f), sy(30.8f), sx(66f), sy(32.5f), sx(71f), sy(35.6f))
            }
        drawPath(
            path = glossPath,
            color = glossColor,
            style = Stroke(width = 3.0f * scale, cap = StrokeCap.Round),
        )

        // Soft coral blush cheeks
        drawOval(
            color = blushColor,
            topLeft = Offset(sx(32.7f), sy(55.3f)),
            size = Size(7.6f * scale, 4.4f * scale),
        )
        drawOval(
            color = blushColor,
            topLeft = Offset(sx(67.7f), sy(55.3f)),
            size = Size(7.6f * scale, 4.4f * scale),
        )

        when (mood) {
            MascotMood.HAPPY -> {
                // Sparkling round eyes
                drawCircle(color = eyeColor, radius = 4.3f * scale, center = Offset(sx(43.5f), sy(51f)))
                drawCircle(color = Color.White, radius = 1.5f * scale, center = Offset(sx(42.0f), sy(49.4f)))
                drawCircle(color = Color.White, radius = 0.7f * scale, center = Offset(sx(45.0f), sy(52.3f)))
                drawCircle(color = eyeColor, radius = 4.3f * scale, center = Offset(sx(64.5f), sy(51f)))
                drawCircle(color = Color.White, radius = 1.5f * scale, center = Offset(sx(63.0f), sy(49.4f)))
                drawCircle(color = Color.White, radius = 0.7f * scale, center = Offset(sx(66.0f), sy(52.3f)))
                // Cute u smile
                val smilePath =
                    Path().apply {
                        moveTo(sx(49.5f), sy(57.5f))
                        cubicTo(sx(51.2f), sy(61.6f), sx(56.8f), sy(61.6f), sx(58.5f), sy(57.5f))
                    }
                drawPath(
                    path = smilePath,
                    color = eyeColor,
                    style = Stroke(width = 2.8f * scale, cap = StrokeCap.Round),
                )
            }
            MascotMood.CALM -> {
                // Happy curved ^ ^ eyes
                val leftEye =
                    Path().apply {
                        moveTo(sx(39.3f), sy(52.2f))
                        cubicTo(sx(41.2f), sy(47.4f), sx(45.8f), sy(47.4f), sx(47.7f), sy(52.2f))
                    }
                val rightEye =
                    Path().apply {
                        moveTo(sx(60.3f), sy(52.2f))
                        cubicTo(sx(62.2f), sy(47.4f), sx(66.8f), sy(47.4f), sx(68.7f), sy(52.2f))
                    }
                drawPath(path = leftEye, color = eyeColor, style = Stroke(width = 2.9f * scale, cap = StrokeCap.Round))
                drawPath(path = rightEye, color = eyeColor, style = Stroke(width = 2.9f * scale, cap = StrokeCap.Round))
                val smilePath =
                    Path().apply {
                        moveTo(sx(49.5f), sy(57.5f))
                        cubicTo(sx(51.2f), sy(61.2f), sx(56.8f), sy(61.2f), sx(58.5f), sy(57.5f))
                    }
                drawPath(
                    path = smilePath,
                    color = eyeColor,
                    style = Stroke(width = 2.7f * scale, cap = StrokeCap.Round),
                )
            }
            MascotMood.CURIOUS -> {
                // Wide curious eyes + tiny o mouth
                drawCircle(color = eyeColor, radius = 4.5f * scale, center = Offset(sx(43.5f), sy(50.5f)))
                drawCircle(color = Color.White, radius = 1.6f * scale, center = Offset(sx(42.2f), sy(48.9f)))
                drawCircle(color = eyeColor, radius = 4.5f * scale, center = Offset(sx(64.5f), sy(50.5f)))
                drawCircle(color = Color.White, radius = 1.6f * scale, center = Offset(sx(63.2f), sy(48.9f)))
                drawCircle(
                    color = eyeColor,
                    radius = 2.4f * scale,
                    center = Offset(sx(54f), sy(59.2f)),
                    style = Stroke(width = 2.2f * scale),
                )
            }
        }
    }
}

@Composable
internal fun EmptyStateCard(
    @DrawableRes iconRes: Int,
    @StringRes titleRes: Int,
    modifier: Modifier = Modifier,
    @StringRes subtitleRes: Int? = null,
    showArtwork: Boolean = false,
    mascotMood: MascotMood = MascotMood.HAPPY,
) {
    DashboardSectionCard(modifier = modifier, contentPadding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showArtwork) {
                DnsShieldArtwork(size = 68.dp, mood = mascotMood)
            } else {
                TonalIconBadge(
                    iconRes = iconRes,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 52.dp,
                    iconSize = 24.dp,
                )
            }
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (subtitleRes != null) {
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun LoadingSkeletonCard(
    modifier: Modifier = Modifier,
    rows: Int = 3,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(animation = tween(850), repeatMode = RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    val barColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulse)
    DashboardSectionCard(modifier = modifier) {
        repeat(rows) { index ->
            val widthFraction = if (index == rows - 1) 0.55f else 0.9f
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(widthFraction)
                        .height(14.dp)
                        .clip(RoundedCornerShape(100))
                        .background(barColor),
            )
        }
    }
}

@Composable
internal fun DonutLegendRow(
    blocked: Long?,
    allowed: Long?,
    total: Long,
    modifier: Modifier = Modifier,
) {
    val safeBlocked = (blocked ?: 0L).coerceAtLeast(0L)
    val safeAllowed = (allowed ?: 0L).coerceAtLeast(0L)
    val safeOther = (total - safeBlocked - safeAllowed).coerceAtLeast(0L)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = NumberFormat.getIntegerInstance(locale)
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LegendDotItem(
            color = MaterialTheme.colorScheme.error,
            label = stringResource(R.string.chart_blocked_share),
            value = if (blocked != null) formatter.format(safeBlocked) else stringResource(R.string.home_metric_no_data),
        )
        LegendDotItem(
            color = MaterialTheme.colorScheme.primary,
            label = stringResource(R.string.home_metric_allowed),
            value = if (allowed != null) formatter.format(safeAllowed) else stringResource(R.string.home_metric_no_data),
        )
        if (safeOther > 0L) {
            LegendDotItem(
                color = MaterialTheme.colorScheme.tertiary,
                label = stringResource(R.string.chart_other),
                value = formatter.format(safeOther),
            )
        }
    }
}

@Composable
private fun LegendDotItem(
    color: Color,
    label: String,
    value: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            text = "$label · $value",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun InitialAvatarBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 38.dp,
) {
    val initial =
        text
            .trim()
            .firstOrNull()
            ?.uppercaseChar()
            ?.toString() ?: "?"
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}
