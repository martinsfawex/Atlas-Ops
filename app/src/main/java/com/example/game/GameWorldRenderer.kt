package com.example.game

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.MerchCatalog
import com.example.data.OperatorMode
import com.example.data.VehicleType
import com.example.data.WorldVehicle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

fun DrawScope.drawAtlasWorld(engine: GameEngine) {
    val map = engine.map
    val w = size.width
    val h = size.height

    val shakeX = if (engine.screenShake > 0f) (Random.nextFloat() - 0.5f) * engine.screenShake * 2f else 0f
    val shakeY = if (engine.screenShake > 0f) (Random.nextFloat() - 0.5f) * engine.screenShake * 2f else 0f

    val offsetX = w / 2f - engine.camX + shakeX
    val offsetY = h / 2f - engine.camY + shakeY

    // Deep Ocean backdrop
    drawRect(color = Color(map.waterDeepHex))

    translate(left = offsetX, top = offsetY) {
        // Subtle animated ocean wave dashes
        val waveAlpha = if (engine.submerged) 0.14f else 0.18f
        val waveColor = Color.White.copy(alpha = waveAlpha)
        val gridStep = 140f
        val startX = ((engine.camX - w / 2f) / gridStep).toInt() * gridStep - gridStep
        val endX = engine.camX + w / 2f + gridStep
        val startY = ((engine.camY - h / 2f) / gridStep).toInt() * gridStep - gridStep
        val endY = engine.camY + h / 2f + gridStep
        var wx = startX
        while (wx <= endX) {
            var wy = startY
            while (wy <= endY) {
                val shift = sin((engine.worldTime * 1.4f + wy * 0.01f).toDouble()).toFloat() * 14f
                drawLine(
                    color = waveColor,
                    start = Offset(wx + shift, wy),
                    end = Offset(wx + shift + 32f, wy),
                    strokeWidth = 2f,
                )
                wy += gridStep
            }
            wx += gridStep
        }

        // Shallow turquoise water shelf
        val shallowPad = 66f
        for (z in map.sandZones) {
            drawRoundRect(
                color = Color(map.waterShallowHex),
                topLeft = Offset(z.x - shallowPad, z.y - shallowPad),
                size = Size(z.w + shallowPad * 2, z.h + shallowPad * 2),
                cornerRadius = CornerRadius(72f, 72f),
            )
            // Soft shoreline foam line
            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(z.x - 10f, z.y - 10f),
                size = Size(z.w + 20f, z.h + 20f),
                cornerRadius = CornerRadius(48f, 48f),
                style = Stroke(width = 4f),
            )
        }

        // Beaches / sand
        for (z in map.sandZones) {
            drawRoundRect(
                color = Color(map.sandHex),
                topLeft = Offset(z.x, z.y),
                size = Size(z.w, z.h),
                cornerRadius = CornerRadius(40f, 40f),
            )
        }

        // Land turf
        for (z in map.landZones) {
            drawRoundRect(
                color = Color(map.landHex),
                topLeft = Offset(z.x, z.y),
                size = Size(z.w, z.h),
                cornerRadius = CornerRadius(28f, 28f),
            )
        }

        // Roads
        for (r in map.roadZones) {
            drawRect(color = Color(map.roadHex), topLeft = Offset(r.x, r.y), size = Size(r.w, r.h))
            val isHorizontal = r.w > r.h
            if (isHorizontal) {
                var dx = r.x + 20f
                while (dx < r.x + r.w - 20f) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(dx, r.y + r.h / 2f),
                        end = Offset(dx + 28f, r.y + r.h / 2f),
                        strokeWidth = 3f,
                    )
                    dx += 58f
                }
            } else {
                var dy = r.y + 20f
                while (dy < r.y + r.h - 20f) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(r.x + r.w / 2f, dy),
                        end = Offset(r.x + r.w / 2f, dy + 28f),
                        strokeWidth = 3f,
                    )
                    dy += 58f
                }
            }
        }

        // Bridges (with side railings)
        for (b in map.bridgeZones) {
            drawRect(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(b.x + 10f, b.y + 10f),
                size = Size(b.w, b.h),
            )
            drawRect(
                color = Color(map.bridgeHex),
                topLeft = Offset(b.x, b.y),
                size = Size(b.w, b.h),
            )
            drawRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(b.x, b.y),
                size = Size(b.w, b.h),
                style = Stroke(width = 5f),
            )
        }

        // Helipads & landmark rings
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
        }
        for (lm in map.landmarks) {
            drawCircle(
                color = Color(0xFF1E293B).copy(alpha = if (lm.isHelipad) 0.85f else 0.45f),
                radius = lm.radius,
                center = Offset(lm.x, lm.y),
            )
            drawCircle(
                color = Color(lm.colorHex),
                radius = lm.radius - 4f,
                center = Offset(lm.x, lm.y),
                style = Stroke(width = 5f),
            )
            drawContext.canvas.nativeCanvas.drawText(
                lm.label,
                lm.x,
                lm.y + 9f,
                labelPaint,
            )
        }

        // Boost Pads
        for (pad in map.boostPads) {
            val pulse = 0.6f + 0.4f * sin((engine.worldTime * 6f).toDouble()).toFloat()
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.25f * pulse),
                radius = 30f,
                center = Offset(pad.x, pad.y),
            )
            val ang = (kotlin.math.atan2(pad.dirY, pad.dirX) * 180f / PI.toFloat())
            rotate(degrees = ang, pivot = Offset(pad.x, pad.y)) {
                val pth = Path().apply {
                    moveTo(pad.x - 10f, pad.y - 12f)
                    lineTo(pad.x + 12f, pad.y)
                    lineTo(pad.x - 10f, pad.y + 12f)
                }
                drawPath(pth, color = Color(0xFF38BDF8), style = Stroke(width = 5f))
            }
        }

        // Supply crates
        for (sup in engine.supplies) {
            if (sup.cooldown > 0f) continue
            val col = if (sup.isShield) Color(0xFF38BDF8) else Color(0xFF34D399)
            drawCircle(
                color = col.copy(alpha = 0.24f),
                radius = 22f + sin((engine.worldTime * 4f).toDouble()).toFloat() * 3f,
                center = Offset(sup.x, sup.y),
            )
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(sup.x - 13f, sup.y - 13f),
                size = Size(26f, 26f),
                cornerRadius = CornerRadius(6f, 6f),
            )
            drawLine(col, Offset(sup.x - 7f, sup.y), Offset(sup.x + 7f, sup.y), strokeWidth = 4f)
            drawLine(col, Offset(sup.x, sup.y - 7f), Offset(sup.x, sup.y + 7f), strokeWidth = 4f)
        }

        // Merch Drop Crates
        for (drop in engine.drops) {
            if (drop.collected) continue
            val merch = MerchCatalog.byId(drop.merchId)
            val accent = Color(merch.accentHex)
            val bob = sin(drop.bobPhase.toDouble()).toFloat() * 4f
            val pulseR = 26f + sin((engine.worldTime * 5f + drop.bobPhase).toDouble()).toFloat() * 8f

            drawCircle(
                color = accent.copy(alpha = 0.28f),
                radius = pulseR,
                center = Offset(drop.x, drop.y),
                style = Stroke(width = 3f),
            )
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(drop.x - 16f, drop.y - 16f + bob),
                size = Size(32f, 32f),
                cornerRadius = CornerRadius(8f, 8f),
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(drop.x - 16f, drop.y - 16f + bob),
                size = Size(32f, 32f),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 3.5f),
            )
            // Star diamond emblem
            val star = Path().apply {
                moveTo(drop.x, drop.y - 9f + bob)
                lineTo(drop.x + 8f, drop.y + bob)
                lineTo(drop.x, drop.y + 9f + bob)
                lineTo(drop.x - 8f, drop.y + bob)
                close()
            }
            drawPath(star, color = accent)
        }

        // Ground-level vehicles (Cars & Submarines)
        engine.vehicles.filter { it.type != VehicleType.HELI }.forEach { drawVehicle(it) }

        // Particles
        engine.particles.forEach { pt ->
            val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = Color(pt.colorHex).copy(alpha = alpha),
                radius = pt.size * (0.6f + 0.4f * alpha),
                center = Offset(pt.x, pt.y),
            )
        }

        // Bots
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK)
        }
        for (bot in engine.bots) {
            if (bot.respawnTimer > 0f) continue
            drawOperator(
                x = bot.x,
                y = bot.y,
                heading = bot.heading,
                mode = bot.mode,
                accentColor = Color(bot.accentHex),
                worldTime = engine.worldTime,
                hpRatio = bot.hp / bot.maxHp.toFloat(),
                name = bot.name,
                emote = "",
                namePaint = namePaint,
            )
        }

        // Online Squad / Remote Players
        for (rp in engine.remotePlayers) {
            if (rp.playerUid == engine.localUid) continue
            val mode = OperatorMode.safeParse(rp.mode)
            val rx = rp.x.toFloat()
            val ry = rp.y.toFloat()
            val rHead = rp.heading.toFloat()
            val rAccent = Color(rp.accentHex)

            if (mode == OperatorMode.CAR || mode == OperatorMode.SUB || mode == OperatorMode.HELI) {
                val fakeVeh = WorldVehicle(
                    id = rp.playerUid,
                    type = when (mode) {
                        OperatorMode.CAR -> VehicleType.CAR
                        OperatorMode.SUB -> VehicleType.SUB
                        else -> VehicleType.HELI
                    },
                    x = rx,
                    y = ry,
                    heading = rHead,
                    occupiedByLocal = true,
                    rotorAngle = (engine.worldTime * 18f) % (PI.toFloat() * 2f),
                )
                drawVehicle(fakeVeh, accentOverride = rAccent)
                drawContext.canvas.nativeCanvas.drawText(rp.callsign, rx, ry - 38f, namePaint)
            } else {
                drawOperator(
                    x = rx,
                    y = ry,
                    heading = rHead,
                    mode = mode,
                    accentColor = rAccent,
                    worldTime = engine.worldTime,
                    hpRatio = (rp.hp / 100f).coerceIn(0f, 1f),
                    name = rp.callsign,
                    emote = rp.emote,
                    namePaint = namePaint,
                )
            }
        }

        // Local player (on foot/swim/dive)
        if (engine.activeVehicle == null) {
            drawOperator(
                x = engine.playerX,
                y = engine.playerY,
                heading = engine.playerHeading,
                mode = engine.playerMode,
                accentColor = Color(engine.localAccentHex),
                worldTime = engine.worldTime,
                hpRatio = engine.hp / 100f,
                name = engine.localCallsign,
                emote = engine.activeEmote,
                namePaint = namePaint,
                isLocal = true,
            )
        }

        // Projectiles
        for (p in engine.projectiles) {
            val col = Color(p.colorHex)
            drawCircle(color = col.copy(alpha = 0.35f), radius = p.radius * 1.9f, center = Offset(p.x, p.y))
            drawCircle(color = Color.White, radius = p.radius * 0.7f, center = Offset(p.x, p.y))
            if (p.isTorpedo || p.isRocket) {
                val tailX = p.x - p.vx * 0.03f
                val tailY = p.y - p.vy * 0.03f
                drawLine(col, Offset(tailX, tailY), Offset(p.x, p.y), strokeWidth = 6f)
            }
        }

        // Buildings rendered BELOW helicopters so choppers fly right over rooftops!
        val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            alpha = 190
            textAlign = Paint.Align.CENTER
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        for (b in map.buildings) {
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.34f),
                topLeft = Offset(b.x + 12f, b.y + 14f),
                size = Size(b.w, b.h),
                cornerRadius = CornerRadius(14f, 14f),
            )
            drawRoundRect(
                color = Color(b.colorHex),
                topLeft = Offset(b.x, b.y),
                size = Size(b.w, b.h),
                cornerRadius = CornerRadius(14f, 14f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.25f),
                topLeft = Offset(b.x + 8f, b.y + 8f),
                size = Size((b.w - 16f).coerceAtLeast(4f), (b.h - 16f).coerceAtLeast(4f)),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 3f),
            )
            if (b.label.isNotEmpty()) {
                drawContext.canvas.nativeCanvas.drawText(b.label, b.x + b.w / 2f, b.y + b.h / 2f + 7f, roofPaint)
            }
        }

        // Helicopters (fly above buildings!)
        engine.vehicles.filter { it.type == VehicleType.HELI }.forEach { drawVehicle(it) }

        // Sonar pulse ring when submerged / firing torpedo
        if (engine.sonarRadius >= 0f) {
            val alpha = (1f - engine.sonarRadius / 540f).coerceIn(0f, 1f)
            drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = alpha * 0.7f),
                radius = engine.sonarRadius,
                center = Offset(engine.playerX, engine.playerY),
                style = Stroke(width = 5f),
            )
        }

        // Floating combat & Merch callouts
        val calloutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(5f, 0f, 2f, android.graphics.Color.BLACK)
        }
        for (c in engine.callouts) {
            val a = (c.life / c.maxLife).coerceIn(0f, 1f)
            calloutPaint.color = c.colorHex.toInt()
            calloutPaint.alpha = (a * 255).toInt()
            drawContext.canvas.nativeCanvas.drawText(c.text, c.x, c.y, calloutPaint)
        }

        // World border frame
        drawRect(
            color = Color(0xFF38BDF8).copy(alpha = 0.35f),
            topLeft = Offset(0f, 0f),
            size = Size(map.worldSize, map.worldSize),
            style = Stroke(width = 10f),
        )
    }

    // Underwater tint overlay when submerged or diving
    if (engine.submerged) {
        drawRect(color = Color(0xFF042B47).copy(alpha = 0.38f))
    }
}

