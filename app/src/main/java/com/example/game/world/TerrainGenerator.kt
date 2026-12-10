package com.example.game.world

import com.example.game.math.MathUtil
import com.example.game.math.Noise2D
import com.example.game.math.Vec3
import com.example.game.model.TerrainType
import com.example.game.model.Viewpoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class RockCollider(
    val x: Float,
    val y: Float,
    val z: Float,
    val radiusX: Float,
    val radiusY: Float,
    val radiusZ: Float,
    val yaw: Float
)

data class BridgeSpec(
    val centerX: Float,
    val centerZ: Float,
    val deckY: Float,
    val length: Float,
    val width: Float,
    val yawRad: Float
)

data class PropInstance(
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val yaw: Float,
    val variant: Float
)

data class CabinSpec(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float
)

data class WaterfallSpec(
    val topX: Float,
    val topY: Float,
    val topZ: Float,
    val bottomY: Float,
    val width: Float,
    val yawRad: Float,
    val plungeRadius: Float
)

data class LookoutTowerSpec(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float
)

data class PierSpec(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float
)

/** Reusable zero-allocation output struct for high-frequency physics surface queries. */
class SurfaceSample(
    var height: Float = 0f,
    var type: TerrainType = TerrainType.GRASS
)

private class BridgeFastCache(
    val centerX: Float,
    val centerZ: Float,
    val deckY: Float,
    val halfL: Float,
    val halfW: Float,
    val boundR: Float,
    val cosNegYaw: Float,
    val sinNegYaw: Float
)

private class TrailSegment(
    val ax: Float,
    val az: Float,
    val bx: Float,
    val bz: Float,
    val dx: Float,
    val dz: Float,
    val lenSq: Float,
    val halfWidth: Float,
    val mudBias: Float,
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float
)

/**
 * Rich procedural open-world terrain generator for GREEN VALLEY (380m x 380m):
 * - Domain-warped non-repetitive alpine mountain amphitheater (Eagle Crest, Granite Spire, Pine Ridge)
 * - Organic hand-authored winding logging roads, mountain switchbacks & secret backcountry spurs
 * - Winding Green Valley River, tributary waterfall creek, emerald plunge pool & alpine lake
 * - Two multi-tier animated cliff waterfalls (Emerald Falls & Alpine Twin Cascade)
 * - 3 timber bridges, 3 alpine cabins, a Fire Lookout Tower, lakeside wooden pier,
 *   9 viewpoints including 3 hidden exploration areas, and dense multi-layered forests.
 */
class TerrainGenerator {
    companion object {
        const val WORLD_HALF_SIZE = 190f // 380m x 380m explorable alpine valley
        const val GRID_RES = 160         // 161x161 vertices -> ~2.37m crisp geological relief
        const val WATER_LEVEL = -1.6f
    }

    val bridges: List<BridgeSpec>
    val waterfalls: List<WaterfallSpec>
    val rocks: List<RockCollider>
    val pineTrees: List<PropInstance>
    val birchTrees: List<PropInstance>
    val bushes: List<PropInstance>
    val ferns: List<PropInstance>
    val grassTufts: List<PropInstance>
    val reeds: List<PropInstance>
    val fallenLogs: List<PropInstance>
    val fencePosts: List<PropInstance>
    val cabins: List<CabinSpec>
    val lookoutTowers: List<LookoutTowerSpec>
    val piers: List<PierSpec>
    val viewpoints: List<Viewpoint>

    private val trailSegments: List<TrailSegment>

    // Fast height grid cache for O(1) bilinear queries during physics & rendering
    private val heightGrid = FloatArray((GRID_RES + 1) * (GRID_RES + 1))
    val miniMapRes = 64
    val miniMapTypes = Array(miniMapRes * miniMapRes) { TerrainType.GRASS }
    val miniMapHeights = FloatArray(miniMapRes * miniMapRes)

    // Precomputed bridge transforms for zero-trig O(1) AABB bridge queries
    private val bridgeCache: Array<BridgeFastCache>

    // Uniform 2D CSR Spatial Hash Grids (32x32 cells over 380m x 380m -> ~11.9m cells)
    // Eliminates O(N) scans over 230 rocks & 2,270+ trees during 240Hz physics substeps!
    @PublishedApi internal val spatialGridDim = 32
    private val spatialCellSize = (WORLD_HALF_SIZE * 2f) / spatialGridDim
    @PublishedApi internal val invSpatialCellSize = 1f / spatialCellSize

    // Flat primitive rock collider arrays + CSR cell index
    private val rockX: FloatArray
    private val rockY: FloatArray
    private val rockZ: FloatArray
    private val rockRX: FloatArray
    private val rockRY: FloatArray
    private val rockRZ: FloatArray
    private val rockMaxR: FloatArray
    private val rockCellOffsets: IntArray
    private val rockCellIndices: IntArray

    // Flat primitive solid obstacle arrays (pines, birches, cabins, lookout towers) + CSR cell index
    @PublishedApi internal val obstacleX: FloatArray
    @PublishedApi internal val obstacleZ: FloatArray
    @PublishedApi internal val obstacleR: FloatArray
    @PublishedApi internal val obsCellOffsets: IntArray
    @PublishedApi internal val obsCellIndices: IntArray

