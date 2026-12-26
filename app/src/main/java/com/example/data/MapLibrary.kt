package com.example.data

import kotlin.math.hypot

data class RealWorldMap(
    val id: String,
    val name: String,
    val country: String,
    val coordsLabel: String,
    val summary: String,
    val waterDeepHex: Long,
    val waterShallowHex: Long,
    val sandHex: Long,
    val landHex: Long,
    val roadHex: Long,
    val bridgeHex: Long,
    val accentHex: Long,
    val landZones: List<RectZone>,
    val sandZones: List<RectZone>,
    val roadZones: List<RectZone>,
    val bridgeZones: List<RectZone>,
    val buildings: List<RectZone>,
    val landmarks: List<LandmarkRing>,
    val boostPads: List<BoostPad>,
    val spawnX: Float,
    val spawnY: Float,
    val vehicleSpawns: List<Triple<VehicleType, Float, Float>>,
    val merchSpawns: List<Triple<String, Float, Float>>,
    val supplySpawns: List<Pair<Float, Float>>,
    val botSpawns: List<Triple<String, Float, Float>>,
) {
    val worldSize: Float = 2400f

    fun sampleTerrain(x: Float, y: Float): TerrainKind {
        // Bridges & helipads count as traversable solid surfaces
        for (pad in landmarks) {
            if (pad.isHelipad && hypot(x - pad.x, y - pad.y) <= pad.radius) {
                return TerrainKind.HELIPAD
            }
        }
        for (b in bridgeZones) {
            if (x in b.x..(b.x + b.w) && y in b.y..(b.y + b.h)) return TerrainKind.BRIDGE
        }
        for (r in roadZones) {
            if (x in r.x..(r.x + r.w) && y in r.y..(r.y + r.h)) return TerrainKind.ROAD
        }
        for (l in landZones) {
            if (x in l.x..(l.x + l.w) && y in l.y..(l.y + l.h)) return TerrainKind.LAND
        }
        for (s in sandZones) {
            if (x in s.x..(s.x + s.w) && y in s.y..(s.y + s.h)) return TerrainKind.SAND
        }
        // Shallow water border near sand/land
        val shallowPad = 68f
        for (z in sandZones + landZones) {
            if (x in (z.x - shallowPad)..(z.x + z.w + shallowPad) &&
                y in (z.y - shallowPad)..(z.y + z.h + shallowPad)
            ) {
                return TerrainKind.SHALLOW_WATER
            }
        }
        return TerrainKind.DEEP_WATER
    }

    fun isWater(x: Float, y: Float): Boolean {
        val t = sampleTerrain(x, y)
        return t == TerrainKind.DEEP_WATER || t == TerrainKind.SHALLOW_WATER
    }

    fun hitsBuilding(x: Float, y: Float, radius: Float): Boolean {
        for (b in buildings) {
            val closestX = x.coerceIn(b.x, b.x + b.w)
            val closestY = y.coerceIn(b.y, b.y + b.h)
            if (hypot(x - closestX, y - closestY) < radius) return true
        }
        return false
    }

    fun freshVehicles(): List<WorldVehicle> = vehicleSpawns.mapIndexed { i, (type, vx, vy) ->
        WorldVehicle(id = "veh_${id}_$i", type = type, x = vx, y = vy, heading = 0f)
    }

    fun freshMerchDrops(): List<MerchDropSpot> = merchSpawns.mapIndexed { i, (merchId, mx, my) ->
        MerchDropSpot(
            id = "drop_${id}_$i",
            x = mx,
            y = my,
            merchId = merchId,
            isUnderwater = sampleTerrain(mx, my) == TerrainKind.DEEP_WATER,
            bobPhase = i * 1.1f,
        )
    }

    fun freshSupplyCrates(): List<SupplyCrate> = supplySpawns.mapIndexed { i, (sx, sy) ->
        SupplyCrate(id = "sup_${id}_$i", x = sx, y = sy, isShield = i % 2 == 0)
    }

    fun freshBots(): List<BotOperator> = botSpawns.mapIndexed { i, (name, bx, by) ->
        val inWater = isWater(bx, by)
        BotOperator(
            id = "bot_${id}_$i",
            name = name,
            x = bx,
            y = by,
            heading = i * 1.2f,
            patrolOriginX = bx,
            patrolOriginY = by,
            patrolAngle = i * 1.0f,
            fireTimer = 1.6f + i * 0.4f,
            mode = if (inWater) OperatorMode.SWIM else OperatorMode.FOOT,
            accentHex = if (i % 2 == 0) 0xFFFB7185L else 0xFFF59E0BL,
        )
    }
}

