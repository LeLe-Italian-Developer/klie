package com.revtechcompany.klie.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * Controller to trigger compact mode when user scrolls lists down,
 * and expand back after 2 seconds of inactivity.
 */
object GlassTabScrollState {
    var isCompact by mutableStateOf(false)
    private var restoreJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun onScrollActive() {
        isCompact = true
        restoreJob?.cancel()
        restoreJob = scope.launch {
            delay(2000L)
            isCompact = false
        }
    }

    fun onScrollIdle() {
        // Keeps timer running to expand after 2s
    }

    fun reset() {
        restoreJob?.cancel()
        isCompact = false
    }
}

data class GlassTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badge: Int? = null
)

@Composable
fun GlassTabBar(
    items: List<GlassTabItem>,
    currentRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = GlassTabScrollState.isCompact
) {
    val activeIndex = items.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    val barHeight by animateDpAsState(
        targetValue = if (compact) 48.dp else 64.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bar_height"
    )

    val maxWidthTarget by animateDpAsState(
        targetValue = if (compact) 230.dp else 360.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bar_width"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        // Floating glass pill bar
        BoxWithConstraints(
            modifier = Modifier
                .width(maxWidthTarget)
                .height(barHeight)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(999.dp),
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f)
                )
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(999.dp)
                )
                .padding(4.dp)
        ) {
            val totalWidth = maxWidth
            val cellWidth = totalWidth / items.size.coerceAtLeast(1)
            val lensOffset by animateDpAsState(
                targetValue = cellWidth * activeIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "glass_lens"
            )

            val innerHeight = if (compact) 40.dp else 56.dp

            // Animated sliding lens pill
            Box(
                modifier = Modifier
                    .offset(x = lensOffset)
                    .width(cellWidth)
                    .height(innerHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            )

            // Tab items row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(innerHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == activeIndex
                    val interactionSource = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(innerHeight)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                onSelect(item.route)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    modifier = Modifier.size(if (compact) 22.dp else 20.dp)
                                )
                                if (item.badge != null && item.badge > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 8.dp, y = (-4).dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (item.badge > 99) "99+" else item.badge.toString(),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (!compact) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