    init {
        trailSegments = buildOrganicTrailNetwork()

        val step = (WORLD_HALF_SIZE * 2f) / GRID_RES
        for (gz in 0..GRID_RES) {
            val z = -WORLD_HALF_SIZE + gz * step
            for (gx in 0..GRID_RES) {
                val x = -WORLD_HALF_SIZE + gx * step
                heightGrid[gz * (GRID_RES + 1) + gx] = computeAnalyticalHeight(x, z)
            }
        }
        // Gentle 1-pass organic height smoothing removes any faceted micro-jitter while preserving cliffs & valleys
        val stride = GRID_RES + 1
        val smoothed = heightGrid.copyOf()
        for (gz in 1 until GRID_RES) {
            val row = gz * stride
            for (gx in 1 until GRID_RES) {
                val c = heightGrid[row + gx]
                val avg = (
                    heightGrid[row + gx - 1] + heightGrid[row + gx + 1] +
                    heightGrid[row - stride + gx] + heightGrid[row + stride + gx]
                ) * 0.25f
                // Preserve dramatic cliff walls (>2.6m neighbor delta) while smoothing rolling meadows & slopes
                val delta = abs(avg - c)
                val blend = if (delta > 2.4f) 0.10f else 0.34f
                smoothed[row + gx] = c + (avg - c) * blend
            }
        }
        System.arraycopy(smoothed, 0, heightGrid, 0, heightGrid.size)

        // Three scenic wooden bridges: 2 main Green Valley River truss bridges + 1 waterfall creek plank bridge
        val bridge1Z = 18f
        val bridge1X = riverCenterX(bridge1Z)
        val bridge2Z = -58f
        val bridge2X = riverCenterX(bridge2Z)
        val bridge3X = -32f
        val bridge3Z = -9f

        bridges = listOf(
            BridgeSpec(
                centerX = bridge1X,
                centerZ = bridge1Z,
                deckY = WATER_LEVEL + 1.60f,
                length = 23f,
                width = 5.4f,
                yawRad = 0.08f
            ),
            BridgeSpec(
                centerX = bridge2X,
                centerZ = bridge2Z,
                deckY = WATER_LEVEL + 1.68f,
                length = 22f,
                width = 5.2f,
                yawRad = -0.18f
            ),
            BridgeSpec(
                centerX = bridge3X,
                centerZ = bridge3Z,
                deckY = WATER_LEVEL + 1.35f,
                length = 14.5f,
                width = 4.6f,
                yawRad = 1.38f
            )
        )

        // Precompute fast bridge lookup cache immediately so prop generators & queries use zero-trig O(1) AABB checks
        bridgeCache = Array(bridges.size) { i ->
            val b = bridges[i]
            val halfL = b.length * 0.5f
            val halfW = b.width * 0.5f
            val boundR = sqrt((halfL + 4.8f) * (halfL + 4.8f) + halfW * halfW)
            BridgeFastCache(
                centerX = b.centerX,
                centerZ = b.centerZ,
                deckY = b.deckY,
                halfL = halfL,
                halfW = halfW,
                boundR = boundR,
                cosNegYaw = cos(-b.yawRad),
                sinNegYaw = sin(-b.yawRad)
            )
        }

        // Two dramatic multi-tier animated waterfalls plunging down rocky cliffs
        val falls1TopY = sampleTerrainHeight(-74f, -15f).coerceAtLeast(10.5f)
        val falls2TopY = sampleTerrainHeight(59f, -104f).coerceAtLeast(14.0f)
        waterfalls = listOf(
            // Emerald Falls plunging eastward into the hidden Emerald Falls plunge pool
            WaterfallSpec(
                topX = -71.5f,
                topY = falls1TopY + 0.35f,
                topZ = -15f,
                bottomY = WATER_LEVEL - 0.15f,
                width = 6.8f,
                yawRad = 1.52f, // flows +X into (-61, -15) plunge pool
                plungeRadius = 6.5f
            ),
            // Alpine Twin Cascade plunging south-southwest from Granite Spire cliff into upper river basin
            WaterfallSpec(
                topX = 56f,
                topY = falls2TopY + 0.4f,
                topZ = -99f,
                bottomY = WATER_LEVEL - 0.10f,
                width = 8.2f,
                yawRad = 0.32f, // flows roughly +Z/+X down northern escarpment
                plungeRadius = 7.2f
            )
        )

        // 9 viewpoints: 6 iconic trail destinations + 3 hidden backcountry exploration areas
        viewpoints = listOf(
            Viewpoint(
                id = "vp_basecamp",
                name = "Pine Valley Overlook",
                description = "Starting trailhead overlooking Green Valley River, timber bridge, and alpine peaks.",
                x = -24f,
                z = 24f,
                spawnYawRad = 1.45f,
                terrainHighlight = TerrainType.GRAVEL
            ),
            Viewpoint(
                id = "vp_bridge",
                name = "Timber Crossing",
                description = "Hand-built log truss bridge spanning the emerald Green Valley River.",
                x = bridge1X - 15f,
                z = bridge1Z + 2f,
                spawnYawRad = 1.55f,
                terrainHighlight = TerrainType.WOOD_BRIDGE
            ),
            Viewpoint(
                id = "vp_mud_hollow",
                name = "Muddy Hollow Bog",
                description = "Deep wheel-rutted logging mud pits—engage 4x4 AWD to power through.",
                x = 52f,
                z = 46f,
                spawnYawRad = 0.38f,
                terrainHighlight = TerrainType.MUD
            ),
            Viewpoint(
                id = "vp_emerald_ford",
                name = "Emerald River Ford",
                description = "Shallow rocky water crossing bordered by warm golden riverbanks.",
                x = riverCenterX(76f) - 10f,
                z = 76f,
                spawnYawRad = 1.42f,
                terrainHighlight = TerrainType.WATER
            ),
            Viewpoint(
                id = "vp_boulder_ridge",
                name = "Boulder Crawl Ridge",
                description = "Technical granite rock garden beneath the northern cascade cliff.",
                x = 74f,
                z = -38f,
                spawnYawRad = -0.58f,
                terrainHighlight = TerrainType.ROCK
            ),
            Viewpoint(
                id = "vp_snow_pass",
                name = "Alpine Snow Pass",
                description = "High mountain switchback summit dusted with slippery glacial snow.",
                x = -62f,
                z = -96f,
                spawnYawRad = 2.15f,
                terrainHighlight = TerrainType.SNOW
            ),
            // ---- 3 HIDDEN EXPLORATION AREAS ----
            Viewpoint(
                id = "vp_emerald_falls",
                name = "Hidden: Emerald Falls Grotto",
                description = "Secluded mist-veiled waterfall plunge pool tucked behind the western cliff.",
                x = -51f,
                z = -15f,
                spawnYawRad = -1.55f,
                terrainHighlight = TerrainType.WATER
            ),
            Viewpoint(
                id = "vp_smugglers_canyon",
                name = "Hidden: Smuggler's Mossy Canyon",
                description = "Secret boulder-walled logging ravine hidden beyond the southwest alpine lake.",
                x = -92f,
                z = 54f,
                spawnYawRad = -0.35f,
                terrainHighlight = TerrainType.MUD
            ),
            Viewpoint(
                id = "vp_fire_lookout",
                name = "Hidden: Old Fire Lookout Summit",
                description = "Elevated ridge-top ranger fire tower commanding panoramic valley views.",
                x = 92f,
                z = 82f,
                spawnYawRad = -2.35f,
                terrainHighlight = TerrainType.ROCK
            )
        )

        // Three scenic backcountry cabins (Basecamp Outpost, Lakeside Fishing Shack, Hidden Canyon Cabin)
        val cabin1X = -35f; val cabin1Z = 14f
        val cabin2X = -51f; val cabin2Z = 56f
        val cabin3X = -86f; val cabin3Z = 42f
        cabins = listOf(
            CabinSpec(cabin1X, sampleTerrainHeight(cabin1X, cabin1Z) - 0.14f, cabin1Z, 0.52f),
            CabinSpec(cabin2X, sampleTerrainHeight(cabin2X, cabin2Z) - 0.14f, cabin2Z, -0.78f),
            CabinSpec(cabin3X, sampleTerrainHeight(cabin3X, cabin3Z) - 0.14f, cabin3Z, 1.15f)
        )

        // Elevated Timber Fire Lookout Tower atop the SE ridge summit
        val towerX = 99f; val towerZ = 88f
        lookoutTowers = listOf(
            LookoutTowerSpec(towerX, sampleTerrainHeight(towerX, towerZ) - 0.18f, towerZ, -2.35f)
        )

        // Rustic Wooden Fishing Pier extending into the SW Alpine Lake
        piers = listOf(
            PierSpec(-56.5f, WATER_LEVEL + 0.55f, 60.5f, -0.32f)
        )

        // Populate dense, naturally clustered forest, undergrowth, boulders & trail details
        rocks = generateRocks()
        pineTrees = generatePineTrees()
        birchTrees = generateBirchTrees()
        bushes = generateBushes()
        ferns = generateFerns()
        grassTufts = generateGrass()
        reeds = generateRiverReeds()
        fallenLogs = generateFallenLogs()
        fencePosts = generateFencePosts()

        // Flatten rock colliders into primitive arrays & build 2D spatial CSR grid
        val rc = rocks.size
        rockX = FloatArray(rc); rockY = FloatArray(rc); rockZ = FloatArray(rc)
        rockRX = FloatArray(rc); rockRY = FloatArray(rc); rockRZ = FloatArray(rc)
        rockMaxR = FloatArray(rc)
        for (i in 0 until rc) {
            val r = rocks[i]
            rockX[i] = r.x; rockY[i] = r.y; rockZ[i] = r.z
            rockRX[i] = r.radiusX; rockRY[i] = r.radiusY; rockRZ[i] = r.radiusZ
            rockMaxR[i] = max(r.radiusX, r.radiusZ)
        }
        val (rOff, rIdx) = buildSpatialCsr(rockX, rockZ, rockMaxR)
        rockCellOffsets = rOff
        rockCellIndices = rIdx

        // Flatten all solid vertical obstacles (pines, birches, cabins, lookout towers) into spatial CSR grid
        val totalObs = pineTrees.size + birchTrees.size + cabins.size + lookoutTowers.size
        obstacleX = FloatArray(totalObs)
        obstacleZ = FloatArray(totalObs)
        obstacleR = FloatArray(totalObs)
        var oi = 0
        for (t in pineTrees) {
            obstacleX[oi] = t.x; obstacleZ[oi] = t.z; obstacleR[oi] = 0.42f * t.scale; oi++
        }
        for (b in birchTrees) {
            obstacleX[oi] = b.x; obstacleZ[oi] = b.z; obstacleR[oi] = 0.28f * b.scale; oi++
        }
        for (c in cabins) {
            obstacleX[oi] = c.x; obstacleZ[oi] = c.z; obstacleR[oi] = 3.65f; oi++
        }
        for (t in lookoutTowers) {
            obstacleX[oi] = t.x; obstacleZ[oi] = t.z; obstacleR[oi] = 2.85f; oi++
        }
        val (oOff, oIdx) = buildSpatialCsr(obstacleX, obstacleZ, obstacleR)
        obsCellOffsets = oOff
        obsCellIndices = oIdx

        buildMiniMapCache()
    }

