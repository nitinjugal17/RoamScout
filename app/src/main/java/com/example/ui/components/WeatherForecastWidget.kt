package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.WeatherForecastEntity
import com.example.data.model.DistanceUnit
import com.example.data.remote.WeatherClient
import com.example.ui.Formatters
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.PositiveEmeraldContainer
import com.example.ui.theme.WarningGold
import com.example.ui.theme.WarningGoldContainer
import com.example.ui.theme.positiveContainerColor
import com.example.ui.theme.positiveContentColor
import com.example.ui.theme.warningContainerColor
import com.example.ui.theme.warningContentColor
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact 5-day offline-cached weather forecast card for the Trip Dashboard.
 * Lets travelers tap any day to read outdoor sightseeing & dining tips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherForecastWidget(
    areaLabel: String,
    forecastDays: List<WeatherForecastEntity>,
    distanceUnit: DistanceUnit,
    isOffline: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val useFahrenheit = distanceUnit == DistanceUnit.MI
    var selectedIdx by remember(forecastDays.firstOrNull()?.areaKey) { mutableIntStateOf(0) }
    val safeSelectedIdx = selectedIdx.coerceIn(0, (forecastDays.size - 1).coerceAtLeast(0))
    val selectedDay = forecastDays.getOrNull(safeSelectedIdx)
    val lastFetchedAt = forecastDays.maxOfOrNull { it.fetchedAt } ?: 0L

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("weather_forecast_widget")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "5-Day Weather",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (forecastDays.isNotEmpty()) {
                            Surface(
                                color = if (isOffline) warningContainerColor() else positiveContainerColor(),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOffline) Icons.Rounded.CloudOff else Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = if (isOffline) warningContentColor() else positiveContentColor(),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = if (isOffline) "Offline cache" else "Cached",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOffline) warningContentColor() else positiveContentColor()
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(forecastDays.firstOrNull()?.locationLabel?.ifBlank { areaLabel } ?: areaLabel)
                            if (lastFetchedAt > 0L) {
                                append(" · ")
                                append(Formatters.relativeTime(lastFetchedAt))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing && !isOffline,
                    modifier = Modifier.testTag("weather_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh 5-day weather forecast",
                            tint = if (isOffline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (forecastDays.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isOffline) {
                                "No cached weather for $areaLabel yet. Go online briefly to save a 5-day forecast."
                            } else {
                                "Cache a 5-day forecast for $areaLabel to plan outdoor sights and patio dining offline."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (!isOffline) {
                            OutlinedButton(
                                onClick = onRefresh,
                                enabled = !isRefreshing,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("weather_load_button")
                            ) {
                                Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isRefreshing) "Loading..." else "Load 5-Day Forecast")
                            }
                        }
                    }
                }
            } else {
                // 5-day horizontal row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    forecastDays.forEachIndexed { idx, day ->
                        val isSelected = idx == safeSelectedIdx
                        val iconInfo = weatherIconForCode(day.weatherCode)
                        val shortLabel = remember(day.dateIso, idx) {
                            formatShortDayLabel(day.dateIso, idx)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            else BorderStroke(1.dp, Color.Transparent),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedIdx = idx }
                                .testTag("weather_day_card_$idx")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (day.isOutdoorIdeal) PositiveEmerald else WarningGold)
                                    )
                                }

                                Icon(
                                    imageVector = iconInfo.first,
                                    contentDescription = day.conditionLabel,
                                    tint = iconInfo.second,
                                    modifier = Modifier.size(22.dp)
                                )

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "${WeatherClient.formatTemp(day.tempMaxC, useFahrenheit)}/${WeatherClient.formatTemp(day.tempMinC, useFahrenheit)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.WaterDrop,
                                            contentDescription = "Precipitation chance",
                                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = "${day.precipProbPercent}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Selected day outdoor sight / dining advice banner
                AnimatedVisibility(visible = selectedDay != null) {
                    selectedDay?.let { day ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = if (day.isOutdoorIdeal) positiveContainerColor() else warningContainerColor(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weather_planning_tip")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${formatLongDayLabel(day.dateIso, safeSelectedIdx)} · ${day.conditionLabel}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (day.isOutdoorIdeal) positiveContentColor() else warningContentColor()
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Air,
                                            contentDescription = "Wind speed",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        val windLabel = if (useFahrenheit) {
                                            "${(day.windMaxKmh * 0.621371).roundToInt()} mph"
                                        } else {
                                            "${day.windMaxKmh.roundToInt()} km/h"
                                        }
                                        Text(
                                            text = windLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = day.planningTip,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun weatherIconForCode(code: Int): Pair<ImageVector, Color> = when {
    code == 0 -> Icons.Rounded.WbSunny to Color(0xFFD97706) // Crisp amber sun
    code in 1..2 -> Icons.Rounded.WbCloudy to Color(0xFF0284C7) // Soft sky cloud
    code == 3 || code in 45..48 -> Icons.Rounded.Cloud to Color(0xFF64748B) // Neutral slate
    code in 51..57 -> Icons.Rounded.Grain to Color(0xFF0D9488) // Teal drizzle
    code in 61..67 || code in 80..82 -> Icons.Rounded.Umbrella to Color(0xFF0369A1) // Ocean rain
    code in 71..77 || code in 85..86 -> Icons.Rounded.AcUnit to Color(0xFF0891B2) // Crisp frost
    code >= 95 -> Icons.Rounded.Thunderstorm to Color(0xFF6D28D9) // Storm violet
    else -> Icons.Rounded.WbCloudy to Color(0xFF0D9488)
}

private fun formatShortDayLabel(dateIso: String, index: Int): String {
    if (index == 0) return "Today"
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = SimpleDateFormat("EEE", Locale.getDefault())
        parser.parse(dateIso)?.let { out.format(it) } ?: "Day ${index + 1}"
    }.getOrDefault("Day ${index + 1}")
}

private fun formatLongDayLabel(dateIso: String, index: Int): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val out = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val formatted = parser.parse(dateIso)?.let { out.format(it) } ?: dateIso
        if (index == 0) "Today ($formatted)" else formatted
    }.getOrDefault(dateIso)
}
