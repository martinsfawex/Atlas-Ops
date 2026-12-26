package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MerchCatalog
import com.example.data.MerchItem
import com.example.data.UiState
import com.example.data.UserProfile

@Composable
fun MerchScreen(
    profileState: UiState<UserProfile?>,
    onEquipMerch: (String) -> Unit,
    onUpdateCallsign: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val profile = (profileState as? UiState.Success)?.data
    val unlocked = profile?.unlockedMerchIds ?: listOf("neon_jacket")
    val equippedId = profile?.equippedSkinId ?: "neon_jacket"

    var showCallsignDialog by remember { mutableStateOf(false) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.merch_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = stringResource(R.string.merch_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = { showCallsignDialog = true },
                    modifier = Modifier.testTag("edit_callsign_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit callsign",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item(span = { GridItemSpan(2) }) {
            Text(
                text = "Unlocked ${unlocked.size} of ${MerchCatalog.items.size} drops. Collect golden Merch crates inside any real-world bay to unlock gear visible to your online squad.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        items(MerchCatalog.items, key = { it.id }) { merch ->
            val isUnlocked = merch.id in unlocked
            val isEquipped = merch.id == equippedId
            MerchCard(
                item = merch,
                isUnlocked = isUnlocked,
                isEquipped = isEquipped,
                onEquip = { onEquipMerch(merch.id) },
            )
        }
    }

    if (showCallsignDialog) {
        var draft by remember(profile?.callsign) { mutableStateOf(profile?.callsign ?: "Agent") }
        AlertDialog(
            onDismissRequest = { showCallsignDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Operator Callsign") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(24) },
                    singleLine = true,
                    placeholder = { Text("2-24 characters") },
                    modifier = Modifier.testTag("callsign_input"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draft.trim().length >= 2) {
                            onUpdateCallsign(draft)
                            showCallsignDialog = false
                        }
                    },
                    modifier = Modifier.testTag("callsign_save_button"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallsignDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MerchCard(
    item: MerchItem,
    isUnlocked: Boolean,
    isEquipped: Boolean,
    onEquip: () -> Unit,
) {
    val accent = Color(item.accentHex)
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = if (isEquipped) 2.dp else 0.75.dp,
                color = if (isEquipped) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = shape,
            )
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (isUnlocked) 0.22f else 0.08f))
                .border(2.dp, accent.copy(alpha = if (isUnlocked) 1f else 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isUnlocked) Icons.Outlined.Checkroom else Icons.Outlined.Lock,
                contentDescription = item.name,
                tint = if (isUnlocked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = item.rarity.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.slot,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))

        when {
            isEquipped -> {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("merch_equipped_${item.id}"),
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.merch_equipped), color = accent, maxLines = 1)
                }
            }
            isUnlocked -> {
                Button(
                    onClick = onEquip,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF07111E),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("merch_equip_${item.id}"),
                ) {
                    Text(stringResource(R.string.merch_equip), maxLines = 1)
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.merch_locked),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