    private fun cellCoord(worldCoord: Float): Int =
        ((worldCoord + WORLD_HALF_SIZE) * invSpatialCellSize).toInt().coerceIn(0, spatialGridDim - 1)

    /** Builds a compact Compressed Sparse Row (CSR) 2D spatial index with zero runtime allocations. */
    private fun buildSpatialCsr(
        xs: FloatArray,
        zs: FloatArray,
        radii: FloatArray
    ): Pair<IntArray, IntArray> {
        val totalCells = spatialGridDim * spatialGridDim
        val counts = IntArray(totalCells)
        val n = xs.size
        for (i in 0 until n) {
            val r = radii[i] + 0.25f
            val minCx = cellCoord(xs[i] - r)
            val maxCx = cellCoord(xs[i] + r)
            val minCz = cellCoord(zs[i] - r)
            val maxCz = cellCoord(zs[i] + r)
            for (cz in minCz..maxCz) {
                val row = cz * spatialGridDim
                for (cx in minCx..maxCx) {
                    counts[row + cx]++
                }
            }
        }
        val offsets = IntArray(totalCells + 1)
        var running = 0
        for (c in 0 until totalCells) {
            offsets[c] = running
            running += counts[c]
        }
        offsets[totalCells] = running

        val indices = IntArray(running)
        val cursor = offsets.copyOf()
        for (i in 0 until n) {
            val r = radii[i] + 0.25f
            val minCx = cellCoord(xs[i] - r)
            val maxCx = cellCoord(xs[i] + r)
            val minCz = cellCoord(zs[i] - r)
            val maxCz = cellCoord(zs[i] + r)
            for (cz in minCz..maxCz) {
                val row = cz * spatialGridDim
                for (cx in minCx..maxCx) {
                    val cell = row + cx
                    indices[cursor[cell]++] = i
                }
            }
        }
        return Pair(offsets, indices)
    }

    /** Zero-allocation spatial broadphase visitor for vehicle-vs-obstacle collisions. */
    inline fun visitNearbyObstacles(
        x: Float,
        z: Float,
        queryRadius: Float,
        action: (cx: Float, cz: Float, radius: Float) -> Unit
    ) {
        val minCx = ((x - queryRadius + WORLD_HALF_SIZE) * invSpatialCellSize).toInt().coerceIn(0, spatialGridDim - 1)
        val maxCx = ((x + queryRadius + WORLD_HALF_SIZE) * invSpatialCellSize).toInt().coerceIn(0, spatialGridDim - 1)
        val minCz = ((z - queryRadius + WORLD_HALF_SIZE) * invSpatialCellSize).toInt().coerceIn(0, spatialGridDim - 1)
        val maxCz = ((z + queryRadius + WORLD_HALF_SIZE) * invSpatialCellSize).toInt().coerceIn(0, spatialGridDim - 1)
        for (cz in minCz..maxCz) {
            val row = cz * spatialGridDim
            for (cx in minCx..maxCx) {
                val cell = row + cx
                val start = obsCellOffsets[cell]
                val end = obsCellOffsets[cell + 1]
                for (k in start until end) {
                    val idx = obsCellIndices[k]
                    action(obstacleX[idx], obstacleZ[idx], obstacleR[idx])
                }
            }
        }
    }

    /** Builds organic multi-branch backcountry logging trails, switchbacks & hidden spurs */
    private fun buildOrganicTrailNetwork(): List<TrailSegment> {
        val segs = ArrayList<TrailSegment>(160)

        fun addTrail(points: List<Pair<Float, Float>>, halfWidth: Float, mudBias: Float) {
            for (i in 0 until points.size - 1) {
                val (ax, az) = points[i]
                val (bx, bz) = points[i + 1]
                val dx = bx - ax
                val dz = bz - az
                val lenSq = max(0.001f, dx * dx + dz * dz)
                val pad = halfWidth + 14f
                segs.add(
                    TrailSegment(
                        ax, az, bx, bz, dx, dz, lenSq, halfWidth, mudBias,
                        min(ax, bx) - pad, max(ax, bx) + pad,
                        min(az, bz) - pad, max(az, bz) + pad
                    )
                )
            }
        }

        // 1. Main Valley Loop: Basecamp -> Timber Bridge 1 -> Muddy Hollow -> Emerald Ford -> Alpine Lake -> Basecamp
        val b1x = riverCenterX(18f)
        val fordX = riverCenterX(76f)
        addTrail(
            listOf(
                -24f to 24f,
                -10f to 22f,
                (b1x - 14f) to 19f,
                b1x to 18f,
                (b1x + 15f) to 20f,
                40f to 31f,
                52f to 46f,
                56f to 62f,
                44f to 74f,
                (fordX + 10f) to 76f,
                (fordX - 10f) to 76f,
                -12f to 78f,
                -36f to 70f,
                -46f to 52f,
                -38f to 36f,
                -24f to 24f
            ),
            halfWidth = 4.2f,
            mudBias = 0.55f
        )

        // 2. Northern Mountain Switchback Loop: Basecamp -> Bridge 3 -> Bridge 2 -> Boulder Ridge -> Muddy Hollow
        val b2x = riverCenterX(-58f)
        addTrail(
            listOf(
                -24f to 24f,
                -29f to 8f,
                -32f to -9f,
                -26f to -28f,
                -14f to -46f,
                (b2x - 13f) to -56f,
                b2x to -58f,
                (b2x + 15f) to -59f,
                46f to -54f,
                64f to -46f,
                74f to -38f,
                68f to -14f,
                56f to 10f,
                52f to 46f
            ),
            halfWidth = 3.9f,
            mudBias = 0.42f
        )

        // 3. Alpine Snow Pass Switchbacks (climbing NW high ridges from Bridge 2)
        addTrail(
            listOf(
                (b2x - 13f) to -56f,
                -28f to -64f,
                -46f to -72f,
                -36f to -86f,
                -54f to -92f,
                -62f to -96f,
                -78f to -84f,
                -68f to -62f,
                -48f to -46f,
                -26f to -28f
            ),
            halfWidth = 3.6f,
            mudBias = 0.25f
        )

        // 4. Hidden Spur A: Emerald Falls Creek Trail (to hidden waterfall grotto)
        addTrail(
            listOf(
                -32f to -9f,
                -42f to -12f,
                -51f to -15f
            ),
            halfWidth = 3.4f,
            mudBias = 0.72f
        )

        // 5. Hidden Spur B: Smuggler's Mossy Canyon Secret Backtrail (behind alpine lake)
        addTrail(
            listOf(
                -46f to 52f,
                -62f to 40f,
                -78f to 42f,
                -92f to 54f,
                -96f to 70f,
                -82f to 82f,
                -58f to 80f,
                -36f to 70f
            ),
            halfWidth = 3.2f,
            mudBias = 0.85f
        )

        // 6. Hidden Spur C: Fire Lookout Summit Switchback Climb (SE mountain ridge)
        addTrail(
            listOf(
                56f to 62f,
                72f to 64f,
                84f to 72f,
                92f to 82f
            ),
            halfWidth = 3.4f,
            mudBias = 0.48f
        )

        return segs
    }

