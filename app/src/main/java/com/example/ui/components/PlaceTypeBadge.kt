package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class PlaceTypeStyle(
    val categoryKey: String,
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val containerColor: Color
) {
    fun colorInt(): Int = color.toArgb()
}

object PlaceTypeVisuals {
    private val tourist = PlaceTypeStyle("TOURIST", "Sight", Icons.Rounded.Place, Color(0xFF006D77), Color(0xFFD5F0F2))
    private val food = PlaceTypeStyle("FOOD", "Dining", Icons.Rounded.Restaurant, Color(0xFFC2640A), Color(0xFFFDEBD2))
    private val washroom = PlaceTypeStyle("WASHROOM", "Washroom", Icons.Rounded.Wc, Color(0xFF3949AB), Color(0xFFE3E7FA))
    private val fuel = PlaceTypeStyle("FUEL", "Fuel & EV", Icons.Rounded.LocalGasStation, Color(0xFFC62828), Color(0xFFFCE2E2))
    private val ev = PlaceTypeStyle("EV", "EV Charge", Icons.Rounded.EvStation, Color(0xFF00796B), Color(0xFFD6F2EE))
    private val restArea = PlaceTypeStyle("REST_AREA", "Rest Area", Icons.Rounded.Park, Color(0xFF2E7D32), Color(0xFFDDF3DF))
    private val shopping = PlaceTypeStyle("SHOPPING", "Break Shop", Icons.Rounded.ShoppingBag, Color(0xFF6A1B9A), Color(0xFFF1E2FA))
    private val medical = PlaceTypeStyle("MEDICAL", "Medical", Icons.Rounded.LocalHospital, Color(0xFFD84315), Color(0xFFFDE4DC))
    private val parking = PlaceTypeStyle("PARKING", "Parking", Icons.Rounded.LocalParking, Color(0xFF455A64), Color(0xFFE3EBEF))

    val pitStopCategories = setOf("WASHROOM", "FUEL", "REST_AREA", "SHOPPING", "MEDICAL", "PARKING")

    fun forPlace(category: String, subType: String = ""): PlaceTypeStyle {
        val cat = category.uppercase()
        val sub = subType.lowercase()
        return when {
            cat == "WASHROOM" || sub.contains("toilet") || sub.contains("washroom") || sub.contains("restroom") -> washroom
            cat == "FUEL" && (sub.contains("ev") || sub.contains("charg")) -> ev
            cat == "FUEL" || sub.contains("fuel") || sub.contains("gas") -> fuel
            cat == "REST_AREA" || sub.contains("rest area") || sub.contains("picnic") || sub.contains("service") -> restArea
            cat == "SHOPPING" || sub.contains("convenience") || sub.contains("grocery") || sub.contains("market") -> shopping
            cat == "MEDICAL" || sub.contains("pharmacy") || sub.contains("clinic") || sub.contains("hospital") -> medical
            cat == "PARKING" || sub.contains("parking") -> parking
            cat == "FOOD" -> food
            else -> tourist
        }
    }

    fun allLegendEntries(): List<PlaceTypeStyle> = listOf(
        tourist, food, washroom, fuel, restArea, shopping, medical, parking
    )

    fun isPitStop(category: String): Boolean = category.uppercase() in pitStopCategories
}

@Composable
fun PlaceTypeBadge(
    category: String,
    subType: String = "",
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val style = PlaceTypeVisuals.forPlace(category, subType)
    Surface(
        color = style.containerColor,
        shape = RoundedCornerShape(if (compact) 6.dp else 8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = style.label,
                tint = style.color,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp)
            )
            Text(
                text = if (subType.isNotBlank() && !compact) subType else style.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = style.color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PlaceTypeDot(
    category: String,
    label: String? = null,
    modifier: Modifier = Modifier
) {
    val style = PlaceTypeVisuals.forPlace(category)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(style.color)
        )
        if (label != null) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}