object MapLibrary {

    val miamiBay = RealWorldMap(
        id = "miami_bay",
        name = "Miami Bay",
        country = "United States",
        coordsLabel = "25.76° N, 80.19° W",
        summary = "Art Deco boardwalk, Star Island causeway, turquoise reef, and marina helipad.",
        waterDeepHex = 0xFF0A324D,
        waterShallowHex = 0xFF1B8A9E,
        sandHex = 0xFFE6D1A5,
        landHex = 0xFF2B6E63,
        roadHex = 0xFF334155,
        bridgeHex = 0xFF64748B,
        accentHex = 0xFF38BDF8,
        sandZones = listOf(
            RectZone(120f, 120f, 820f, 2160f),
            RectZone(1460f, 220f, 800f, 1960f),
            RectZone(1030f, 920f, 340f, 440f),
        ),
        landZones = listOf(
            RectZone(150f, 160f, 680f, 2080f),
            RectZone(1580f, 260f, 650f, 1880f),
            RectZone(1065f, 955f, 270f, 370f),
        ),
        roadZones = listOf(
            RectZone(430f, 160f, 110f, 2080f),
            RectZone(1780f, 260f, 100f, 1880f),
            RectZone(150f, 1095f, 680f, 95f),
            RectZone(1580f, 1095f, 650f, 95f),
        ),
        bridgeZones = listOf(
            RectZone(810f, 1095f, 260f, 95f),
            RectZone(1330f, 1095f, 260f, 95f),
            RectZone(810f, 540f, 780f, 82f),
        ),
        buildings = listOf(
            RectZone(210f, 320f, 170f, 140f, 0xFFF28482, "DECO"),
            RectZone(210f, 660f, 170f, 170f, 0xFF84DCC6, "PLAZA"),
            RectZone(210f, 1340f, 175f, 180f, 0xFFF6BD60, "TOWER"),
            RectZone(210f, 1720f, 170f, 150f, 0xFF7BDFF2, "HOTEL"),
            RectZone(600f, 340f, 140f, 140f, 0xFFB298DC, "CLUB"),
            RectZone(1940f, 440f, 190f, 160f, 0xFFF28482, "BEACH"),
            RectZone(1940f, 1320f, 180f, 190f, 0xFF7BDFF2, "MARINA"),
            RectZone(1940f, 1700f, 180f, 150f, 0xFFF6BD60, "DOCK"),
            RectZone(1125f, 1015f, 150f, 60f, 0xFFE2E8F0, "VILLA"),
        ),
        landmarks = listOf(
            LandmarkRing(670f, 1140f, 72f, 0xFFF59E0B, "H", isHelipad = true),
            LandmarkRing(1200f, 1140f, 56f, 0xFF38BDF8, "STAR"),
            LandmarkRing(1700f, 660f, 68f, 0xFF34D399, "H", isHelipad = true),
        ),
        boostPads = listOf(
            BoostPad("mb_1", 920f, 1140f, 1f, 0f),
            BoostPad("mb_2", 1450f, 580f, -1f, 0f),
            BoostPad("mb_3", 485f, 880f, 0f, 1f),
        ),
        spawnX = 485f,
        spawnY = 1140f,
        vehicleSpawns = listOf(
            Triple(VehicleType.CAR, 520f, 1020f),
            Triple(VehicleType.CAR, 1825f, 1140f),
            Triple(VehicleType.HELI, 670f, 1140f),
            Triple(VehicleType.HELI, 1700f, 660f),
            Triple(VehicleType.SUB, 1200f, 1590f),
            Triple(VehicleType.SUB, 1180f, 360f),
        ),
        merchSpawns = listOf(
            Triple("harbor_cap", 1200f, 1265f),
            Triple("golden_drift", 485f, 440f),
            Triple("abyss_diver", 1200f, 1850f),
            Triple("coral_surf", 1680f, 1620f),
            Triple("skyline_wings", 1700f, 500f),
        ),
        supplySpawns = listOf(
            Pair(485f, 1460f),
            Pair(1200f, 580f),
            Pair(1825f, 840f),
            Pair(1660f, 1140f),
        ),
        botSpawns = listOf(
            Triple("Viper-01", 1200f, 1080f),
            Triple("WaveRunner", 1180f, 1480f),
            Triple("ArtDeco-X", 1820f, 1340f),
            Triple("Biscayne-9", 485f, 580f),
        ),
    )