    fun riverCenterX(z: Float): Float {
        return 11f + sin(z * 0.021f + 0.2f) * 25f + cos(z * 0.0085f - 0.4f) * 11f + sin(z * 0.047f) * 2.8f
    }

    /** Returns distance to nearest organic trail centerline (fast AABB-culled polyline query). */
    fun roadDistance(x: Float, z: Float): Float {
        var bestSq = 99999f
        for (s in trailSegments) {
            if (x < s.minX || x > s.maxX || z < s.minZ || z > s.maxZ) continue
            val t = MathUtil.clamp(((x - s.ax) * s.dx + (z - s.az) * s.dz) / s.lenSq, 0f, 1f)
            val px = s.ax + s.dx * t
            val pz = s.az + s.dz * t
            val ex = x - px
            val ez = z - pz
            val d2 = ex * ex + ez * ez
            if (d2 < bestSq) bestSq = d2
        }
        // Subtle organic shoulder wobble so trails never look artificially straight
        val wobble = (Noise2D.valueNoise(x * 0.09f + 3.1f, z * 0.09f - 5.4f) - 0.5f) * 0.85f
        return max(0f, sqrt(bestSq) + wobble)
    }

    private fun trailMudBiasAt(x: Float, z: Float): Float {
        var bestSq = 99999f
        var bias = 0f
        for (s in trailSegments) {
            if (x < s.minX || x > s.maxX || z < s.minZ || z > s.maxZ) continue
            val t = MathUtil.clamp(((x - s.ax) * s.dx + (z - s.az) * s.dz) / s.lenSq, 0f, 1f)
            val px = s.ax + s.dx * t
            val pz = s.az + s.dz * t
            val d2 = (x - px) * (x - px) + (z - pz) * (z - pz)
            if (d2 < bestSq) {
                bestSq = d2
                bias = s.mudBias
            }
        }
        return if (bestSq < 32f) bias else 0f
    }

    fun mudFactor(x: Float, z: Float): Float {
        val bog1 = exp(-(((x - 54f) * (x - 54f) + (z - 46f) * (z - 46f)) / (27f * 27f)))
        val bog2 = exp(-(((x - 36f) * (x - 36f) + (z + 10f) * (z + 10f)) / (19f * 19f)))
        val canyonBog = exp(-(((x + 92f) * (x + 92f) + (z - 56f) * (z - 56f)) / (18f * 18f))) * 0.92f
        val rd = roadDistance(x, z)
        val trailMud = if (rd < 5.0f) {
            val n = Noise2D.valueNoise(x * 0.068f + 12f, z * 0.068f - 4f)
            val bias = trailMudBiasAt(x, z)
            val thresh = 0.62f - bias * 0.24f
            if (n > thresh) MathUtil.smoothstep(thresh, thresh + 0.22f, n) * (0.65f + bias * 0.35f) else 0f
        } else {
            0f
        }
        return MathUtil.clamp(max(max(bog1, bog2), max(canyonBog, trailMud)), 0f, 1f)
    }

    /** Tributary creek centerline connecting Emerald Falls plunge pool (-62, -15) east to Green Valley River */
    private fun creekCenterZ(x: Float): Float {
        return -15f + sin((x + 60f) * 0.075f) * 4.2f + (x + 60f) * 0.14f
    }

    private fun computeAnalyticalHeight(x: Float, z: Float): Float {
        // 1. Domain Warping: breaks up all grid/procedural repetition into sweeping natural geology!
        val warpX = x + Noise2D.fbm(x * 0.011f + 4.3f, z * 0.011f - 2.7f, 3) * 26f
        val warpZ = z + Noise2D.fbm(x * 0.011f - 11.2f, z * 0.011f + 7.9f, 3) * 26f

        // 2. Dramatic Natural Mountain Amphitheater with Twin Alpine Massifs & Ridge Spurs
        val distFromCenter = sqrt(x * x + z * z)
        val rimFactor = MathUtil.smoothstep(78f, 184f, distFromCenter)
        val mountainRidges = Noise2D.ridged(warpX * 0.0082f + 2.4f, warpZ * 0.0082f - 1.9f, 5)
        val secondarySpurs = Noise2D.ridged(warpX * 0.0165f - 6.1f, warpZ * 0.0165f + 3.2f, 4)
        val sharpPeaks = mountainRidges * mountainRidges

        val rawRim = rimFactor * (26f + mountainRidges * 40f + sharpPeaks * 24f + secondarySpurs * 12f)
        val terrace = sin(rawRim * 0.38f + secondarySpurs * 2.2f) * 0.65f * rimFactor
        val rimHeight = rawRim + terrace

        // Named Macro Landmarks (distinct silhouettes instead of uniform ring!)
        // Eagle Crest Peak (NW)
        val eagleD2 = (x + 122f) * (x + 122f) + (z + 118f) * (z + 118f)
        val eaglePeak = exp(-eagleD2 / (58f * 58f)) * (32f + mountainRidges * 22f)

        // Granite Spire Peak (NE) + Waterfall Cliff Shelf
        val spireD2 = (x - 110f) * (x - 110f) + (z + 114f) * (z + 114f)
        val spirePeak = exp(-spireD2 / (56f * 56f)) * (30f + mountainRidges * 20f)

        // Northern Alpine Snow Highland Pass
        val northHighland = MathUtil.smoothstep(-38f, -124f, z) * (16.5f + mountainRidges * 15f)

        // SE Fire Lookout Summit Ridge (climbable scenic peak at (94, 84))
        val lookoutD2 = (x - 96f) * (x - 96f) + (z - 84f) * (z - 84f)
        val lookoutHill = exp(-lookoutD2 / (36f * 36f)) * 18.5f

        // West Emerald Falls Escarpment Shelf (creates real vertical rocky cliff behind waterfall!)
        val cliffShelf = MathUtil.smoothstep(-65f, -74f, x) *
            exp(-((z + 15f) * (z + 15f)) / (28f * 28f)) * 13.5f

        // NE Alpine Twin Cascade Cliff Wall (vertical granite drop around z = -98)
        val northCascadeShelf = MathUtil.smoothstep(-91f, -101f, z) *
            exp(-((x - 56f) * (x - 56f)) / (24f * 24f)) * 16.5f

        // 3. Domain-warped rolling hills, natural erosion gullies & micro-relief
        val rolling = Noise2D.fbm(warpX * 0.014f, warpZ * 0.014f, 4) * 9.8f
        val detail = Noise2D.fbm(x * 0.048f + 7.3f, z * 0.048f + 2.1f, 3) * 1.65f
        val microRelief = Noise2D.fbm(x * 0.135f - 2.4f, z * 0.135f + 5.7f, 2) * 0.38f

        // Organic road grading with slightly crowned cross-section & cut-bank shoulders
        val rd = roadDistance(x, z)
        val roadFlatten = 1f - MathUtil.smoothstep(2.6f, 9.6f, rd)
        val roadCrown = (1f - MathUtil.smoothstep(0f, 3.4f, rd)) * 0.14f

        var h = 2.6f +
            rolling * (1f - roadFlatten * 0.44f) +
            detail * (1f - roadFlatten * 0.65f) +
            microRelief * (1f - roadFlatten * 0.55f) +
            roadCrown +
            rimHeight +
            eaglePeak +
            spirePeak +
            northHighland +
            lookoutHill +
            cliffShelf +
            northCascadeShelf

        // 4. Carve Hidden Smuggler's Mossy Canyon ravine in SW forest
        val canyonD2 = (x + 92f) * (x + 92f) * 1.4f + (z - 56f) * (z - 56f) * 0.55f
        val canyonCut = exp(-canyonD2 / (22f * 22f))
        h = MathUtil.lerp(h, 2.2f, canyonCut * 0.78f)

        // 5. Carve Main Winding Green Valley River
        val rx = riverCenterX(z)
        val distRiver = abs(x - rx)
        val riverWidth = 8.4f + sin(z * 0.042f) * 2.4f
        val riverCut = 1f - MathUtil.smoothstep(riverWidth * 0.42f, riverWidth * 2.05f, distRiver)
        val fordBoost = exp(-((z - 76f) * (z - 76f)) / (18f * 18f)) * 0.76f
        val riverbedTarget = WATER_LEVEL - 1.45f + fordBoost
        h = MathUtil.lerp(h, riverbedTarget, riverCut)

        // 6. Carve Emerald Falls Plunge Pool (-62, -15) + Tributary Waterfall Stream east to river
        val pool1Dist = sqrt((x + 62f) * (x + 62f) + (z + 15f) * (z + 15f))
        val pool1Cut = 1f - MathUtil.smoothstep(5.5f, 13.5f, pool1Dist)
        h = MathUtil.lerp(h, WATER_LEVEL - 1.55f, pool1Cut)

        if (x > -62f && x < rx + 6f) {
            val cz = creekCenterZ(x)
            val creekDist = abs(z - cz)
            val creekCut = 1f - MathUtil.smoothstep(2.6f, 8.2f, creekDist)
            h = MathUtil.lerp(h, WATER_LEVEL - 0.92f, creekCut)
        }

        // 7. Carve NE Alpine Cascade Plunge Basin (56, -86) draining south-west toward main river
        val pool2Dist = sqrt((x - 56f) * (x - 56f) + (z + 86f) * (z + 86f))
        val pool2Cut = 1f - MathUtil.smoothstep(6.0f, 15.0f, pool2Dist)
        h = MathUtil.lerp(h, WATER_LEVEL - 1.35f, pool2Cut)

        // 8. Alpine Emerald Lake in SW meadow (-68, 62)
        val lakeDist = sqrt((x + 68f) * (x + 68f) + (z - 62f) * (z - 62f))
        val lakeCut = 1f - MathUtil.smoothstep(10.5f, 24.5f, lakeDist)
        h = MathUtil.lerp(h, WATER_LEVEL - 1.25f, lakeCut)

        // 9. Gentle scenic overlook plateau around Basecamp (-24, 24), Cabins & Fire Lookout pad
        val startDist = sqrt((x + 24f) * (x + 24f) + (z - 24f) * (z - 24f))
        val startFlat = 1f - MathUtil.smoothstep(8f, 21f, startDist)
        h = MathUtil.lerp(h, 3.2f, startFlat * 0.84f)

        val cabinDist = sqrt((x + 35f) * (x + 35f) + (z - 14f) * (z - 14f))
        val cabinFlat = 1f - MathUtil.smoothstep(4.5f, 11f, cabinDist)
        h = MathUtil.lerp(h, 3.35f, cabinFlat * 0.85f)

        val lookoutPadDist = sqrt((x - 95f) * (x - 95f) + (z - 85f) * (z - 85f))
        val lookoutPadFlat = 1f - MathUtil.smoothstep(5.5f, 13f, lookoutPadDist)
        h = MathUtil.lerp(h, 21.8f, lookoutPadFlat * 0.72f)

        // 10. Deep organic wheel-rut ripples in Muddy Hollow & muddy road stretches
        val mud = mudFactor(x, z)
        if (mud > 0.34f) {
            val ruts = sin(x * 0.85f + z * 0.35f) * cos(z * 0.82f - x * 0.25f) * 0.26f * mud
            h -= 0.48f * mud - ruts
        }

        return h
    }

