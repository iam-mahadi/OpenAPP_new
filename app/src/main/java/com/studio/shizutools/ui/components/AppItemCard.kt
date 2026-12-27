package com.studio.shizutools.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studio.shizutools.data.repository.AppInfo
import com.studio.shizutools.ui.theme.ActiveBadgeBg
import com.studio.shizutools.ui.theme.ActiveBadgeBgDark
import com.studio.shizutools.ui.theme.ActiveBadgeText
import com.studio.shizutools.ui.theme.ActiveBadgeTextDark
import com.studio.shizutools.ui.theme.FrozenBadgeBg
import com.studio.shizutools.ui.theme.FrozenBadgeBgDark
import com.studio.shizutools.ui.theme.FrozenBadgeText
import com.studio.shizutools.ui.theme.FrozenBadgeTextDark

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppItemCard(
    appInfo: AppInfo,
    onToggleFreeze: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val iconBitmap = rememberAppIconBitmap(appInfo.packageName, isPinned = appInfo.isPinned)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { },
                onLongClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Package Name", appInfo.packageName)
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(context, "Package name copied: ${appInfo.packageName}", Toast.LENGTH_SHORT).show()
                }
            )
            .testTag("app_item_${appInfo.packageName}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            // App Icon using LruCache for zero lag
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap.asImageBitmap(),
                        contentDescription = appInfo.appName,
                        modifier = Modifier.size(36.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.AcUnit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // App details
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = appInfo.appName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    // Status badge
                    val isFrozen = appInfo.isFrozen
                    val badgeBg = if (isDark) {
                        if (isFrozen) FrozenBadgeBgDark else ActiveBadgeBgDark
                    } else {
                        if (isFrozen) FrozenBadgeBg else ActiveBadgeBg
                    }
                    val badgeText = if (isDark) {
                        if (isFrozen) FrozenBadgeTextDark else ActiveBadgeTextDark
                    } else {
                        if (isFrozen) FrozenBadgeText else ActiveBadgeText
                    }
                    val badgeLabel = if (isFrozen) "FROZEN" else "ACTIVE"

                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            color = badgeText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (appInfo.isCritical) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "GUARD",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = appInfo.packageName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Pin Toggle Button
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("btn_pin_${appInfo.packageName}")
            ) {
                Icon(
                    imageVector = if (appInfo.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (appInfo.isPinned) "Unpin" else "Pin",
                    tint = if (appInfo.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Zero-latency instant switch toggle
            Switch(
                checked = !appInfo.isFrozen,
                onCheckedChange = { onToggleFreeze() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.primary,
                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                    uncheckedThumbColor = if (isDark) FrozenBadgeTextDark else FrozenBadgeText,
                    uncheckedTrackColor = if (isDark) FrozenBadgeBgDark else FrozenBadgeBg
                ),
                modifier = Modifier.testTag("switch_freeze_${appInfo.packageName}")
            )
        }
    }
}