private fun DrawScope.drawOperator(
    x: Float,
    y: Float,
    heading: Float,
    mode: OperatorMode,
    accentColor: Color,
    worldTime: Float,
    hpRatio: Float,
    name: String,
    emote: String,
    namePaint: Paint,
    isLocal: Boolean = false,
) {
    val isWaterMode = mode == OperatorMode.SWIM || mode == OperatorMode.DIVE
    if (isWaterMode) {
        val ringR = 20f + sin((worldTime * 4f).toDouble()).toFloat() * 5f
        drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = ringR,
            center = Offset(x, y),
            style = Stroke(width = 2.5f),
        )
    } else {
        drawCircle(color = Color.Black.copy(alpha = 0.32f), radius = 16f, center = Offset(x + 3f, y + 5f))
    }

    if (isLocal) {
        drawCircle(
            color = accentColor.copy(alpha = 0.30f),
            radius = 23f,
            center = Offset(x, y),
            style = Stroke(width = 2.5f),
        )
    }

    rotate(degrees = heading * 180f / PI.toFloat(), pivot = Offset(x, y)) {
        // Pulse blaster barrel
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(x + 6f, y + 5f),
            size = Size(18f, 6f),
            cornerRadius = CornerRadius(3f, 3f),
        )
        // Shoulders / jacket
        drawCircle(color = accentColor, radius = 14f, center = Offset(x, y))
        // Helmet / visor
        drawCircle(color = Color(0xFF0F172A), radius = 8.5f, center = Offset(x + 1f, y))
        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 3.5f, center = Offset(x + 5f, y))
    }

    // Health bar above non-full operators
    if (hpRatio < 0.99f) {
        drawRect(color = Color.Black.copy(alpha = 0.65f), topLeft = Offset(x - 18f, y - 28f), size = Size(36f, 5f))
        drawRect(
            color = if (hpRatio > 0.45f) Color(0xFF34D399) else Color(0xFFFB7185),
            topLeft = Offset(x - 18f, y - 28f),
            size = Size(36f * hpRatio.coerceIn(0f, 1f), 5f),
        )
    }

    drawContext.canvas.nativeCanvas.drawText(name, x, y - 34f, namePaint)

    if (emote.isNotEmpty()) {
        val pillW = 68f
        drawRoundRect(
            color = Color(0xFFF59E0B),
            topLeft = Offset(x - pillW / 2f, y - 70f),
            size = Size(pillW, 24f),
            cornerRadius = CornerRadius(12f, 12f),
        )
        val ePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawContext.canvas.nativeCanvas.drawText(emote, x, y - 53f, ePaint)
    }
}