    fun getGridHeight(gx: Int, gz: Int): Float {
        val ix = gx.coerceIn(0, GRID_RES)
        val iz = gz.coerceIn(0, GRID_RES)
        return heightGrid[iz * (GRID_RES + 1) + ix]
    }

    fun getGridNormal(gx: Int, gz: Int): Vec3 {
        val step = (WORLD_HALF_SIZE * 2f) / GRID_RES
        val hL = getGridHeight(gx - 1, gz)
        val hR = getGridHeight(gx + 1, gz)
        val hD = getGridHeight(gx, gz - 1)
        val hU = getGridHeight(gx, gz + 1)
        return Vec3(hL - hR, 2f * step, hD - hU).normalized()
    }

    fun sampleTerrainHeight(x: Float, z: Float): Float {
        val clampedX = MathUtil.clamp(x, -WORLD_HALF_SIZE, WORLD_HALF_SIZE - 0.01f)
        val clampedZ = MathUtil.clamp(z, -WORLD_HALF_SIZE, WORLD_HALF_SIZE - 0.01f)
        val u = (clampedX + WORLD_HALF_SIZE) / (WORLD_HALF_SIZE * 2f) * GRID_RES
        val v = (clampedZ + WORLD_HALF_SIZE) / (WORLD_HALF_SIZE * 2f) * GRID_RES
        val ix = u.toInt().coerceIn(0, GRID_RES - 1)
        val iz = v.toInt().coerceIn(0, GRID_RES - 1)
        val fx = u - ix
        val fz = v - iz
        val stride = GRID_RES + 1
        val h00 = heightGrid[iz * stride + ix]
        val h10 = heightGrid[iz * stride + ix + 1]
        val h01 = heightGrid[(iz + 1) * stride + ix]
        val h11 = heightGrid[(iz + 1) * stride + ix + 1]
        val hx0 = h00 + (h10 - h00) * fx
        val hx1 = h01 + (h11 - h01) * fx
        return hx0 + (hx1 - hx0) * fz
    }

    fun sampleBridgeHeight(x: Float, z: Float): Float? {
        for (b in bridgeCache) {
            val dx = x - b.centerX
            val dz = z - b.centerZ
            if (abs(dx) > b.boundR || abs(dz) > b.boundR) continue
            val lx = dx * b.cosNegYaw - dz * b.sinNegYaw
            val lz = dx * b.sinNegYaw + dz * b.cosNegYaw
            if (abs(lx) <= b.halfL + 4.5f && abs(lz) <= b.halfW) {
                if (abs(lx) <= b.halfL) {
                    val u = lx / b.halfL
                    val arch = (1f - u * u) * 0.42f
                    return b.deckY + arch
                } else {
                    val rampT = 1f - ((abs(lx) - b.halfL) / 4.5f)
                    val terrainY = sampleTerrainHeight(x, z)
                    return MathUtil.lerp(terrainY, b.deckY, MathUtil.smoothstep(0f, 1f, rampT))
                }
            }
        }
        return null
    }

    /** Zero-allocation fast driveable height query (terrain + bridges + spatial-indexed rocks). */
    fun sampleDriveSurfaceHeight(x: Float, z: Float): Float {
        var h = sampleTerrainHeight(x, z)

        val bridgeY = sampleBridgeHeight(x, z)
        if (bridgeY != null && bridgeY >= h - 0.15f) {
            h = bridgeY
        }

        val cell = cellCoord(z) * spatialGridDim + cellCoord(x)
        val start = rockCellOffsets[cell]
        val end = rockCellOffsets[cell + 1]
        for (k in start until end) {
            val idx = rockCellIndices[k]
            val dx = x - rockX[idx]
            val dz = z - rockZ[idx]
            val maxR = rockMaxR[idx]
            if (abs(dx) > maxR || abs(dz) > maxR) continue
            val nx = dx / rockRX[idx]
            val nz = dz / rockRZ[idx]
            val d2 = nx * nx + nz * nz
            if (d2 < 1f) {
                val rockTopY = rockY[idx] + sqrt(1f - d2) * rockRY[idx]
                if (rockTopY > h) {
                    h = rockTopY
                }
            }
        }
        return h
    }

