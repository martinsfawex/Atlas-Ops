package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- FIRESTORE DATA MODELS (1:1 parity with firestore.rules) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Agent",
    val totalScore: Long = 0L,
    val tagsCount: Long = 0L,
    val merchFound: Long = 0L,
    val unlockedMerchIds: List<String> = listOf("neon_jacket"),
    val equippedSkinId: String = "neon_jacket",
    val equippedAccentHex: Long = 0xFF38BDF8L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val roomCode: String = "",
    val mapId: String = "miami_bay",
    val status: String = "LOBBY",
    val openJoin: Boolean = true,
    val maxPlayers: Long = 6L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PlayerPresence(
    @DocumentId val id: String = "",
    val playerUid: String = "",
    val roomCode: String = "",
    val callsign: String = "Agent",
    val x: Double = 900.0,
    val y: Double = 900.0,
    val heading: Double = 0.0,
    val mode: String = "FOOT",
    val hp: Long = 100L,
    val shield: Long = 100L,
    val score: Long = 0L,
    val accentHex: Long = 0xFF38BDF8L,
    val emote: String = "",
    val emoteSeq: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DropClaim(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val merchId: String = "",
    val claimedByUid: String = "",
    val claimedByCallsign: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val claimedAt: Timestamp? = null,
)

// --- GAME DOMAIN MODELS ---

enum class OperatorMode(val label: String) {
    FOOT("ON FOOT"),
    SWIM("SWIMMING"),
    DIVE("DIVING"),
    CAR("DRIVING"),
    HELI("PILOTING"),
    SUB("SUBMERGED");

    companion object {
        fun safeParse(raw: String): OperatorMode =
            entries.firstOrNull { it.name == raw } ?: FOOT
    }
}

enum class VehicleType(val label: String) {
    CAR("Sports Car"),
    HELI("Helicopter"),
    SUB("Submarine"),
}

enum class TerrainKind {
    DEEP_WATER,
    SHALLOW_WATER,
    SAND,
    LAND,
    ROAD,
    BRIDGE,
    HELIPAD,
}

enum class GameEmote(val symbol: String, val label: String) {
    WAVE("WAVE", "Wave"),
    GO("GO!", "Let's Go"),
    GG("GG", "Nice Shot"),
    LOOT("DROP!", "Merch Here"),
}

data class MerchItem(
    val id: String,
    val name: String,
    val slot: String,
    val rarity: String,
    val accentHex: Long,
    val badgeColorHex: Long,
    val description: String,
)

object MerchCatalog {
    val items: List<MerchItem> = listOf(
        MerchItem("neon_jacket", "Cyan Pulse Jacket", "Jacket", "Standard", 0xFF38BDF8L, 0xFF0EA5E9L, "Standard issue coastal ops windbreaker."),
        MerchItem("harbor_cap", "Harbor Squad Cap", "Headgear", "Common", 0xFF34D399L, 0xFF10B981L, "Breathable salt-spray snapback from Miami docks."),
        MerchItem("golden_drift", "Solar Drift Hoodie", "Jacket", "Rare", 0xFFF59E0BL, 0xFFD97706L, "Sunburst fleece worn by Bay Bridge racers."),
        MerchItem("abyss_diver", "Abyss Diver Suit", "Suit", "Rare", 0xFF818CF8L, 0xFF6366F1L, "Deep-trench thermal weave with sonar trim."),
        MerchItem("tokyo_holo", "Tokyo Holo Pack", "Backpack", "Epic", 0xFFFB7185L, 0xFFE11D48L, "Iridescent messenger pack dropped at Odaiba."),
        MerchItem("skyline_wings", "Skyline Pilot Wings", "Emblem", "Epic", 0xFFFACC15L, 0xFFEAB308L, "Forged crest for rooftop helicopter drops."),
        MerchItem("coral_surf", "Coral Reef Tee", "Shirt", "Common", 0xFF2DD4BFL, 0xFF14B8A6L, "Lightweight beachwear from Sydney Cove."),
        MerchItem("titan_visor", "Titanium Visor", "Headgear", "Legendary", 0xFFE2E8F0L, 0xFF94A3B8L, "Mirror-tinted HUD visor from Alcatraz Pier."),
    )

    fun byId(id: String): MerchItem = items.firstOrNull { it.id == id } ?: items.first()
}

data class RectZone(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val colorHex: Long = 0xFF334155L,
    val label: String = "",
)

data class LandmarkRing(
    val x: Float,
    val y: Float,
    val radius: Float,
    val colorHex: Long,
    val label: String,
    val isHelipad: Boolean = false,
)

data class BoostPad(
    val id: String,
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float,
)

data class WorldVehicle(
    val id: String,
    val type: VehicleType,
    var x: Float,
    var y: Float,
    var heading: Float = 0f,
    var hp: Int = 100,
    var submerged: Boolean = false,
    var occupiedByLocal: Boolean = false,
    var rotorAngle: Float = 0f,
)

data class MerchDropSpot(
    val id: String,
    val x: Float,
    val y: Float,
    val merchId: String,
    val isUnderwater: Boolean = false,
    var collected: Boolean = false,
    var bobPhase: Float = 0f,
)

data class SupplyCrate(
    val id: String,
    val x: Float,
    val y: Float,
    val isShield: Boolean,
    var cooldown: Float = 0f,
)

data class BotOperator(
    val id: String,
    val name: String,
    var x: Float,
    var y: Float,
    var heading: Float,
    var hp: Int = 80,
    val maxHp: Int = 80,
    var patrolOriginX: Float,
    var patrolOriginY: Float,
    var patrolAngle: Float,
    var fireTimer: Float,
    var mode: OperatorMode,
    val accentHex: Long,
    var respawnTimer: Float = 0f,
)

data class Projectile(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val colorHex: Long,
    val damage: Int,
    val radius: Float,
    var life: Float,
    val fromLocal: Boolean,
    val isTorpedo: Boolean = false,
    val isRocket: Boolean = false,
)

data class Particle(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val size: Float,
    val colorHex: Long,
    var life: Float,
    val maxLife: Float,
)

data class FloatingCallout(
    var x: Float,
    var y: Float,
    val text: String,
    val colorHex: Long,
    var life: Float,
    val maxLife: Float,
)