private fun DrawScope.drawVehicle(v: WorldVehicle, accentOverride: Color? = null) {
    val deg = v.heading * 180f / PI.toFloat()
    when (v.type) {
        VehicleType.CAR -> {
            rotate(degrees = deg, pivot = Offset(v.x, v.y)) {
                drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(v.x - 26f + 4f, v.y - 14f + 6f), Size(54f, 30f), CornerRadius(9f, 9f))
                val body = accentOverride ?: Color(0xFFF59E0B)
                drawRoundRect(body, Offset(v.x - 27f, v.y - 15f), Size(54f, 30f), CornerRadius(9f, 9f))
                drawRoundRect(Color(0xFF0F172A), Offset(v.x - 10f, v.y - 11f), Size(22f, 22f), CornerRadius(5f, 5f))
                // Headlights
                drawCircle(Color(0xFFFEF08A), 3.5f, Offset(v.x + 25f, v.y - 9f))
                drawCircle(Color(0xFFFEF08A), 3.5f, Offset(v.x + 25f, v.y + 9f))
            }
        }
        VehicleType.SUB -> {
            rotate(degrees = deg, pivot = Offset(v.x, v.y)) {
                val hullAlpha = if (v.submerged) 0.72f else 1f
                val body = (accentOverride ?: Color(0xFF38BDF8)).copy(alpha = hullAlpha)
                drawOval(Color.Black.copy(alpha = 0.32f), Offset(v.x - 32f, v.y - 14f + 8f), Size(64f, 28f))
                drawOval(body, Offset(v.x - 34f, v.y - 16f), Size(68f, 32f))
                drawRoundRect(Color(0xFF0F172A), Offset(v.x - 8f, v.y - 9f), Size(22f, 18f), CornerRadius(8f, 8f))
                // Viewport glow
                drawCircle(Color(0xFFC8ECFE), 4f, Offset(v.x + 18f, v.y))
            }
        }
        VehicleType.HELI -> {
            // Altitude shadow offset
            drawCircle(Color.Black.copy(alpha = 0.25f), 28f, Offset(v.x + 18f, v.y + 24f))
            rotate(degrees = deg, pivot = Offset(v.x, v.y)) {
                val body = accentOverride ?: Color(0xFF34D399)
                // Tail boom
                drawRoundRect(Color(0xFF1E293B), Offset(v.x - 42f, v.y - 5f), Size(32f, 10f), CornerRadius(4f, 4f))
                drawRoundRect(body, Offset(v.x - 20f, v.y - 18f), Size(44f, 36f), CornerRadius(14f, 14f))
                drawOval(Color(0xFF0F172A), Offset(v.x + 2f, v.y - 12f), Size(18f, 24f))
            }
            // Spinning rotor blades
            val rDeg = v.rotorAngle * 180f / PI.toFloat()
            rotate(degrees = rDeg, pivot = Offset(v.x, v.y)) {
                drawLine(Color.White.copy(alpha = 0.72f), Offset(v.x - 48f, v.y), Offset(v.x + 48f, v.y), strokeWidth = 5f)
                drawLine(Color.White.copy(alpha = 0.72f), Offset(v.x, v.y - 48f), Offset(v.x, v.y + 48f), strokeWidth = 5f)
            }
            drawCircle(Color.White, 5f, Offset(v.x, v.y))
        }
    }
}