    val tokyoHarbor = RealWorldMap(
        id = "tokyo_harbor",
        name = "Tokyo Harbor",
        country = "Japan",
        coordsLabel = "35.63° N, 139.77° E",
        summary = "Rainbow Bridge bay crossing, Odaiba neon blocks, shipping piers, and deep trench.",
        waterDeepHex = 0xFF0A1D37,
        waterShallowHex = 0xFF174E78,
        sandHex = 0xFF4B5563,
        landHex = 0xFF1E293B,
        roadHex = 0xFF334155,
        bridgeHex = 0xFF94A3B8,
        accentHex = 0xFFFB7185,
        sandZones = listOf(
            RectZone(160f, 160f, 2080f, 560f),
            RectZone(260f, 1460f, 1880f, 760f),
        ),
        landZones = listOf(
            RectZone(200f, 200f, 2000f, 480f),
            RectZone(320f, 1510f, 1760f, 660f),
            RectZone(1520f, 920f, 420f, 360f),
        ),
        roadZones = listOf(
            RectZone(200f, 420f, 2000f, 100f),
            RectZone(320f, 1760f, 1760f, 105f),
            RectZone(700f, 200f, 100f, 480f),
        ),
        bridgeZones = listOf(
            RectZone(700f, 660f, 110f, 880f),
            RectZone(1680f, 660f, 100f, 280f),
            RectZone(1680f, 1260f, 100f, 270f),
        ),
        buildings = listOf(
            RectZone(320f, 240f, 220f, 130f, 0xFFFB7185, "SHINBA"),
            RectZone(960f, 240f, 260f, 130f, 0xFF38BDF8, "TOWER"),
            RectZone(1460f, 240f, 240f, 130f, 0xFFA78BFA, "NEON"),
            RectZone(460f, 1920f, 260f, 170f, 0xFFF472B6, "ODAIBA"),
            RectZone(1020f, 1560f, 240f, 140f, 0xFF34D399, "DOCK"),
            RectZone(1500f, 1920f, 320f, 170f, 0xFFF59E0B, "PORT"),
            RectZone(1600f, 1020f, 180f, 140f, 0xFF60A5FA, "CUBE"),
        ),
        landmarks = listOf(
            LandmarkRing(1260f, 470f, 70f, 0xFFFB7185, "H", isHelipad = true),
            LandmarkRing(1260f, 1810f, 72f, 0xFF38BDF8, "H", isHelipad = true),
            LandmarkRing(755f, 1100f, 54f, 0xFFF59E0B, "SPAN"),
        ),
        boostPads = listOf(
            BoostPad("ty_1", 755f, 920f, 0f, 1f),
            BoostPad("ty_2", 755f, 1320f, 0f, -1f),
            BoostPad("ty_3", 1040f, 470f, 1f, 0f),
        ),
        spawnX = 755f,
        spawnY = 1780f,
        vehicleSpawns = listOf(
            Triple(VehicleType.CAR, 880f, 1810f),
            Triple(VehicleType.CAR, 520f, 470f),
            Triple(VehicleType.HELI, 1260f, 1810f),
            Triple(VehicleType.HELI, 1260f, 470f),
            Triple(VehicleType.SUB, 1160f, 1120f),
            Triple(VehicleType.SUB, 440f, 1080f),
        ),
        merchSpawns = listOf(
            Triple("tokyo_holo", 1720f, 1100f),
            Triple("golden_drift", 755f, 1100f),
            Triple("abyss_diver", 360f, 1100f),
            Triple("titan_visor", 1920f, 470f),
            Triple("skyline_wings", 1000f, 1810f),
        ),
        supplySpawns = listOf(
            Pair(755f, 470f),
            Pair(1160f, 1810f),
            Pair(1400f, 1100f),
            Pair(560f, 1810f),
        ),
        botSpawns = listOf(
            Triple("Kitsune-7", 1120f, 470f),
            Triple("Rainbow-2", 755f, 1040f),
            Triple("Harbor-Bot", 1560f, 1810f),
            Triple("Trench-Sub", 1100f, 1020f),
        ),
    )

