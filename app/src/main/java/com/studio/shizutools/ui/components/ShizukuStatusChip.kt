package com.studio.shizutools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.studio.shizutools.ui.theme.adaptiveStatusGreen
import com.studio.shizutools.ui.theme.adaptiveStatusRed

@Composable
fun ShizukuStatusChip(
    isRunning: Boolean,
    hasPermission: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOk = isRunning && hasPermission
    val statusColor = when {
        isOk -> adaptiveStatusGreen()
        isRunning -> MaterialTheme.colorScheme.tertiary
        else -> adaptiveStatusRed()
    }
    val statusIcon = when {
        isOk -> Icons.Rounded.VerifiedUser
        isRunning -> Icons.Rounded.GppMaybe
        else -> Icons.Rounded.GppBad
    }
    val statusDescription = when {
        isOk -> "Shizuku service active"
        isRunning -> "Shizuku permission needed"
        else -> "Shizuku service offline"
    }

    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("shizuku_status_chip")
    ) {
        Surface(
            modifier = Modifier.size(26.dp),
            shape = CircleShape,
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = statusDescription,
                    tint = statusColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