fun DrawScope.drawAtlasMinimap(engine: GameEngine) {
    val map = engine.map
    val scale = size.width / map.worldSize

    drawCircle(color = Color(0xFF07111E).copy(alpha = 0.88f), radius = size.width / 2f)
    drawCircle(color = Color(map.waterDeepHex), radius = size.width / 2f - 2f)

    for (z in map.landZones) {
        drawRect(
            color = Color(map.landHex),
            topLeft = Offset(z.x * scale, z.y * scale),
            size = Size(z.w * scale, z.h * scale),
        )
    }
    for (b in map.bridgeZones) {
        drawRect(
            color = Color(map.bridgeHex),
            topLeft = Offset(b.x * scale, b.y * scale),
            size = Size(b.w * scale, b.h * scale),
        )
    }
    // Vehicles
    for (v in engine.vehicles) {
        val c = when (v.type) {
            VehicleType.CAR -> Color(0xFFF59E0B)
            VehicleType.HELI -> Color(0xFF34D399)
            VehicleType.SUB -> Color(0xFF38BDF8)
        }
        drawCircle(c, 3f, Offset(v.x * scale, v.y * scale))
    }
    // Merch drops (gold pulsing dots)
    for (d in engine.drops) {
        if (!d.collected) {
            drawCircle(Color(0xFFFACC15), 4f, Offset(d.x * scale, d.y * scale))
        }
    }
    // Bots (coral)
    for (bot in engine.bots) {
        if (bot.respawnTimer <= 0f) {
            drawCircle(Color(0xFFFB7185), 3f, Offset(bot.x * scale, bot.y * scale))
        }
    }
    // Remote squad players (cyan)
    for (rp in engine.remotePlayers) {
        if (rp.playerUid != engine.localUid) {
            drawCircle(Color(0xFF38BDF8), 4.5f, Offset(rp.x.toFloat() * scale, rp.y.toFloat() * scale))
        }
    }
    // Local player (bright white)
    drawCircle(Color.White, 5f, Offset(engine.playerX * scale, engine.playerY * scale))
    drawCircle(
        color = Color(0xFF38BDF8).copy(alpha = 0.7f),
        radius = size.width / 2f - 1.5f,
        style = Stroke(width = 3f),
    )
}
