package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MapLibrary
import com.example.data.RealWorldMap
import com.example.data.UiState
import com.example.data.UserProfile

@Composable
fun DeployScreen(
    profileState: UiState<UserProfile?>,
    selectedMapId: String,
    onSelectMap: (String) -> Unit,
    onQuickDrop: (String) -> Unit,
    onOpenSquad: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = (profileState as? UiState.Success)?.data
    val accent = Color(profile?.equippedAccentHex ?: 0xFF38BDF8L)

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        // Header + Operator Stats
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "ATLAS OPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Choose Drop Zone",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = stringResource(R.string.sign_out),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Compact Operator Stat Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.2f))
                            .border(2.dp, accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = (profile?.callsign?.take(1) ?: "A").uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = accent,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = profile?.callsign ?: "Operator",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${profile?.totalScore ?: 0} XP  ·  ${profile?.tagsCount ?: 0} Tags  ·  ${profile?.merchFound ?: 0} Merch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Real-World Coastal Location Cards
        items(MapLibrary.allMaps, key = { it.id }) { map ->
            val selected = map.id == selectedMapId
            LocationDropCard(
                map = map,
                isSelected = selected,
                onSelect = { onSelectMap(map.id) },
                onQuickDrop = { onQuickDrop(map.id) },
                onInviteSquad = {
                    onSelectMap(map.id)
                    onOpenSquad()
                },
            )
        }
    }
}

@Composable
private fun LocationDropCard(
    map: RealWorldMap,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onQuickDrop: () -> Unit,
    onInviteSquad: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val accent = Color(map.accentHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = shape,
            )
            .clickable(onClick = onSelect)
            .testTag("map_card_${map.id}"),
    ) {
        // Stylized top-down map preview canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sx = size.width / map.worldSize
                val sy = size.height / map.worldSize
                drawRect(Color(map.waterDeepHex))
                for (z in map.sandZones) {
                    drawRect(Color(map.waterShallowHex), Offset((z.x - 65f) * sx, (z.y - 65f) * sy), Size((z.w + 130f) * sx, (z.h + 130f) * sy))
                }
                for (z in map.sandZones) {
                    drawRect(Color(map.sandHex), Offset(z.x * sx, z.y * sy), Size(z.w * sx, z.h * sy))
                }
                for (z in map.landZones) {
                    drawRect(Color(map.landHex), Offset(z.x * sx, z.y * sy), Size(z.w * sx, z.h * sy))
                }
                for (b in map.bridgeZones) {
                    drawRect(Color(map.bridgeHex), Offset(b.x * sx, b.y * sy), Size(b.w * sx, b.h * sy))
                }
                for (d in map.merchSpawns) {
                    drawCircle(Color(0xFFFACC15), 5f, Offset(d.second * sx, d.third * sy))
                }
                for (lm in map.landmarks) {
                    drawCircle(Color(lm.colorHex).copy(alpha = 0.85f), 7f, Offset(lm.x * sx, lm.y * sy))
                }
            }

            // Coordinate badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = map.coordsLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }

            // Vehicles strip
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.DirectionsCar, contentDescription = "Cars", tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp))
                Icon(Icons.Outlined.Flight, contentDescription = "Helicopters", tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                Icon(Icons.Outlined.Sailing, contentDescription = "Submarines", tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
            }
        }

        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = map.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = map.country,
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = map.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onInviteSquad,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("invite_map_${map.id}"),
                ) {
                    Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Squad", maxLines = 1)
                }
                Button(
                    onClick = onQuickDrop,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF07111E),
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("deploy_map_${map.id}"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Deploy", maxLines = 1)
                }
            }
        }
    }
}
