package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ViewTrackColors
import com.example.util.AndroidIntents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object SubscriptionSupport {
    const val SUPPORT_PHONE = "0755595489"
    const val SUPPORT_EMAIL = "2026.viewtrack@gmail.com"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    const val WARNING_THRESHOLD_MS = 14L * DAY_MS

    fun formatAccessUntilDate(expMs: Long): String {
        return runCatching {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(expMs))
        }.getOrElse { Date(expMs).toString() }
    }

    fun buildExpiryWarningMessage(plan: String, remainingMs: Long): String {
        val days = (max(0L, remainingMs) / DAY_MS).toInt()
        val whenLabel = when (days) {
            0 -> "today"
            1 -> "in 1 day"
            else -> "in $days days"
        }
        return if (plan.equals("trial", ignoreCase = true)) {
            "Your free trial ends $whenLabel. Contact $SUPPORT_PHONE to subscribe."
        } else {
            "Your subscription ends $whenLabel. Contact $SUPPORT_PHONE to renew."
        }
    }
}

@Composable
fun SubscriptionVerifyingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 4.dp,
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(28.dp)
            ) {
                val isDark = LocalIsDarkTheme.current
                Image(
                    painter = painterResource(
                        id = if (isDark) R.drawable.viewtrack_logo_dark else R.drawable.viewtrack_logo_light
                    ),
                    contentDescription = "ViewTrack",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Verifying your subscription...",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Text(
                    text = "Checking account access with ViewTrack.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun SubscriptionBlockedScreen(
    isNetworkBlocked: Boolean,
    isChecking: Boolean,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val accent = if (isNetworkBlocked) ViewTrackColors.WarningAmber else ViewTrackColors.ParkedRed

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accent.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isNetworkBlocked) Icons.Filled.WifiOff else Icons.Filled.Security,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "VIEWTRACK ACCESS",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isNetworkBlocked) "Connection Required" else "Subscription Inactive",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }

                Text(
                    text = if (isNetworkBlocked) {
                        "Can't verify your subscription. Check your internet connection."
                    } else {
                        "Your subscription has expired or hasn't been activated."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    AndroidIntents.callPhone(context, SubscriptionSupport.SUPPORT_PHONE)
                                }
                                .testTag("subscription_call_support")
                        ) {
                            Icon(
                                Icons.Filled.Phone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Phone: ${SubscriptionSupport.SUPPORT_PHONE}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    AndroidIntents.sendEmail(
                                        context,
                                        SubscriptionSupport.SUPPORT_EMAIL,
                                        "ViewTrack Subscription"
                                    )
                                }
                                .testTag("subscription_email_support")
                        ) {
                            Icon(
                                Icons.Filled.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Email: ${SubscriptionSupport.SUPPORT_EMAIL}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onRetry,
                        enabled = !isChecking,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("subscription_retry_button")
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isNetworkBlocked) "Try again" else "Check again")
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isChecking,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("subscription_signout_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Sign out")
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionWarningBanner(
    plan: String,
    remainingMs: Long,
    modifier: Modifier = Modifier,
    inlineCard: Boolean = false
) {
    if (remainingMs <= 0 || remainingMs > SubscriptionSupport.WARNING_THRESHOLD_MS) return
    val context = LocalContext.current
    var contactOpen by remember { mutableStateOf(false) }
    val message = remember(plan, remainingMs) {
        SubscriptionSupport.buildExpiryWarningMessage(plan, remainingMs)
    }

    val shape = if (inlineCard) RoundedCornerShape(12.dp) else RoundedCornerShape(999.dp)
    val bgColor = if (inlineCard) ViewTrackColors.WarningAmber.copy(alpha = 0.14f) else Color.Transparent

    Surface(
        color = bgColor,
        shape = shape,
        border = BorderStroke(1.dp, ViewTrackColors.WarningAmber.copy(alpha = 0.55f)),
        modifier = modifier
            .clip(shape)
            .clickable { contactOpen = true }
            .testTag(if (inlineCard) "settings_subscription_warning_banner" else "subscription_warning_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (inlineCard) Arrangement.Start else Arrangement.Center,
            modifier = Modifier.padding(
                horizontal = if (inlineCard) 12.dp else 10.dp,
                vertical = if (inlineCard) 10.dp else 3.dp
            )
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Subscription expiry warning",
                tint = ViewTrackColors.WarningAmber,
                modifier = Modifier.size(if (inlineCard) 18.dp else 14.dp)
            )
            Spacer(Modifier.width(if (inlineCard) 8.dp else 5.dp))
            Text(
                text = message,
                style = if (inlineCard) {
                    MaterialTheme.typography.bodySmall
                } else {
                    MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 13.sp)
                },
                fontWeight = if (inlineCard) FontWeight.Medium else FontWeight.SemiBold,
                color = if (inlineCard) MaterialTheme.colorScheme.onSurface else ViewTrackColors.WarningAmber,
                maxLines = if (inlineCard) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (inlineCard) TextAlign.Start else TextAlign.Center
            )
        }
    }

    if (contactOpen) {
        AlertDialog(
            onDismissRequest = { contactOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Renew or Subscribe", style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            AndroidIntents.callPhone(context, SubscriptionSupport.SUPPORT_PHONE)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Call ${SubscriptionSupport.SUPPORT_PHONE}")
                    }
                    OutlinedButton(
                        onClick = {
                            AndroidIntents.sendEmail(
                                context,
                                SubscriptionSupport.SUPPORT_EMAIL,
                                "ViewTrack Renewal"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = SubscriptionSupport.SUPPORT_EMAIL,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contactOpen = false }) {
                    Text("Close")
                }
            }
        )
    }
}