    /** Zero-allocation driveable height + terrain type query writing into [out]. */
    fun sampleDriveSurfaceInto(x: Float, z: Float, out: SurfaceSample) {
        var h = sampleTerrainHeight(x, z)
        var type = sampleTerrainType(x, z, h)

        val bridgeY = sampleBridgeHeight(x, z)
        if (bridgeY != null && bridgeY >= h - 0.15f) {
            h = bridgeY
            type = TerrainType.WOOD_BRIDGE
        }

        val cell = cellCoord(z) * spatialGridDim + cellCoord(x)
        val start = rockCellOffsets[cell]
        val end = rockCellOffsets[cell + 1]
        for (k in start until end) {
            val idx = rockCellIndices[k]
            val dx = x - rockX[idx]
            val dz = z - rockZ[idx]
            val maxR = rockMaxR[idx]
            if (abs(dx) > maxR || abs(dz) > maxR) continue
            val nx = dx / rockRX[idx]
            val nz = dz / rockRZ[idx]
            val d2 = nx * nx + nz * nz
            if (d2 < 1f) {
                val rockTopY = rockY[idx] + sqrt(1f - d2) * rockRY[idx]
                if (rockTopY > h) {
                    h = rockTopY
                    type = TerrainType.ROCK
                }
            }
        }
        out.height = h
        out.type = type
    }

    fun sampleDriveSurface(x: Float, z: Float): Pair<Float, TerrainType> {
        val s = SurfaceSample()
        sampleDriveSurfaceInto(x, z, s)
        return Pair(s.height, s.type)
    }

    /** Zero-allocation fast surface normal query using spatial-indexed height samples. */
    fun sampleNormalInto(x: Float, z: Float, out: Vec3) {
        val eps = 0.85f
        val hL = sampleDriveSurfaceHeight(x - eps, z)
        val hR = sampleDriveSurfaceHeight(x + eps, z)
        val hD = sampleDriveSurfaceHeight(x, z - eps)
        val hU = sampleDriveSurfaceHeight(x, z + eps)
        val nx = hL - hR
        val ny = 2f * eps
        val nz = hD - hU
        val invLen = 1f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        out.set(nx * invLen, ny * invLen, nz * invLen)
    }

    fun sampleNormal(x: Float, z: Float): Vec3 {
        val out = Vec3()
        sampleNormalInto(x, z, out)
        return out
    }

    fun sampleTerrainNormalOnly(x: Float, z: Float): Vec3 {
        val eps = 1.0f
        val hL = sampleTerrainHeight(x - eps, z)
        val hR = sampleTerrainHeight(x + eps, z)
        val hD = sampleTerrainHeight(x, z - eps)
        val hU = sampleTerrainHeight(x, z + eps)
        return Vec3(hL - hR, 2f * eps, hD - hU).normalized()
    }

    /** Zero-allocation fast normal-Y lookup directly from the precomputed heightGrid. */
    private fun sampleTerrainNormalYFast(x: Float, z: Float): Float {
        val step = (WORLD_HALF_SIZE * 2f) / GRID_RES
        val invSpan = GRID_RES / (WORLD_HALF_SIZE * 2f)
        val gx = ((x + WORLD_HALF_SIZE) * invSpan).toInt().coerceIn(1, GRID_RES - 1)
        val gz = ((z + WORLD_HALF_SIZE) * invSpan).toInt().coerceIn(1, GRID_RES - 1)
        val stride = GRID_RES + 1
        val row = gz * stride
        val dx = heightGrid[row + gx - 1] - heightGrid[row + gx + 1]
        val dz = heightGrid[row - stride + gx] - heightGrid[row + stride + gx]
        val dy = 2f * step
        return dy / sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun sampleTerrainType(x: Float, z: Float, height: Float = sampleTerrainHeight(x, z)): TerrainType {
        if (height < WATER_LEVEL - 0.08f) return TerrainType.WATER
        if (height < WATER_LEVEL + 0.78f) return TerrainType.SAND

        val slope = 1f - sampleTerrainNormalYFast(x, z)

        if (height > 20.5f || (z < -76f && height > 12.8f)) return TerrainType.SNOW
        if (slope > 0.23f) return TerrainType.ROCK

        val boulderZone = sqrt((x - 74f) * (x - 74f) + (z + 38f) * (z + 38f))
        if (boulderZone < 24f && Noise2D.valueNoise(x * 0.1f, z * 0.1f) > 0.35f) {
            return TerrainType.ROCK
        }

        val mud = mudFactor(x, z)
        if (mud > 0.42f) return TerrainType.MUD

        val rd = roadDistance(x, z)
        if (rd < 4.3f) return TerrainType.GRAVEL

        return TerrainType.GRASS
    }

    fun computeBiomeWeights(x: Float, z: Float, height: Float, normalY: Float): FloatArray {
        val slope = 1f - normalY
        val wSand = 1f - MathUtil.smoothstep(WATER_LEVEL + 0.04f, WATER_LEVEL + 1.32f, height)
        var wSnow = MathUtil.smoothstep(18.0f, 25.0f, height)
        if (z < -68f) {
            wSnow = max(wSnow, MathUtil.smoothstep(11.0f, 16.2f, height) * MathUtil.smoothstep(-68f, -94f, z))
        }
        val wRock = MathUtil.clamp(
            MathUtil.smoothstep(0.14f, 0.31f, slope) +
                (1f - MathUtil.smoothstep(12f, 28f, sqrt((x - 74f) * (x - 74f) + (z + 38f) * (z + 38f)))) * 0.72f,
            0f, 1f
        )
        val wMud = mudFactor(x, z) * (1f - wSnow) * (1f - wRock * 0.7f)
        val wGravel = (1f - MathUtil.smoothstep(2.5f, 5.6f, roadDistance(x, z))) * (1f - wMud * 0.75f) * (1f - wSand)
        val wGrass = MathUtil.clamp(1f - max(wSand, max(wSnow, max(wRock, max(wMud, wGravel)))), 0f, 1f)

        val sum = wGrass + wMud + wGravel + wRock + wSand + wSnow
        return if (sum > 0.001f) {
            floatArrayOf(wGrass / sum, wMud / sum, wGravel / sum, wRock / sum, wSand / sum, wSnow / sum)
        } else {
            floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f)
        }
    }

    private fun isNearLandmark(x: Float, z: Float, minDistSq: Float): Boolean {
        for (vp in viewpoints) {
            val dx = x - vp.x; val dz = z - vp.z
            if (dx * dx + dz * dz < minDistSq) return true
        }
        for (c in cabins) {
            val dx = x - c.x; val dz = z - c.z
            if (dx * dx + dz * dz < 68f) return true
        }
        for (t in lookoutTowers) {
            val dx = x - t.x; val dz = z - t.z
            if (dx * dx + dz * dz < 72f) return true
        }
        return false
    }

