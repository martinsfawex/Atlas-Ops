package com.example.game

import com.example.data.BotOperator
import com.example.data.FloatingCallout
import com.example.data.GameEmote
import com.example.data.MerchCatalog
import com.example.data.MerchDropSpot
import com.example.data.OperatorMode
import com.example.data.Particle
import com.example.data.PlayerPresence
import com.example.data.Projectile
import com.example.data.RealWorldMap
import com.example.data.SupplyCrate
import com.example.data.TerrainKind
import com.example.data.VehicleType
import com.example.data.WorldVehicle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class HudSnapshot(
    val hp: Int = 100,
    val shield: Int = 100,
    val breath: Float = 1f,
    val mode: OperatorMode = OperatorMode.FOOT,
    val score: Int = 0,
    val tags: Int = 0,
    val merchCollected: Int = 0,
    val nearbyVehicle: VehicleType? = null,
    val canDive: Boolean = false,
    val isSubmerged: Boolean = false,
    val activeWeaponLabel: String = "PULSE BLASTER",
    val boostReady: Float = 1f,
    val lastMerchName: String? = null,
)

class GameEngine(
    val map: RealWorldMap,
    val localUid: String,
    var localCallsign: String,
    var localAccentHex: Long,
    private val onMerchPickedUp: (dropId: String, merchId: String) -> Unit,
    private val onScoreMilestone: (deltaScore: Long, deltaTags: Long) -> Unit,
) {
    // Player state
    var playerX: Float = map.spawnX
    var playerY: Float = map.spawnY
    var playerVx: Float = 0f
    var playerVy: Float = 0f
    var playerHeading: Float = 0f
    var playerMode: OperatorMode = OperatorMode.FOOT
    var hp: Int = 100
    var shield: Int = 100
    var breath: Float = 1f
    var submerged: Boolean = false
    var activeVehicle: WorldVehicle? = null
    var score: Int = 0
    var tags: Int = 0
    var merchPickedIds: MutableList<String> = mutableListOf()

    // Timers & feedback
    var worldTime: Float = 0f
    private var fireCooldown: Float = 0f
    private var boostCooldown: Float = 0f
    private var shieldRegenDelay: Float = 0f
    var sonarRadius: Float = -1f
    var screenShake: Float = 0f
    var activeEmote: String = ""
    var emoteSeq: Long = 0L
    private var emoteTimer: Float = 0f
    private var lastMerchBanner: String? = null
    private var merchBannerTimer: Float = 0f
    private var pendingScoreDelta: Long = 0L
    private var pendingTagDelta: Long = 0L
    private var flushTimer: Float = 0f
    private var rippleTimer: Float = 0f

    // World entities
    val vehicles: MutableList<WorldVehicle> = map.freshVehicles().toMutableList()
    val drops: MutableList<MerchDropSpot> = map.freshMerchDrops().toMutableList()
    val supplies: MutableList<SupplyCrate> = map.freshSupplyCrates().toMutableList()
    val bots: MutableList<BotOperator> = map.freshBots().toMutableList()
    val projectiles: MutableList<Projectile> = mutableListOf()
    val particles: MutableList<Particle> = mutableListOf()
    val callouts: MutableList<FloatingCallout> = mutableListOf()
    var remotePlayers: List<PlayerPresence> = emptyList()

    // Input state
    var moveX: Float = 0f
    var moveY: Float = 0f
    var firingHeld: Boolean = false

    // Camera
    var camX: Float = map.spawnX
    var camY: Float = map.spawnY

    // Cached nearby vehicle
    private var nearbyVehicleRef: WorldVehicle? = null

    fun applyRemoteDrops(claimedDropIds: Set<String>) {
        drops.forEach { drop ->
            if (drop.id in claimedDropIds) {
                drop.collected = true
            }
        }
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        worldTime += dt

        if (fireCooldown > 0f) fireCooldown -= dt
        if (boostCooldown > 0f) boostCooldown -= dt
        if (shieldRegenDelay > 0f) {
            shieldRegenDelay -= dt
        } else if (shield < 100 && hp > 0) {
            shield = (shield + (dt * 12f).toInt().coerceAtLeast(1)).coerceAtMost(100)
        }
        if (screenShake > 0f) screenShake = (screenShake - dt * 18f).coerceAtLeast(0f)
        if (emoteTimer > 0f) {
            emoteTimer -= dt
            if (emoteTimer <= 0f) activeEmote = ""
        }
        if (merchBannerTimer > 0f) {
            merchBannerTimer -= dt
            if (merchBannerTimer <= 0f) lastMerchBanner = null
        }

        // Sonar pulse animation (submarine / dive)
        if (sonarRadius >= 0f) {
            sonarRadius += dt * 420f
            if (sonarRadius > 540f) sonarRadius = -1f
        }

        updatePlayer(dt)
        updateVehicles(dt)
        updateBots(dt)
        updateProjectiles(dt)
        updatePickups(dt)
        updateParticles(dt)
        updateCallouts(dt)

        // Smooth camera follow
        val lerpFactor = (dt * 7.5f).coerceIn(0f, 1f)
        camX += (playerX - camX) * lerpFactor
        camY += (playerY - camY) * lerpFactor

        // Flush score/tag increments periodically to Firestore
        flushTimer += dt
        if (flushTimer >= 5f && (pendingScoreDelta > 0L || pendingTagDelta > 0L)) {
            onScoreMilestone(pendingScoreDelta, pendingTagDelta)
            pendingScoreDelta = 0L
            pendingTagDelta = 0L
            flushTimer = 0f
        }
    }

    private fun updatePlayer(dt: Float) {
        val veh = activeVehicle
        val terrain = map.sampleTerrain(playerX, playerY)
        val inWater = terrain == TerrainKind.DEEP_WATER || terrain == TerrainKind.SHALLOW_WATER

        // Determine mode
        playerMode = when {
            veh != null && veh.type == VehicleType.CAR -> OperatorMode.CAR
            veh != null && veh.type == VehicleType.HELI -> OperatorMode.HELI
            veh != null && veh.type == VehicleType.SUB -> OperatorMode.SUB
            inWater && submerged -> OperatorMode.DIVE
            inWater -> OperatorMode.SWIM
            else -> OperatorMode.FOOT
        }

        // Breath management while free-diving
        if (playerMode == OperatorMode.DIVE) {
            breath = (breath - dt * 0.14f).coerceAtLeast(0f)
            if (breath <= 0.01f) {
                submerged = false
                addCallout(playerX, playerY - 26f, "SURFACED!", 0xFF38BDF8L)
            }
        } else {
            breath = (breath + dt * 0.35f).coerceAtMost(1f)
            if (!inWater && veh == null) submerged = false
        }

        // Movement speed by mode & terrain
        val baseSpeed = when (playerMode) {
            OperatorMode.FOOT -> if (terrain == TerrainKind.ROAD || terrain == TerrainKind.BRIDGE) 245f else 210f
            OperatorMode.SWIM -> 155f
            OperatorMode.DIVE -> 185f
            OperatorMode.CAR -> if (terrain == TerrainKind.ROAD || terrain == TerrainKind.BRIDGE) 440f
                                else if (inWater) 110f else 330f
            OperatorMode.HELI -> 395f
            OperatorMode.SUB -> if (inWater) 285f else 70f
        }

        val inputMag = hypot(moveX, moveY)
        if (inputMag > 0.08f) {
            val nx = moveX / maxOf(1f, inputMag)
            val ny = moveY / maxOf(1f, inputMag)
            val targetVx = nx * baseSpeed
            val targetVy = ny * baseSpeed
            val accel = if (playerMode == OperatorMode.HELI || playerMode == OperatorMode.CAR) 7f else 13f
            playerVx += (targetVx - playerVx) * (dt * accel).coerceIn(0f, 1f)
            playerVy += (targetVy - playerVy) * (dt * accel).coerceIn(0f, 1f)
            playerHeading = atan2(ny, nx)
        } else {
            val drag = if (playerMode == OperatorMode.HELI) 3.5f else 9f
            playerVx *= (1f - (dt * drag).coerceIn(0f, 1f))
            playerVy *= (1f - (dt * drag).coerceIn(0f, 1f))
        }

        // Integrate position with collision
        val radius = when (playerMode) {
            OperatorMode.CAR -> 24f
            OperatorMode.SUB -> 26f
            OperatorMode.HELI -> 22f
            else -> 15f
        }

        val nextX = (playerX + playerVx * dt).coerceIn(48f, map.worldSize - 48f)
        val nextY = (playerY + playerVy * dt).coerceIn(48f, map.worldSize - 48f)

        if (playerMode == OperatorMode.HELI) {
            // Helicopter flies freely OVER buildings, water, and islands
            playerX = nextX
            playerY = nextY
        } else if (playerMode == OperatorMode.SUB) {
            // Submarine stays in water
            if (map.isWater(nextX, playerY)) playerX = nextX
            if (map.isWater(playerX, nextY)) playerY = nextY
        } else {
            if (!map.hitsBuilding(nextX, playerY, radius)) playerX = nextX
            if (!map.hitsBuilding(playerX, nextY, radius)) playerY = nextY
        }

        // Sync active vehicle to player position
        veh?.let {
            it.x = playerX
            it.y = playerY
            it.heading = playerHeading
            it.submerged = submerged && it.type == VehicleType.SUB
        }

        // Boost pads
        for (pad in map.boostPads) {
            if (hypot(playerX - pad.x, playerY - pad.y) < 34f && playerMode != OperatorMode.SUB) {
                playerVx = pad.dirX * 680f
                playerVy = pad.dirY * 680f
                spawnBurst(pad.x, pad.y, 0xFF38BDF8L, 10, 180f)
                addCallout(playerX, playerY - 28f, "LAUNCH!", 0xFF38BDF8L)
            }
        }

        // Water ripples / dust wake trails
        rippleTimer += dt
        if (rippleTimer > 0.14f && hypot(playerVx, playerVy) > 40f) {
            rippleTimer = 0f
            val wakeColor = when (playerMode) {
                OperatorMode.SWIM, OperatorMode.DIVE, OperatorMode.SUB -> 0xFFBDE6FCL
                OperatorMode.CAR -> 0xFFE6D1A5L
                else -> 0x00000000L
            }
            if (wakeColor != 0L) {
                particles.add(
                    Particle(
                        x = playerX - cos(playerHeading) * 14f,
                        y = playerY - sin(playerHeading) * 14f,
                        vx = (Random.nextFloat() - 0.5f) * 18f,
                        vy = (Random.nextFloat() - 0.5f) * 18f,
                        size = if (playerMode == OperatorMode.SUB) 9f else 6f,
                        colorHex = wakeColor,
                        life = 0.55f,
                        maxLife = 0.55f,
                    )
                )
            }
        }

        // Find nearest unoccupied vehicle
        nearbyVehicleRef = if (veh != null) null else vehicles.minByOrNull {
            hypot(it.x - playerX, it.y - playerY)
        }?.takeIf { hypot(it.x - playerX, it.y - playerY) < 88f }

        // Handle held fire button
        if (firingHeld && fireCooldown <= 0f) {
            fireWeapon()
        }
    }

    private fun updateVehicles(dt: Float) {
        vehicles.forEach { v ->
            if (v.type == VehicleType.HELI) {
                val spinRate = if (v.occupiedByLocal) 22f else 5f
                v.rotorAngle = (v.rotorAngle + dt * spinRate) % (PI.toFloat() * 2f)
            }
        }
    }

    private fun updateBots(dt: Float) {
        for (bot in bots) {
            if (bot.respawnTimer > 0f) {
                bot.respawnTimer -= dt
                if (bot.respawnTimer <= 0f) {
                    bot.hp = bot.maxHp
                    bot.x = bot.patrolOriginX
                    bot.y = bot.patrolOriginY
                    spawnBurst(bot.x, bot.y, bot.accentHex, 12, 160f)
                }
                continue
            }

            bot.patrolAngle += dt * 0.65f
            val tx = bot.patrolOriginX + cos(bot.patrolAngle) * 120f
            val ty = bot.patrolOriginY + sin(bot.patrolAngle * 1.2f) * 90f
            val dx = tx - bot.x
            val dy = ty - bot.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            bot.x += (dx / dist) * 75f * dt
            bot.y += (dy / dist) * 75f * dt
            bot.mode = if (map.isWater(bot.x, bot.y)) OperatorMode.SWIM else OperatorMode.FOOT

            val distToPlayer = hypot(playerX - bot.x, playerY - bot.y)
            val playerHiddenUnderwater = submerged && (playerMode == OperatorMode.SUB || playerMode == OperatorMode.DIVE)

            if (distToPlayer < 360f && !playerHiddenUnderwater) {
                bot.heading = atan2(playerY - bot.y, playerX - bot.x)
                bot.fireTimer -= dt
                if (bot.fireTimer <= 0f) {
                    bot.fireTimer = 1.9f + Random.nextFloat() * 0.9f
                    projectiles.add(
                        Projectile(
                            x = bot.x + cos(bot.heading) * 18f,
                            y = bot.y + sin(bot.heading) * 18f,
                            vx = cos(bot.heading) * 420f,
                            vy = sin(bot.heading) * 420f,
                            colorHex = 0xFFFB7185L,
                            damage = 8,
                            radius = 5f,
                            life = 1.1f,
                            fromLocal = false,
                        )
                    )
                }
            } else {
                bot.heading = atan2(dy, dx)
            }
        }
    }

    private fun updateProjectiles(dt: Float) {
        val it = projectiles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt

            var remove = p.life <= 0f || p.x < 0f || p.x > map.worldSize || p.y < 0f || p.y > map.worldSize

            if (!remove && !p.isRocket && map.hitsBuilding(p.x, p.y, p.radius)) {
                spawnBurst(p.x, p.y, p.colorHex, 5, 110f)
                remove = true
            }

            if (!remove && p.fromLocal) {
                for (bot in bots) {
                    if (bot.respawnTimer > 0f) continue
                    if (hypot(p.x - bot.x, p.y - bot.y) < 22f + p.radius) {
                        bot.hp -= p.damage
                        spawnBurst(p.x, p.y, p.colorHex, 10, 170f)
                        if (bot.hp <= 0) {
                            bot.respawnTimer = 6f
                            score += 100
                            tags += 1
                            pendingScoreDelta += 100L
                            pendingTagDelta += 1L
                            screenShake = 5f
                            addCallout(bot.x, bot.y - 24f, "+100 TAG!", 0xFFF59E0BL)
                            spawnBurst(bot.x, bot.y, 0xFFF59E0BL, 20, 240f)
                        } else {
                            addCallout(bot.x, bot.y - 20f, "-${p.damage}", p.colorHex)
                        }
                        remove = true
                        break
                    }
                }
            } else if (!remove && !p.fromLocal) {
                if (!submerged && hypot(p.x - playerX, p.y - playerY) < 20f) {
                    applyDamageToLocal(p.damage)
                    spawnBurst(p.x, p.y, 0xFFFB7185L, 8, 140f)
                    remove = true
                }
            }

            if (remove) it.remove()
        }
    }

    private fun applyDamageToLocal(dmg: Int) {
        shieldRegenDelay = 3.2f
        screenShake = (screenShake + 4f).coerceAtMost(9f)
        if (shield > 0) {
            val absorbed = min(shield, dmg)
            shield -= absorbed
            val rem = dmg - absorbed
            if (rem > 0) hp = (hp - rem).coerceAtLeast(0)
        } else {
            hp = (hp - dmg).coerceAtLeast(0)
        }
        if (hp <= 0) {
            // Instant PG-13 respawn at map drop zone
            hp = 100
            shield = 100
            exitVehicle()
            playerX = map.spawnX
            playerY = map.spawnY
            submerged = false
            addCallout(playerX, playerY - 28f, "REDEPLOYED!", 0xFF38BDF8L)
            spawnBurst(playerX, playerY, 0xFF38BDF8L, 18, 220f)
        }
    }

    private fun updatePickups(dt: Float) {
        // Merch Drops
        for (drop in drops) {
            drop.bobPhase += dt * 3f
            if (drop.collected) continue
            val canReach = if (drop.isUnderwater) {
                playerMode == OperatorMode.SUB || playerMode == OperatorMode.DIVE || playerMode == OperatorMode.SWIM || playerMode == OperatorMode.HELI
            } else true
            if (canReach && hypot(playerX - drop.x, playerY - drop.y) < 42f) {
                drop.collected = true
                val merch = MerchCatalog.byId(drop.merchId)
                merchPickedIds.add(drop.merchId)
                score += 250
                pendingScoreDelta += 250L
                lastMerchBanner = merch.name
                merchBannerTimer = 3.4f
                spawnBurst(drop.x, drop.y, merch.accentHex, 24, 240f)
                addCallout(drop.x, drop.y - 26f, "MERCH: ${merch.name}", merch.accentHex)
                onMerchPickedUp(drop.id, drop.merchId)
            }
        }

        // Supply crates (health / shield)
        for (sup in supplies) {
            if (sup.cooldown > 0f) {
                sup.cooldown -= dt
                continue
            }
            if (hypot(playerX - sup.x, playerY - sup.y) < 34f) {
                if (sup.isShield && shield < 100) {
                    shield = (shield + 50).coerceAtMost(100)
                    sup.cooldown = 12f
                    spawnBurst(sup.x, sup.y, 0xFF38BDF8L, 12, 140f)
                    addCallout(sup.x, sup.y - 22f, "+50 SHIELD", 0xFF38BDF8L)
                } else if (!sup.isShield && hp < 100) {
                    hp = (hp + 50).coerceAtMost(100)
                    sup.cooldown = 12f
                    spawnBurst(sup.x, sup.y, 0xFF34D399L, 12, 140f)
                    addCallout(sup.x, sup.y - 22f, "+50 HEALTH", 0xFF34D399L)
                }
            }
        }
    }

    private fun updateParticles(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val pt = it.next()
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.life -= dt
            if (pt.life <= 0f) it.remove()
        }
    }

    private fun updateCallouts(dt: Float) {
        val it = callouts.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.y -= 34f * dt
            c.life -= dt
            if (c.life <= 0f) it.remove()
        }
    }

    fun fireWeapon() {
        if (fireCooldown > 0f) return
        val aimAngle = findAutoAimAngle() ?: playerHeading
        playerHeading = aimAngle

        when (playerMode) {
            OperatorMode.HELI -> {
                fireCooldown = 0.24f
                spawnProjectile(aimAngle, 690f, 34, 9f, 0xFFF59E0BL, isRocket = true)
                spawnProjectile(aimAngle + 0.08f, 760f, 18, 5f, 0xFFFDE68AL)
                screenShake = (screenShake + 2.5f).coerceAtMost(7f)
            }
            OperatorMode.SUB -> {
                fireCooldown = 0.42f
                sonarRadius = 18f
                spawnProjectile(aimAngle, 520f, 45, 10f, 0xFF38BDF8L, isTorpedo = true)
                screenShake = (screenShake + 2f).coerceAtMost(6f)
            }
            OperatorMode.CAR -> {
                fireCooldown = 0.16f
                val perpX = -sin(aimAngle) * 12f
                val perpY = cos(aimAngle) * 12f
                projectiles.add(Projectile(playerX + perpX, playerY + perpY, cos(aimAngle) * 700f, sin(aimAngle) * 700f, 0xFF38BDF8L, 20, 6f, 0.9f, true))
                projectiles.add(Projectile(playerX - perpX, playerY - perpY, cos(aimAngle) * 700f, sin(aimAngle) * 700f, 0xFF38BDF8L, 20, 6f, 0.9f, true))
            }
            else -> {
                fireCooldown = 0.17f
                spawnProjectile(aimAngle, 680f, 24, 6f, localAccentHex)
            }
        }
    }

    private fun spawnProjectile(
        angle: Float,
        speed: Float,
        damage: Int,
        radius: Float,
        colorHex: Long,
        isTorpedo: Boolean = false,
        isRocket: Boolean = false,
    ) {
        projectiles.add(
            Projectile(
                x = playerX + cos(angle) * 20f,
                y = playerY + sin(angle) * 20f,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed,
                colorHex = colorHex,
                damage = damage,
                radius = radius,
                life = if (isTorpedo || isRocket) 1.3f else 0.95f,
                fromLocal = true,
                isTorpedo = isTorpedo,
                isRocket = isRocket,
            )
        )
    }

    private fun findAutoAimAngle(): Float? {
        var bestDist = 390f
        var bestAngle: Float? = null
        for (bot in bots) {
            if (bot.respawnTimer > 0f) continue
            val d = hypot(bot.x - playerX, bot.y - playerY)
            if (d < bestDist) {
                bestDist = d
                bestAngle = atan2(bot.y - playerY, bot.x - playerX)
            }
        }
        return bestAngle
    }

    fun triggerBoost() {
        if (boostCooldown > 0f) return
        boostCooldown = 2.0f
        val dashSpeed = when (playerMode) {
            OperatorMode.CAR -> 760f
            OperatorMode.HELI -> 680f
            OperatorMode.SUB -> 560f
            else -> 520f
        }
        playerVx = cos(playerHeading) * dashSpeed
        playerVy = sin(playerHeading) * dashSpeed
        spawnBurst(playerX, playerY, 0xFF38BDF8L, 12, 160f)
        if (playerMode == OperatorMode.SUB) sonarRadius = 18f
    }

    fun toggleVehicle() {
        if (activeVehicle != null) {
            exitVehicle()
        } else {
            val v = nearbyVehicleRef ?: return
            activeVehicle = v
            v.occupiedByLocal = true
            submerged = false
            playerX = v.x
            playerY = v.y
            addCallout(v.x, v.y - 30f, v.type.label.uppercase(), 0xFF38BDF8L)
            if (v.type == VehicleType.SUB) sonarRadius = 18f
        }
    }

    fun exitVehicle() {
        val v = activeVehicle ?: return
        v.occupiedByLocal = false
        v.submerged = false
        activeVehicle = null
        submerged = false
        // Offset player gently beside vehicle
        playerX = (v.x + cos(v.heading + PI.toFloat() / 2f) * 34f).coerceIn(48f, map.worldSize - 48f)
        playerY = (v.y + sin(v.heading + PI.toFloat() / 2f) * 34f).coerceIn(48f, map.worldSize - 48f)
    }

    fun toggleDive() {
        if (playerMode == OperatorMode.SUB || map.isWater(playerX, playerY)) {
            submerged = !submerged
            if (submerged) {
                sonarRadius = 18f
                addCallout(playerX, playerY - 26f, if (playerMode == OperatorMode.SUB) "DIVING DEEP" else "DIVING!", 0xFF38BDF8L)
                spawnBurst(playerX, playerY, 0xFFBDE6FCL, 10, 120f)
            } else {
                addCallout(playerX, playerY - 26f, "SURFACED", 0xFF34D399L)
            }
        }
    }

    fun sendEmote(emote: GameEmote) {
        activeEmote = emote.symbol
        emoteSeq += 1L
        emoteTimer = 3.2f
        addCallout(playerX, playerY - 36f, emote.symbol, 0xFFF59E0BL)
    }

    fun flushPendingStats() {
        if (pendingScoreDelta > 0L || pendingTagDelta > 0L) {
            onScoreMilestone(pendingScoreDelta, pendingTagDelta)
            pendingScoreDelta = 0L
            pendingTagDelta = 0L
        }
    }

    fun snapshotHud(): HudSnapshot {
        val weapon = when (playerMode) {
            OperatorMode.CAR -> "TWIN BUMPER PULSE"
            OperatorMode.HELI -> "AIR BURST ROCKETS"
            OperatorMode.SUB -> "SONAR TORPEDOES"
            else -> "PULSE BLASTER"
        }
        val canDiveNow = playerMode == OperatorMode.SUB || map.isWater(playerX, playerY)
        return HudSnapshot(
            hp = hp,
            shield = shield,
            breath = breath,
            mode = playerMode,
            score = score,
            tags = tags,
            merchCollected = merchPickedIds.size,
            nearbyVehicle = nearbyVehicleRef?.type,
            canDive = canDiveNow,
            isSubmerged = submerged,
            activeWeaponLabel = weapon,
            boostReady = (1f - (boostCooldown / 2.0f)).coerceIn(0f, 1f),
            lastMerchName = lastMerchBanner,
        )
    }

    fun buildLocalPresence(roomCode: String, memberUids: List<String>): PlayerPresence = PlayerPresence(
        playerUid = localUid,
        roomCode = roomCode,
        callsign = localCallsign,
        x = playerX.toDouble(),
        y = playerY.toDouble(),
        heading = playerHeading.toDouble(),
        mode = playerMode.name,
        hp = hp.toLong(),
        shield = shield.toLong(),
        score = score.toLong(),
        accentHex = localAccentHex,
        emote = activeEmote,
        emoteSeq = emoteSeq,
        memberUids = memberUids,
    )

    private fun spawnBurst(x: Float, y: Float, colorHex: Long, count: Int, maxSpeed: Float) {
        repeat(count) {
            val angle = Random.nextFloat() * PI.toFloat() * 2f
            val speed = maxSpeed * (0.25f + Random.nextFloat() * 0.75f)
            val life = 0.25f + Random.nextFloat() * 0.35f
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    size = 3f + Random.nextFloat() * 5f,
                    colorHex = colorHex,
                    life = life,
                    maxLife = life,
                )
            )
        }
    }

    private fun addCallout(x: Float, y: Float, text: String, colorHex: Long) {
        callouts.add(
            FloatingCallout(
                x = x,
                y = y,
                text = text,
                colorHex = colorHex,
                life = 1.2f,
                maxLife = 1.2f,
            )
        )
    }
}
