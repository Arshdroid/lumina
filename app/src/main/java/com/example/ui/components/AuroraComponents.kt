package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LuminaBlueAuroraMid
import com.example.ui.theme.LuminaBlueAuroraTop
import com.example.ui.theme.LuminaPurpleAuroraMid
import com.example.ui.theme.LuminaPurpleAuroraTop
import com.example.ui.theme.LuminaVioletAccent

enum class AuroraMood {
    PURPLE,
    COBALT
}

@Composable
fun AuroraGlowBackdrop(
    mood: AuroraMood,
    isDarkTheme: Boolean = true,
    glowHeight: Dp = 430.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.background
    val topPrimary = when {
        !isDarkTheme && mood == AuroraMood.PURPLE -> Color(0xFFD9C9FF)
        !isDarkTheme && mood == AuroraMood.COBALT -> Color(0xFFC8DBFF)
        mood == AuroraMood.PURPLE -> LuminaPurpleAuroraTop
        else -> LuminaBlueAuroraTop
    }
    val topSecondary = when {
        !isDarkTheme && mood == AuroraMood.PURPLE -> Color(0xFFEDE6FF)
        !isDarkTheme && mood == AuroraMood.COBALT -> Color(0xFFE3ECFF)
        mood == AuroraMood.PURPLE -> LuminaPurpleAuroraMid
        else -> LuminaBlueAuroraMid
    }

    Box(modifier = modifier.fillMaxWidth().height(glowHeight)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft base vertical glow dissolving smoothly into OLED background
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topPrimary,
                        0.32f to topSecondary.copy(alpha = 0.88f),
                        0.72f to topSecondary.copy(alpha = 0.25f),
                        1.0f to bgColor
                    )
                )
            )
            // Subtle off-center radial bloom for depth matching reference screenshot
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        topPrimary.copy(alpha = if (isDarkTheme) 0.55f else 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(
                        x = if (mood == AuroraMood.PURPLE) size.width * 0.22f else size.width * 0.68f,
                        y = size.height * 0.14f
                    ),
                    radius = size.width * 0.85f
                ),
                center = Offset(
                    x = if (mood == AuroraMood.PURPLE) size.width * 0.22f else size.width * 0.68f,
                    y = size.height * 0.14f
                ),
                radius = size.width * 0.85f
            )
            // Final bottom fade guard so seam with black canvas is invisible
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.55f to Color.Transparent,
                        1.0f to bgColor
                    )
                )
            )
        }
    }
}

@Composable
fun AuroraTopBar(
    userName: String,
    onLeadingClick: () -> Unit,
    onProfileClick: () -> Unit,
    leadingIcon: ImageVector = Icons.Filled.Menu,
    leadingContentDescription: String = "Menu",
    leadingTestTag: String? = null,
    profileTestTag: String? = null,
    isDarkTheme: Boolean = true
) {
    val initials = remember(userName) {
        userName.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "L" }
    }
    val iconTint = if (isDarkTheme) Color.White else Color(0xFF141418)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onLeadingClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .then(if (leadingTestTag != null) Modifier.testTag(leadingTestTag) else Modifier)
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = leadingContentDescription,
                tint = iconTint,
                modifier = Modifier.size(25.dp)
            )
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .padding(end = 6.dp)
                .clip(CircleShape)
                .clickable(onClick = onProfileClick)
                .then(if (profileTestTag != null) Modifier.testTag(profileTestTag) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = if (isDarkTheme) Color(0xFF1E1A2E) else Color.White,
                border = BorderStroke(
                    1.5.dp,
                    if (isDarkTheme) Color.White.copy(alpha = 0.55f) else LuminaVioletAccent.copy(alpha = 0.5f)
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isDarkTheme) Color.White else Color(0xFF141418)
                    )
                }
            }
        }
    }
}

@Composable
fun LuminaBrandRow(
    label: String = "Lumina AI",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ViewInAr,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(26.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