    private fun generateRocks(): List<RockCollider> {
        val list = ArrayList<RockCollider>(235)

        // 1. Technical crawlable boulders at Boulder Crawl Ridge (74, -38)
        for (i in 0 until 48) {
            val a = Noise2D.seededRandom(i * 11 + 3) * 6.283f
            val r = 4f + Noise2D.seededRandom(i * 17 + 9) * 24f
            val x = 74f + cos(a) * r
            val z = -38f + sin(a) * r
            val h = sampleTerrainHeight(x, z)
            val rx = 1.0f + Noise2D.seededRandom(i * 23 + 1) * 1.45f
            val ry = 0.36f + Noise2D.seededRandom(i * 29 + 5) * 0.56f
            val rz = 1.0f + Noise2D.seededRandom(i * 31 + 7) * 1.45f
            list.add(RockCollider(x, h - ry * 0.25f, z, rx, ry, rz, a))
        }

        // 2. Dramatic cliff-framing granite boulders flanking both waterfalls & plunge pools!
        for ((wi, wf) in waterfalls.withIndex()) {
            val fwdX = sin(wf.yawRad); val fwdZ = cos(wf.yawRad)
            val sideX = cos(wf.yawRad); val sideZ = -sin(wf.yawRad)
            for (side in floatArrayOf(-1f, 1f)) {
                for (k in 0 until 4) {
                    val along = 1.2f + k * 2.8f
                    val spread = side * (wf.width * 0.58f + 1.4f + (k % 2) * 1.5f)
                    val bx = wf.topX + fwdX * along + sideX * spread
                    val bz = wf.topZ + fwdZ * along + sideZ * spread
                    val h = sampleTerrainHeight(bx, bz)
                    val rx = 1.8f + Noise2D.seededRandom(wi * 41 + k * 13 + if (side > 0) 7 else 2) * 1.6f
                    val ry = 1.3f + Noise2D.seededRandom(wi * 47 + k * 17) * 1.4f
                    val rz = 1.8f + Noise2D.seededRandom(wi * 53 + k * 19) * 1.5f
                    list.add(RockCollider(bx, h - ry * 0.28f, bz, rx, ry, rz, wf.yawRad + k * 0.7f))
                }
            }
        }

        // 3. Mossy canyon entrance rocks framing Smuggler's Mossy Canyon (-92, 54)
        for (i in 0 until 18) {
            val ang = (i / 18f) * 6.283f
            val rad = 14f + Noise2D.seededRandom(i * 61 + 19) * 8f
            val x = -92f + cos(ang) * rad * 0.75f
            val z = 54f + sin(ang) * rad * 1.15f
            if (roadDistance(x, z) < 4.5f) continue
            val h = sampleTerrainHeight(x, z)
            val rx = 1.4f + Noise2D.seededRandom(i * 67) * 1.8f
            val ry = 0.9f + Noise2D.seededRandom(i * 71) * 1.2f
            val rz = 1.4f + Noise2D.seededRandom(i * 73) * 1.8f
            list.add(RockCollider(x, h - ry * 0.24f, z, rx, ry, rz, ang))
        }

        // 4. Scenic riverside, cliff-base & hillside mossy boulders across the entire valley
        for (i in 0 until 145) {
            val x = (Noise2D.seededRandom(i * 37 + 101) * 2f - 1f) * (WORLD_HALF_SIZE - 16f)
            val z = (Noise2D.seededRandom(i * 41 + 211) * 2f - 1f) * (WORLD_HALF_SIZE - 16f)
            if (roadDistance(x, z) < 5.0f) continue
            if (sampleBridgeHeight(x, z) != null) continue
            if (isNearLandmark(x, z, 52f)) continue
            val h = sampleTerrainHeight(x, z)
            val rx = 0.90f + Noise2D.seededRandom(i * 43 + 13) * 2.15f
            val ry = 0.48f + Noise2D.seededRandom(i * 47 + 19) * 1.35f
            val rz = 0.90f + Noise2D.seededRandom(i * 53 + 23) * 2.15f
            list.add(RockCollider(x, h - ry * 0.22f, z, rx, ry, rz, Noise2D.seededRandom(i * 59) * 6.28f))
        }
        return list
    }

    private fun generatePineTrees(): List<PropInstance> {
        val list = ArrayList<PropInstance>(1950)
        for (i in 0 until 3800) {
            val x = (Noise2D.seededRandom(i * 13 + 701) * 2f - 1f) * (WORLD_HALF_SIZE - 8f)
            val z = (Noise2D.seededRandom(i * 19 + 907) * 2f - 1f) * (WORLD_HALF_SIZE - 8f)
            if (roadDistance(x, z) < 5.4f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.90f || h > 35f) continue
            if (sampleTerrainNormalYFast(x, z) < 0.69f) continue
            if (isNearLandmark(x, z, 74f)) continue
            // Domain-warped forest groves create dense alpine pine stands + natural golden clearings
            val density = Noise2D.fbm(x * 0.022f + 4f, z * 0.022f - 8f, 3) * 0.5f + 0.5f
            if (density < 0.31f) continue

            // Natural variety of tall soaring spires & compact young pines
            val scale = 0.68f + Noise2D.seededRandom(i * 29 + 3) * 1.18f
            val yaw = Noise2D.seededRandom(i * 31 + 5) * 6.283f
            val variant = Noise2D.seededRandom(i * 37 + 11)
            list.add(PropInstance(x, h - 0.24f, z, scale, yaw, variant))
            if (list.size >= 1900) break
        }
        return list
    }

    /** Golden-emerald deciduous valley birches & aspens clustered near rivers, waterfalls & sunlit meadows */
    private fun generateBirchTrees(): List<PropInstance> {
        val list = ArrayList<PropInstance>(540)
        for (i in 0 until 1350) {
            val x = (Noise2D.seededRandom(i * 23 + 1409) * 2f - 1f) * (WORLD_HALF_SIZE - 14f)
            val z = (Noise2D.seededRandom(i * 29 + 1877) * 2f - 1f) * (WORLD_HALF_SIZE - 14f)
            if (roadDistance(x, z) < 5.5f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.90f || h > 15.5f) continue
            if (sampleTerrainNormalYFast(x, z) < 0.76f) continue
            if (isNearLandmark(x, z, 70f)) continue
            val grove = Noise2D.fbm(x * 0.032f - 6f, z * 0.032f + 9f, 2) * 0.5f + 0.5f
            if (grove < 0.46f) continue

            val scale = 0.80f + Noise2D.seededRandom(i * 41 + 17) * 0.74f
            val yaw = Noise2D.seededRandom(i * 43 + 7) * 6.283f
            val variant = Noise2D.seededRandom(i * 47 + 13)
            list.add(PropInstance(x, h - 0.16f, z, scale, yaw, variant))
            if (list.size >= 520) break
        }
        return list
    }

    private fun generateBushes(): List<PropInstance> {
        val list = ArrayList<PropInstance>(880)
        for (i in 0 until 1700) {
            val x = (Noise2D.seededRandom(i * 17 + 3001) * 2f - 1f) * (WORLD_HALF_SIZE - 12f)
            val z = (Noise2D.seededRandom(i * 23 + 3511) * 2f - 1f) * (WORLD_HALF_SIZE - 12f)
            if (roadDistance(x, z) < 4.1f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.50f || h > 18.5f) continue
            if (sampleTerrainNormalYFast(x, z) < 0.74f) continue
            if (isNearLandmark(x, z, 36f)) continue
            val scale = 0.65f + Noise2D.seededRandom(i * 31 + 7) * 0.85f
            list.add(PropInstance(x, h - 0.06f, z, scale, Noise2D.seededRandom(i * 41) * 6.28f, Noise2D.seededRandom(i * 47)))
            if (list.size >= 850) break
        }
        return list
    }

    /** Lush woodland ferns carpeting forest floors, waterfall grotto & shaded canyon trails */
    private fun generateFerns(): List<PropInstance> {
        val list = ArrayList<PropInstance>(1120)
        for (i in 0 until 2100) {
            val x = (Noise2D.seededRandom(i * 19 + 4211) * 2f - 1f) * (WORLD_HALF_SIZE - 14f)
            val z = (Noise2D.seededRandom(i * 31 + 4817) * 2f - 1f) * (WORLD_HALF_SIZE - 14f)
            if (roadDistance(x, z) < 3.6f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.65f || h > 15.5f) continue
            if (mudFactor(x, z) > 0.52f) continue
            if (sampleTerrainNormalYFast(x, z) < 0.76f) continue
            val scale = 0.68f + Noise2D.seededRandom(i * 37 + 9) * 0.76f
            list.add(PropInstance(x, h - 0.03f, z, scale, Noise2D.seededRandom(i * 53) * 6.28f, Noise2D.seededRandom(i * 59)))
            if (list.size >= 1100) break
        }
        return list
    }