    val sydneyCove = RealWorldMap(
        id = "sydney_cove",
        name = "Sydney Cove",
        country = "Australia",
        coordsLabel = "33.86° S, 151.21° E",
        summary = "Sail-roof Opera headland, Harbour Bridge arch, coral channel, and Circular Quay.",
        waterDeepHex = 0xFF0A2E47,
        waterShallowHex = 0xFF1F7A9C,
        sandHex = 0xFFE9D8A6,
        landHex = 0xFF2D6A4F,
        roadHex = 0xFF3F4E5C,
        bridgeHex = 0xFF7B8FA3,
        accentHex = 0xFF34D399,
        sandZones = listOf(
            RectZone(140f, 1540f, 2120f, 700f),
            RectZone(150f, 160f, 680f, 640f),
            RectZone(1480f, 220f, 740f, 580f),
        ),
        landZones = listOf(
            RectZone(190f, 1600f, 2020f, 590f),
            RectZone(200f, 200f, 580f, 540f),
            RectZone(1540f, 260f, 620f, 480f),
        ),
        roadZones = listOf(
            RectZone(190f, 1860f, 2020f, 100f),
            RectZone(1120f, 1600f, 120f, 590f),
        ),
        bridgeZones = listOf(
            RectZone(540f, 700f, 110f, 920f),
            RectZone(1760f, 700f, 100f, 920f),
        ),
        buildings = listOf(
            RectZone(1050f, 1460f, 280f, 120f, 0xFFF8FAFC, "OPERA"),
            RectZone(310f, 1980f, 240f, 150f, 0xFF34D399, "QUAY"),
            RectZone(1460f, 1980f, 260f, 150f, 0xFF38BDF8, "PARK"),
            RectZone(260f, 280f, 200f, 160f, 0xFFF59E0B, "NORTH"),
            RectZone(1680f, 340f, 220f, 150f, 0xFFE2E8F0, "POINT"),
        ),
        landmarks = listOf(
            LandmarkRing(460f, 1740f, 68f, 0xFF34D399, "H", isHelipad = true),
            LandmarkRing(1190f, 1510f, 80f, 0xFFF8FAFC, "OPERA"),
            LandmarkRing(1840f, 560f, 68f, 0xFFF59E0B, "H", isHelipad = true),
        ),
        boostPads = listOf(
            BoostPad("sy_1", 595f, 1260f, 0f, -1f),
            BoostPad("sy_2", 1810f, 1080f, 0f, 1f),
        ),
        spawnX = 880f,
        spawnY = 1900f,
        vehicleSpawns = listOf(
            Triple(VehicleType.CAR, 940f, 1900f),
            Triple(VehicleType.CAR, 1520f, 1900f),
            Triple(VehicleType.HELI, 460f, 1740f),
            Triple(VehicleType.HELI, 1840f, 560f),
            Triple(VehicleType.SUB, 1180f, 1040f),
            Triple(VehicleType.SUB, 1180f, 440f),
        ),
        merchSpawns = listOf(
            Triple("coral_surf", 1180f, 1140f),
            Triple("harbor_cap", 595f, 1100f),
            Triple("abyss_diver", 1180f, 620f),
            Triple("skyline_wings", 1980f, 1780f),
            Triple("neon_jacket", 340f, 580f),
        ),
        supplySpawns = listOf(
            Pair(1180f, 1740f),
            Pair(595f, 1460f),
            Pair(1810f, 1460f),
            Pair(1180f, 940f),
        ),
        botSpawns = listOf(
            Triple("Coral-5", 1180f, 1280f),
            Triple("Bridge-Ace", 595f, 980f),
            Triple("Harbour-X", 1560f, 1740f),
            Triple("Reef-Scout", 1180f, 700f),
        ),
    )

