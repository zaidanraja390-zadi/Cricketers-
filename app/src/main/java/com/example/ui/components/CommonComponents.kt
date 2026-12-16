package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerRole
import com.example.data.model.TeamEntity
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.FloodlightGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PitchEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CricketFormatters {
    private val dateTimeFmt = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault())
    private val shortDateFmt = SimpleDateFormat("MMM d", Locale.getDefault())
    private val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())

    fun formatDateTime(millis: Long): String = dateTimeFmt.format(Date(millis))
    fun formatShortDate(millis: Long): String = shortDateFmt.format(Date(millis))
    fun formatTime(millis: Long): String = timeFmt.format(Date(millis))

    fun formatOvers(legalBalls: Int): String = "${legalBalls / 6}.${legalBalls % 6}"

    fun formatRunRate(runs: Int, legalBalls: Int): String {
        if (legalBalls <= 0) return "0.00"
        return String.format(Locale.US, "%.2f", (runs * 6.0) / legalBalls)
    }

    fun statusColor(status: String): Color = when (status) {
        MatchStatus.LIVE.name -> CricketCrimson
        MatchStatus.ACCEPTED.name -> PitchEmerald
        MatchStatus.PENDING.name -> FloodlightGold
        MatchStatus.NEGOTIATING.name -> Color(0xFF0284C7)
        MatchStatus.COMPLETED.name -> Color(0xFF2E7D32)
        MatchStatus.REJECTED.name, MatchStatus.CANCELLED.name -> Color(0xFF757575)
        else -> PitchEmerald
    }
}

@Composable
fun TeamCrestAvatar(
    team: TeamEntity?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = Color(team?.logoColorHex ?: 0xFF0D4A2E)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(
                Brush.linearGradient(
                    colors = listOf(bgColor, bgColor.copy(alpha = 0.78f))
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        if (!team?.logoUri.isNullOrBlank()) {
            AsyncImage(
                model = team?.logoUri,
                contentDescription = "${team?.name ?: "Team"} logo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = team?.logoInitials ?: "PP",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PlayerAvatar(
    player: PlayerEntity,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "#${player.jerseyNumber}",
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge
        )
        if (!player.photoUri.isNullOrBlank()) {
            AsyncImage(
                model = player.photoUri,
                contentDescription = "${player.name} photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
fun UserAvatar(
    name: String,
    username: String,
    avatarUri: String?,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val label = name.trim().ifBlank { username.removePrefix("@") }.ifBlank { "P" }
    val initial = label.first().uppercaseChar().toString()
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium
        )
        if (!avatarUri.isNullOrBlank()) {
            AsyncImage(
                model = avatarUri,
                contentDescription = "$label profile photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

fun persistPickedImage(context: android.content.Context, uri: android.net.Uri): String {
    val dir = java.io.File(context.filesDir, "avatars").apply { mkdirs() }
    val file = java.io.File(dir, "media_${System.currentTimeMillis()}.jpg")
    return try {
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: 0L
        if (copied > 0L && file.exists() && file.canRead() && file.length() > 0L) {
            android.net.Uri.fromFile(file).toString()
        } else {
            file.delete()
            uri.toString()
        }
    } catch (_: Exception) {
        file.delete()
        uri.toString()
    }
}

@Composable
fun LivePulseBadge(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "live_pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    Surface(
        modifier = modifier,
        color = CricketCrimson,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(Color.White)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "LIVE",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PlayerRolePill(roleString: String) {
    val role = enumValues<PlayerRole>().firstOrNull { it.name == roleString } ?: PlayerRole.BATSMAN
    val color = when (role) {
        PlayerRole.BATSMAN -> Color(0xFF1565C0)
        PlayerRole.BOWLER -> Color(0xFF6A1B9A)
        PlayerRole.ALL_ROUNDER -> PitchEmerald
        PlayerRole.WICKETKEEPER -> Color(0xFFBF360C)
    }
    StatusPill(text = role.label, color = color)
}

@Composable
fun TeamTitleWithBadge(team: TeamEntity, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = team.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (team.isVerified) {
            Icon(
                imageVector = Icons.Default.Verified,
                contentDescription = "Verified team",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SportsCricket,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(modifier = Modifier.size(4.dp))
                action()
            }
        }
    }
}