    private fun generateGrass(): List<PropInstance> {
        val list = ArrayList<PropInstance>(4450)
        // 1. Lush golden/orange meadow grass densely hugging roadsides & scenic trails
        for ((idx, seg) in trailSegments.withIndex()) {
            val len = sqrt(seg.lenSq)
            val steps = (len / 2.8f).toInt().coerceIn(2, 16)
            val nx = -seg.dz / len
            val nz = seg.dx / len
            for (s in 0 until steps) {
                val frac = (s + 0.5f) / steps
                val bx = seg.ax + seg.dx * frac
                val bz = seg.az + seg.dz * frac
                for (side in floatArrayOf(-1f, 1f)) {
                    val seed = idx * 97 + s * 17 + if (side > 0f) 3 else 11
                    val offset = seg.halfWidth + 0.45f + Noise2D.seededRandom(seed) * 6.8f
                    val gx = bx + nx * side * offset + (Noise2D.seededRandom(seed + 5) - 0.5f) * 2.2f
                    val gz = bz + nz * side * offset + (Noise2D.seededRandom(seed + 9) - 0.5f) * 2.2f
                    if (abs(gx) > WORLD_HALF_SIZE - 12f || abs(gz) > WORLD_HALF_SIZE - 12f) continue
                    if (roadDistance(gx, gz) < 3.1f) continue
                    val h = sampleTerrainHeight(gx, gz)
                    if (h < WATER_LEVEL + 0.45f || h > 19.5f) continue
                    if (mudFactor(gx, gz) > 0.48f) continue
                    if (sampleTerrainNormalYFast(gx, gz) < 0.72f) continue
                    val scale = 0.82f + Noise2D.seededRandom(seed + 13) * 0.88f
                    list.add(
                        PropInstance(
                            gx, h - 0.04f, gz, scale,
                            Noise2D.seededRandom(seed + 19) * 6.283f,
                            Noise2D.seededRandom(seed + 23)
                        )
                    )
                    if (list.size >= 1450) break
                }
                if (list.size >= 1450) break
            }
            if (list.size >= 1450) break
        }

        // 2. Dense sweeping grass blankets across rolling valley meadows, hills & lakeshores
        for (i in 0 until 5400) {
            val x = (Noise2D.seededRandom(i * 11 + 5003) * 2f - 1f) * (WORLD_HALF_SIZE - 12f)
            val z = (Noise2D.seededRandom(i * 13 + 5701) * 2f - 1f) * (WORLD_HALF_SIZE - 12f)
            if (roadDistance(x, z) < 3.2f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.50f || h > 19.0f) continue
            if (mudFactor(x, z) > 0.46f) continue
            if (sampleTerrainNormalYFast(x, z) < 0.74f) continue
            // Organic clumping creates lush waving patches rather than uniform scatter
            val patch = Noise2D.fbm(x * 0.036f + 2f, z * 0.036f - 5f, 2) * 0.5f + 0.5f
            if (patch < 0.24f) continue
            val scale = 0.76f + Noise2D.seededRandom(i * 19 + 5) * 0.94f
            list.add(PropInstance(x, h - 0.04f, z, scale, Noise2D.seededRandom(i * 29) * 6.283f, Noise2D.seededRandom(i * 43)))
            if (list.size >= 4400) break
        }
        return list
    }

    /** Tall shoreline cattails & reeds lining the riverbanks, waterfall plunge pools & alpine lake */
    private fun generateRiverReeds(): List<PropInstance> {
        val list = ArrayList<PropInstance>(580)
        for (i in 0 until 2600) {
            val z = (Noise2D.seededRandom(i * 17 + 6101) * 2f - 1f) * (WORLD_HALF_SIZE - 22f)
            val rx = riverCenterX(z)
            val side = if (i % 2 == 0) 1f else -1f
            val x = rx + side * (5.5f + Noise2D.seededRandom(i * 23 + 6311) * 8.5f)
            if (sampleBridgeHeight(x, z) != null) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL - 0.25f || h > WATER_LEVEL + 0.85f) continue
            val scale = 0.75f + Noise2D.seededRandom(i * 29 + 11) * 0.68f
            list.add(PropInstance(x, h - 0.05f, z, scale, Noise2D.seededRandom(i * 37) * 6.28f, Noise2D.seededRandom(i * 41)))
            if (list.size >= 460) break
        }
        // Additional lush reeds ringing the SW Alpine Lake & Emerald Falls Plunge Pool
        for (i in 0 until 120) {
            val ang = (i / 120f) * 6.283f
            val lake = i < 75
            val cx = if (lake) -68f else -62f
            val cz = if (lake) 62f else -15f
            val rad = (if (lake) 13.5f else 7.8f) + Noise2D.seededRandom(i * 59 + 11) * 4.5f
            val x = cx + cos(ang) * rad
            val z = cz + sin(ang) * rad
            if (roadDistance(x, z) < 3.6f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL - 0.25f || h > WATER_LEVEL + 0.85f) continue
            list.add(PropInstance(x, h - 0.05f, z, 0.80f + Noise2D.seededRandom(i * 61) * 0.55f, ang, Noise2D.seededRandom(i * 67)))
        }
        return list
    }

    /** Fallen mossy timber logs & cut tree stumps along forest trails & Smuggler's Canyon */
    private fun generateFallenLogs(): List<PropInstance> {
        val list = ArrayList<PropInstance>(90)
        for (i in 0 until 400) {
            val x = (Noise2D.seededRandom(i * 31 + 7207) * 2f - 1f) * (WORLD_HALF_SIZE - 20f)
            val z = (Noise2D.seededRandom(i * 37 + 7541) * 2f - 1f) * (WORLD_HALF_SIZE - 20f)
            val rd = roadDistance(x, z)
            if (rd < 4.8f || rd > 26f) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 1.0f || h > 16f) continue
            if (isNearLandmark(x, z, 55f)) continue
            val scale = 0.85f + Noise2D.seededRandom(i * 43 + 3) * 0.65f
            list.add(PropInstance(x, h - 0.04f, z, scale, Noise2D.seededRandom(i * 47) * 6.28f, Noise2D.seededRandom(i * 53)))
            if (list.size >= 85) break
        }
        return list
    }

    /** Trailside wooden roadside markers & rustic fencing along key trail curves & bridge approaches */
    private fun generateFencePosts(): List<PropInstance> {
        val list = ArrayList<PropInstance>(64)
        for ((idx, seg) in trailSegments.withIndex()) {
            if (idx % 2 != 0 || list.size >= 56) continue
            val len = sqrt(seg.lenSq)
            val nx = -seg.dz / len
            val nz = seg.dx / len
            val x = (seg.ax + seg.bx) * 0.5f + nx * (seg.halfWidth + 1.25f)
            val z = (seg.az + seg.bz) * 0.5f + nz * (seg.halfWidth + 1.25f)
            if (sampleBridgeHeight(x, z) != null) continue
            val h = sampleTerrainHeight(x, z)
            if (h < WATER_LEVEL + 0.65f) continue
            val yaw = atan2(seg.dx, seg.dz)
            list.add(PropInstance(x, h - 0.08f, z, 1.0f, yaw, (idx % 4) / 4f))
        }
        return list
    }

    private fun buildMiniMapCache() {
        val step = (WORLD_HALF_SIZE * 2f) / miniMapRes
        for (mz in 0 until miniMapRes) {
            val z = -WORLD_HALF_SIZE + (mz + 0.5f) * step
            for (mx in 0 until miniMapRes) {
                val x = -WORLD_HALF_SIZE + (mx + 0.5f) * step
                val h = sampleTerrainHeight(x, z)
                val bridge = sampleBridgeHeight(x, z)
                val idx = mz * miniMapRes + mx
                miniMapHeights[idx] = h
                miniMapTypes[idx] = if (bridge != null) TerrainType.WOOD_BRIDGE else sampleTerrainType(x, z, h)
            }
        }
    }
}