    val sfBay = RealWorldMap(
        id = "sf_bay",
        name = "San Francisco Bay",
        country = "United States",
        coordsLabel = "37.82° N, 122.42° W",
        summary = "Golden Gate span, Alcatraz island fortress, Pier 39 boardwalk, and foggy strait.",
        waterDeepHex = 0xFF0E293D,
        waterShallowHex = 0xFF285F7A,
        sandHex = 0xFFC5B9A5,
        landHex = 0xFF3E5641,
        roadHex = 0xFF374151,
        bridgeHex = 0xFFDC2626,
        accentHex = 0xFFF59E0B,
        sandZones = listOf(
            RectZone(160f, 1620f, 2080f, 620f),
            RectZone(900f, 760f, 600f, 440f),
            RectZone(180f, 140f, 2040f, 340f),
        ),
        landZones = listOf(
            RectZone(220f, 1680f, 1960f, 510f),
            RectZone(940f, 800f, 520f, 360f),
            RectZone(240f, 180f, 1920f, 260f),
        ),
        roadZones = listOf(
            RectZone(220f, 1880f, 1960f, 100f),
            RectZone(240f, 280f, 1920f, 90f),
        ),
        bridgeZones = listOf(
            RectZone(540f, 420f, 125f, 1280f),
        ),
        buildings = listOf(
            RectZone(1060f, 880f, 280f, 180f, 0xFF94A3B8, "ROCK"),
            RectZone(860f, 1720f, 180f, 100f, 0xFFF59E0B, "PIER 39"),
            RectZone(1460f, 1720f, 220f, 100f, 0xFFE2E8F0, "WHARF"),
            RectZone(340f, 1990f, 220f, 140f, 0xFF38BDF8, "HILL"),
            RectZone(1760f, 1990f, 240f, 140f, 0xFFFB7185, "EMBARC"),
        ),
        landmarks = listOf(
            LandmarkRing(1200f, 1100f, 62f, 0xFFF59E0B, "H", isHelipad = true),
            LandmarkRing(1820f, 1840f, 68f, 0xFFDC2626, "H", isHelipad = true),
            LandmarkRing(602f, 1040f, 58f, 0xFFDC2626, "GATE"),
        ),
        boostPads = listOf(
            BoostPad("sf_1", 602f, 1340f, 0f, -1f),
            BoostPad("sf_2", 602f, 760f, 0f, 1f),
        ),
        spawnX = 980f,
        spawnY = 1920f,
        vehicleSpawns = listOf(
            Triple(VehicleType.CAR, 1060f, 1920f),
            Triple(VehicleType.CAR, 602f, 1660f),
            Triple(VehicleType.HELI, 1200f, 1100f),
            Triple(VehicleType.HELI, 1820f, 1840f),
            Triple(VehicleType.SUB, 1200f, 1420f),
            Triple(VehicleType.SUB, 1680f, 940f),
        ),
        merchSpawns = listOf(
            Triple("titan_visor", 1200f, 840f),
            Triple("golden_drift", 602f, 1040f),
            Triple("abyss_diver", 1640f, 1220f),
            Triple("harbor_cap", 1200f, 320f),
            Triple("tokyo_holo", 1960f, 1880f),
        ),
        supplySpawns = listOf(
            Pair(920f, 1920f),
            Pair(1520f, 1920f),
            Pair(1200f, 1080f),
            Pair(602f, 640f),
        ),
        botSpawns = listOf(
            Triple("Warden-01", 1200f, 1020f),
            Triple("FogRunner", 602f, 880f),
            Triple("Pier-Ops", 1560f, 1920f),
            Triple("Strait-Sub", 1500f, 1320f),
        ),
    )

    val allMaps: List<RealWorldMap> = listOf(miamiBay, tokyoHarbor, sydneyCove, sfBay)

    fun byId(id: String): RealWorldMap = allMaps.firstOrNull { it.id == id } ?: miamiBay
}
