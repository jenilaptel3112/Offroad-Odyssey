package com.example.game.graphics

import com.example.game.model.VehicleBodyType
import com.example.game.model.WheelStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Upgraded multi-part 3D off-road 4x4 vehicle models with reflective tinted glass (tag = 6f),
 * raised expedition snorkel, front winch & red tow shackles, slotted radiator grille,
 * recovery traction boards, exhaust pipe, mudflaps, deep-tread knobby tires & brake discs.
 */
object VehicleMeshBuilder {

    fun buildVehicleBody(bodyType: VehicleBodyType): GpuMesh {
        val acc = SolidMeshAccumulator()
        when (bodyType) {
            VehicleBodyType.EXPEDITION_SUV -> buildExpeditionSuv(acc)
            VehicleBodyType.OVERLAND_TRUCK -> buildOverlandTruck(acc)
            VehicleBodyType.ROCK_CRAWLER -> buildRockCrawler(acc)
        }
        return acc.upload()
    }

    private fun buildExpeditionSuv(acc: SolidMeshAccumulator) {
        // Dark steel ladder chassis frame, brushed aluminum front skid plate & exhaust pipe
        acc.addBox(0f, 0.04f, 0.0f, 1.48f, 0.24f, 4.10f, 0.14f, 0.15f, 0.16f, 0.78f, 0f)
        acc.addBox(0f, 0.07f, 1.98f, 1.28f, 0.24f, 0.58f, 0.72f, 0.74f, 0.76f, 0.36f, 0f, taperTopZ = 0.58f)
        acc.addCylinderZ(0.56f, 0.12f, -2.18f, 0.06f, 0.34f, 10, 0.58f, 0.60f, 0.62f, 0.32f, 0f)

        // Main sculpted lower body tub with crisp shoulder crease (paintable tag = 1f)
        acc.addBox(0f, 0.44f, -0.05f, 1.90f, 0.58f, 4.24f, 1f, 1f, 1f, 0.30f, 1f, taperTopX = 0.97f)
        acc.addBox(0f, 0.76f, -0.06f, 1.82f, 0.12f, 4.14f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.94f)
        // Tapered sculpted classic hood with raised center ridge
        acc.addBox(0f, 0.84f, 1.38f, 1.72f, 0.14f, 1.38f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.90f, taperTopZ = 0.92f)
        acc.addBox(0f, 0.91f, 1.34f, 0.88f, 0.08f, 1.16f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.84f)

        // Heavy-duty black flared wheel arches, mudflaps, rock sliders & door handles
        for (sx in floatArrayOf(-0.97f, 0.97f)) {
            for (sz in floatArrayOf(1.46f, -1.46f)) {
                acc.addBox(sx, 0.48f, sz, 0.24f, 0.26f, 1.20f, 0.13f, 0.14f, 0.15f, 0.84f, 0f, taperTopZ = 0.72f)
                acc.addBox(sx * 0.96f, 0.18f, sz - 0.56f, 0.28f, 0.34f, 0.05f, 0.11f, 0.11f, 0.12f, 0.88f, 0f)
            }
            acc.addBox(sx * 0.98f, 0.12f, 0f, 0.20f, 0.09f, 1.78f, 0.15f, 0.16f, 0.17f, 0.66f, 0f)
            acc.addBox(sx * 0.98f, 0.68f, 0.10f, 0.06f, 0.05f, 0.18f, 0.78f, 0.80f, 0.82f, 0.32f, 0f)
            acc.addBox(sx * 0.98f, 0.68f, -0.78f, 0.06f, 0.05f, 0.18f, 0.78f, 0.80f, 0.82f, 0.32f, 0f)
        }

        // Tall flexible CB Whip Radio Antenna on front-left fender (iconic overland silhouette!)
        acc.addCylinderY(-0.84f, 0.88f, 1.62f, 0.036f, 0.028f, 0.14f, 8, 0.16f, 0.17f, 0.18f, 0.50f, 0f)
        acc.addCylinderY(-0.84f, 1.00f, 1.62f, 0.018f, 0.008f, 1.18f, 6, 0.15f, 0.16f, 0.18f, 0.45f, 0f)
        acc.addCylinderY(-0.84f, 2.16f, 1.62f, 0.022f, 0.018f, 0.06f, 6, 0.92f, 0.46f, 0.14f, 0.35f, 0f)

        // Raised expedition air-intake Snorkel along right A-pillar
        acc.addBox(0.95f, 0.74f, 0.96f, 0.10f, 0.10f, 0.50f, 0.14f, 0.15f, 0.16f, 0.76f, 0f)
        acc.addBox(0.94f, 1.18f, 0.68f, 0.09f, 0.82f, 0.09f, 0.14f, 0.15f, 0.16f, 0.76f, 0f, shearTopZ = -0.16f)
        acc.addBox(0.94f, 1.62f, 0.56f, 0.13f, 0.13f, 0.17f, 0.13f, 0.14f, 0.15f, 0.72f, 0f)

        // Upper cabin greenhouse: crisp classic white hardtop roof, reflective tinted glass (tag = 6f) & white rear surround
        acc.addBox(0f, 1.56f, -0.46f, 1.68f, 0.14f, 2.40f, 0.95f, 0.96f, 0.94f, 0.34f, 0f, taperTopX = 0.92f, taperTopZ = 0.96f)
        acc.addBox(0f, 1.18f, -0.44f, 1.62f, 0.66f, 2.26f, 0.10f, 0.16f, 0.21f, 0.08f, 6f, taperTopX = 0.92f, taperTopZ = 0.90f, shearTopZ = -0.10f)
        for (sx in floatArrayOf(-0.80f, 0.80f)) {
            acc.addBox(sx, 1.18f, 0.58f, 0.11f, 0.72f, 0.12f, 0.94f, 0.95f, 0.93f, 0.34f, 0f, shearTopZ = -0.18f)
            acc.addBox(sx, 1.18f, -0.22f, 0.11f, 0.70f, 0.14f, 0.94f, 0.95f, 0.93f, 0.34f, 0f)
            acc.addBox(sx, 1.18f, -1.04f, 0.11f, 0.70f, 0.16f, 0.94f, 0.95f, 0.93f, 0.34f, 0f)
            acc.addBox(sx, 1.18f, -1.62f, 0.12f, 0.70f, 0.22f, 0.94f, 0.95f, 0.93f, 0.34f, 0f)
            acc.addBox(sx * 1.22f, 0.98f, 0.62f, 0.20f, 0.15f, 0.11f, 0.14f, 0.15f, 0.16f, 0.42f, 0f)
        }

        // Expedition Roof Rack + Sculpted Amber-Orange Expedition Canoe/Kayak + Recovery Gear!
        acc.addBox(0f, 1.68f, -0.52f, 1.50f, 0.06f, 2.14f, 0.15f, 0.16f, 0.17f, 0.64f, 0f)
        // Crossbars
        for (rz in floatArrayOf(0.32f, -0.52f, -1.36f)) {
            acc.addBox(0f, 1.72f, rz, 1.56f, 0.05f, 0.08f, 0.18f, 0.19f, 0.20f, 0.55f, 0f)
        }
        // Sculpted upside-down Amber-Gold Expedition Canoe mounted along left-center of roof rack!
        val canoeX = -0.18f
        // Center hull belly
        acc.addBox(canoeX, 1.94f, -0.42f, 0.68f, 0.34f, 1.65f, 0.90f, 0.58f, 0.22f, 0.42f, 0f, taperTopX = 0.62f, taperTopZ = 0.88f)
        // Tapered front bow & stern hull tips
        acc.addBox(canoeX, 1.96f, 0.74f, 0.50f, 0.30f, 0.76f, 0.92f, 0.62f, 0.24f, 0.42f, 0f, taperTopX = 0.28f, taperTopZ = 0.64f)
        acc.addBox(canoeX, 1.96f, -1.58f, 0.50f, 0.30f, 0.76f, 0.92f, 0.62f, 0.24f, 0.42f, 0f, taperTopX = 0.28f, taperTopZ = 0.64f)
        // Dark walnut canoe gunwale rim & tie-down straps
        acc.addBox(canoeX, 1.77f, -0.42f, 0.72f, 0.06f, 2.48f, 0.24f, 0.14f, 0.08f, 0.76f, 0f, taperTopZ = 0.92f)
        // Side recovery traction board & red fuel jerry can on right half of rack
        acc.addBox(0.52f, 1.80f, -0.96f, 0.36f, 0.18f, 0.58f, 0.76f, 0.20f, 0.14f, 0.52f, 0f)
        acc.addBox(0.52f, 1.76f, -0.04f, 0.30f, 0.07f, 0.92f, 0.94f, 0.48f, 0.12f, 0.54f, 0f)
        // Roof LED expedition lightbar
        acc.addBox(0f, 1.72f, 0.54f, 1.08f, 0.09f, 0.09f, 0.98f, 0.95f, 0.84f, 0.12f, 2f)

        // Classic Horizontal-Slatted Black Grille, Round Recessed Headlights, Amber Bars & Chrome Bumper!
        acc.addBox(0f, 0.58f, 2.10f, 1.62f, 0.34f, 0.09f, 0.11f, 0.12f, 0.13f, 0.74f, 0f)
        // Horizontal brushed silver grille trim bars
        for (gy in floatArrayOf(0.50f, 0.58f, 0.66f)) {
            acc.addBox(0f, gy, 2.15f, 0.92f, 0.032f, 0.04f, 0.76f, 0.78f, 0.80f, 0.34f, 0f)
        }
        // Classic Chrome / Brushed-Silver Steel Front Bumper + Twin Vertical Overriders + Tow Shackles
        acc.addBox(0f, 0.26f, 2.24f, 2.04f, 0.22f, 0.24f, 0.82f, 0.84f, 0.85f, 0.28f, 0f)
        acc.addBox(0f, 0.26f, 2.36f, 1.96f, 0.05f, 0.04f, 0.24f, 0.25f, 0.26f, 0.55f, 0f) // bumper rub strip
        acc.addBox(-0.46f, 0.34f, 2.32f, 0.10f, 0.38f, 0.12f, 0.78f, 0.80f, 0.82f, 0.30f, 0f) // left overrider
        acc.addBox(0.46f, 0.34f, 2.32f, 0.10f, 0.38f, 0.12f, 0.78f, 0.80f, 0.82f, 0.30f, 0f)  // right overrider
        acc.addBox(-0.56f, 0.16f, 2.34f, 0.09f, 0.13f, 0.09f, 0.88f, 0.88f, 0.88f, 0.32f, 0f) // silver tow shackle L
        acc.addBox(0.56f, 0.16f, 2.34f, 0.09f, 0.13f, 0.09f, 0.88f, 0.88f, 0.88f, 0.32f, 0f)  // silver tow shackle R

        // Round Recessed Headlights with Chrome Bezels + Amber Side Indicator Bars!
        for (hx in floatArrayOf(-0.66f, 0.66f)) {
            acc.addCylinderZ(hx, 0.58f, 2.13f, 0.165f, 0.08f, 14, 0.82f, 0.84f, 0.86f, 0.26f, 0f) // chrome bezel
            acc.addCylinderZ(hx, 0.58f, 2.15f, 0.135f, 0.06f, 14, 1.0f, 0.96f, 0.86f, 0.10f, 2f)  // warm headlight lens
        }
        acc.addBox(-0.42f, 0.58f, 2.15f, 0.14f, 0.06f, 0.05f, 0.96f, 0.58f, 0.14f, 0.18f, 5f)
        acc.addBox(0.42f, 0.58f, 2.15f, 0.14f, 0.06f, 0.05f, 0.96f, 0.58f, 0.14f, 0.18f, 5f)

        // Rear chrome bumper, circular spare tire, brake & reverse lights
        acc.addBox(0f, 0.26f, -2.24f, 2.00f, 0.22f, 0.22f, 0.80f, 0.82f, 0.84f, 0.30f, 0f)
        acc.addBox(-0.74f, 0.58f, -2.18f, 0.22f, 0.26f, 0.08f, 0.88f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(0.74f, 0.58f, -2.18f, 0.22f, 0.26f, 0.08f, 0.88f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(-0.74f, 0.40f, -2.18f, 0.20f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addBox(0.74f, 0.40f, -2.18f, 0.20f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addCylinderZ(0f, 0.82f, -2.30f, 0.41f, 0.26f, 16, 0.12f, 0.12f, 0.13f, 0.90f, 0f)
        acc.addCylinderZ(0f, 0.82f, -2.32f, 0.22f, 0.28f, 14, 0.80f, 0.82f, 0.84f, 0.30f, 0f)

        // Interior dashboard
        acc.addBox(0f, 0.88f, 0.42f, 1.54f, 0.24f, 0.46f, 0.15f, 0.16f, 0.16f, 0.75f, 0f)
    }

    private fun buildOverlandTruck(acc: SolidMeshAccumulator) {
        acc.addBox(0f, 0.06f, 0.0f, 1.56f, 0.26f, 4.60f, 0.13f, 0.14f, 0.15f, 0.78f, 0f)
        acc.addBox(0f, 0.50f, 0.05f, 1.98f, 0.62f, 4.62f, 1f, 1f, 1f, 0.30f, 1f, taperTopX = 0.97f)
        acc.addBox(0f, 0.66f, -1.35f, 1.66f, 0.34f, 1.72f, 0.12f, 0.13f, 0.14f, 0.88f, 0f)
        acc.addCylinderY(0.32f, 0.78f, -1.48f, 0.39f, 0.39f, 0.26f, 14, 0.13f, 0.13f, 0.14f, 0.90f, 0f)
        acc.addBox(-0.42f, 0.92f, -1.24f, 0.52f, 0.32f, 0.92f, 0.72f, 0.52f, 0.26f, 0.72f, 0f)
        acc.addBox(-0.42f, 1.12f, -1.24f, 0.38f, 0.08f, 0.88f, 0.94f, 0.46f, 0.10f, 0.55f, 0f)

        acc.addBox(0f, 0.86f, 1.54f, 1.84f, 0.18f, 1.46f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.92f)
        // Crisp classic white cab roof cap
        acc.addBox(0f, 1.62f, 0.16f, 1.76f, 0.13f, 1.52f, 0.94f, 0.95f, 0.93f, 0.34f, 0f, taperTopX = 0.94f)
        acc.addBox(0f, 1.22f, 0.18f, 1.72f, 0.68f, 1.44f, 0.10f, 0.16f, 0.21f, 0.08f, 6f, taperTopX = 0.92f, taperTopZ = 0.86f, shearTopZ = -0.10f)
        for (sx in floatArrayOf(-0.86f, 0.86f)) {
            acc.addBox(sx, 1.22f, 0.78f, 0.12f, 0.72f, 0.12f, 1f, 1f, 1f, 0.28f, 1f, shearTopZ = -0.16f)
            acc.addBox(sx, 1.22f, -0.48f, 0.14f, 0.72f, 0.18f, 1f, 1f, 1f, 0.28f, 1f)
            acc.addBox(sx * 1.24f, 1.02f, 0.82f, 0.24f, 0.18f, 0.12f, 0.15f, 0.16f, 0.17f, 0.42f, 0f)
            acc.addBox(sx * 0.88f, 1.24f, -0.68f, 0.10f, 0.84f, 0.10f, 0.17f, 0.18f, 0.19f, 0.46f, 0f)
            acc.addBox(sx * 0.88f, 1.18f, -1.16f, 0.10f, 0.70f, 0.10f, 0.17f, 0.18f, 0.19f, 0.46f, 0f, shearTopZ = 0.42f)
        }
        // Snorkel & Whip CB Antenna
        acc.addBox(0.98f, 1.24f, 0.82f, 0.10f, 0.82f, 0.10f, 0.14f, 0.15f, 0.16f, 0.75f, 0f, shearTopZ = -0.14f)
        acc.addCylinderY(-0.88f, 0.92f, 1.72f, 0.018f, 0.008f, 1.22f, 6, 0.15f, 0.16f, 0.18f, 0.45f, 0f)

        acc.addBox(0f, 1.66f, -0.68f, 1.62f, 0.10f, 0.10f, 0.17f, 0.18f, 0.19f, 0.46f, 0f)
        for (lx in floatArrayOf(-0.54f, -0.18f, 0.18f, 0.54f)) {
            acc.addCylinderZ(lx, 1.78f, -0.64f, 0.095f, 0.12f, 12, 1.0f, 0.94f, 0.78f, 0.10f, 2f)
        }
        for (sx in floatArrayOf(-1.02f, 1.02f)) {
            for (sz in floatArrayOf(1.64f, -1.64f)) {
                acc.addBox(sx, 0.52f, sz, 0.24f, 0.28f, 1.26f, 0.14f, 0.15f, 0.15f, 0.82f, 0f, taperTopZ = 0.72f)
            }
        }
        acc.addBox(0f, 0.60f, 2.36f, 1.68f, 0.36f, 0.08f, 0.12f, 0.13f, 0.14f, 0.70f, 0f)
        acc.addBox(0f, 0.28f, 2.48f, 2.08f, 0.24f, 0.28f, 0.78f, 0.80f, 0.82f, 0.30f, 0f)
        acc.addBox(-0.58f, 0.22f, 2.62f, 0.11f, 0.15f, 0.10f, 0.88f, 0.20f, 0.14f, 0.38f, 0f)
        acc.addBox(0.58f, 0.22f, 2.62f, 0.11f, 0.15f, 0.10f, 0.88f, 0.20f, 0.14f, 0.38f, 0f)
        acc.addBox(0f, 0.28f, -2.38f, 2.04f, 0.24f, 0.24f, 0.78f, 0.80f, 0.82f, 0.30f, 0f)

        for (hx in floatArrayOf(-0.72f, 0.72f)) {
            acc.addCylinderZ(hx, 0.62f, 2.38f, 0.165f, 0.08f, 14, 0.82f, 0.84f, 0.86f, 0.28f, 0f)
            acc.addCylinderZ(hx, 0.62f, 2.40f, 0.135f, 0.06f, 14, 1.0f, 0.96f, 0.84f, 0.10f, 2f)
        }
        acc.addBox(-0.82f, 0.60f, -2.32f, 0.22f, 0.30f, 0.08f, 0.85f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(0.82f, 0.60f, -2.32f, 0.22f, 0.30f, 0.08f, 0.85f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(-0.82f, 0.42f, -2.32f, 0.20f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addBox(0.82f, 0.42f, -2.32f, 0.20f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addBox(0f, 0.92f, 0.62f, 1.64f, 0.24f, 0.44f, 0.15f, 0.16f, 0.16f, 0.75f, 0f)
    }

    private fun buildRockCrawler(acc: SolidMeshAccumulator) {
        acc.addBox(0f, 0.14f, 0.0f, 1.38f, 0.22f, 3.68f, 0.15f, 0.16f, 0.17f, 0.70f, 0f)
        acc.addBox(0f, 0.52f, -0.05f, 1.78f, 0.56f, 3.66f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.94f)
        acc.addBox(0f, 0.84f, 1.18f, 1.38f, 0.16f, 1.26f, 1f, 1f, 1f, 0.28f, 1f, taperTopX = 0.82f)
        for (sx in floatArrayOf(-0.92f, 0.92f)) {
            acc.addBox(sx, 0.74f, 1.24f, 0.34f, 0.08f, 1.04f, 0.15f, 0.16f, 0.17f, 0.75f, 0f)
            acc.addBox(sx, 0.74f, -1.28f, 0.34f, 0.08f, 1.04f, 0.15f, 0.16f, 0.17f, 0.75f, 0f)
        }
        acc.addBox(0f, 1.58f, -0.26f, 1.54f, 0.09f, 1.68f, 0.16f, 0.17f, 0.18f, 0.62f, 0f)
        acc.addBox(0f, 1.18f, 0.42f, 1.50f, 0.62f, 0.09f, 0.10f, 0.17f, 0.22f, 0.08f, 6f, shearTopZ = -0.18f)
        for (sx in floatArrayOf(-0.75f, 0.75f)) {
            acc.addBox(sx, 1.18f, 0.42f, 0.09f, 0.76f, 0.09f, 0.92f, 0.50f, 0.16f, 0.34f, 0f, shearTopZ = -0.18f)
            acc.addBox(sx, 1.18f, -0.32f, 0.09f, 0.76f, 0.09f, 0.92f, 0.50f, 0.16f, 0.34f, 0f)
            acc.addBox(sx, 1.18f, -1.06f, 0.09f, 0.76f, 0.09f, 0.92f, 0.50f, 0.16f, 0.34f, 0f, shearTopZ = 0.24f)
            acc.addBox(sx * 1.18f, 0.98f, 0.46f, 0.20f, 0.14f, 0.10f, 0.14f, 0.15f, 0.16f, 0.45f, 0f)
        }
        // Trail whip antenna
        acc.addCylinderY(-0.78f, 0.86f, 1.38f, 0.016f, 0.008f, 1.15f, 6, 0.15f, 0.16f, 0.18f, 0.45f, 0f)
        acc.addBox(0f, 0.38f, 1.94f, 1.44f, 0.22f, 0.26f, 0.16f, 0.17f, 0.18f, 0.48f, 0f)
        acc.addBox(0f, 0.66f, 2.12f, 0.52f, 0.08f, 0.08f, 0.92f, 0.50f, 0.16f, 0.38f, 0f)
        acc.addCylinderZ(0f, 0.90f, -1.62f, 0.43f, 0.28f, 16, 0.12f, 0.12f, 0.13f, 0.90f, 0f)
        acc.addCylinderZ(0f, 0.90f, -1.64f, 0.22f, 0.30f, 14, 0.92f, 0.50f, 0.16f, 0.34f, 0f)
        for (hx in floatArrayOf(-0.48f, 0.48f)) {
            acc.addCylinderZ(hx, 0.64f, 1.82f, 0.15f, 0.08f, 14, 0.80f, 0.82f, 0.84f, 0.28f, 0f)
            acc.addCylinderZ(hx, 0.64f, 1.84f, 0.12f, 0.06f, 14, 1.0f, 0.96f, 0.86f, 0.10f, 2f)
        }
        acc.addBox(0f, 1.66f, 0.38f, 1.18f, 0.10f, 0.10f, 1.0f, 0.96f, 0.86f, 0.10f, 2f)
        acc.addBox(-0.68f, 0.62f, -1.90f, 0.20f, 0.24f, 0.08f, 0.85f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(0.68f, 0.62f, -1.90f, 0.20f, 0.24f, 0.08f, 0.85f, 0.12f, 0.10f, 0.14f, 3f)
        acc.addBox(-0.68f, 0.44f, -1.90f, 0.18f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addBox(0.68f, 0.44f, -1.90f, 0.18f, 0.10f, 0.08f, 0.88f, 0.90f, 0.94f, 0.14f, 4f)
        acc.addBox(0f, 0.90f, 0.34f, 1.40f, 0.22f, 0.42f, 0.15f, 0.16f, 0.16f, 0.75f, 0f)
    }

    /** High-detail mud-terrain knobby tire + brake disc + rim style */
    fun buildWheelMesh(style: WheelStyle): GpuMesh {
        val acc = SolidMeshAccumulator()
        val tireR = 0.48f * style.tireScale
        val tireW = 0.35f * style.tireScale
        acc.addCylinderX(0f, 0f, 0f, tireR, tireW, 20, 0.11f, 0.11f, 0.12f, 0.90f, 0f, bevelRatio = 0.14f)

        // Chunky alternating off-road mud-terrain tread blocks around tire
        val lugCount = 14
        for (i in 0 until lugCount) {
            val ang = (i.toFloat() / lugCount) * (2f * PI.toFloat())
            val ly = cos(ang) * (tireR - 0.008f)
            val lz = sin(ang) * (tireR - 0.008f)
            val sideOff = if (i % 2 == 0) 0.03f else -0.03f
            acc.addBox(sideOff, ly, lz, tireW * 0.76f, 0.072f, 0.078f, 0.09f, 0.09f, 0.10f, 0.92f, 0f)
        }

        val rc = style.rimColorRgb
        val rimR = tireR * 0.56f
        acc.addCylinderX(0f, 0f, 0f, rimR, tireW * 0.96f, 16, rc[0], rc[1], rc[2], 0.26f, 0f)
        acc.addCylinderX(0f, 0f, 0f, rimR * 0.34f, tireW * 1.07f, 12, 0.20f, 0.21f, 0.22f, 0.30f, 0f)

        val spokes = when (style) {
            WheelStyle.ALLOY -> 5
            WheelStyle.BEADLOCK -> 10
            WheelStyle.STEELIE -> 6
        }
        val boltR = rimR * 0.76f
        for (i in 0 until spokes) {
            val ang = (i.toFloat() / spokes) * (2f * PI.toFloat())
            val sy = cos(ang) * boltR
            val sz = sin(ang) * boltR
            val spokeColor = if (style == WheelStyle.BEADLOCK) floatArrayOf(0.90f, 0.54f, 0.20f) else floatArrayOf(0.22f, 0.23f, 0.25f)
            acc.addBox(0f, sy, sz, tireW * 1.05f, 0.052f, 0.052f, spokeColor[0], spokeColor[1], spokeColor[2], 0.28f, 0f)
        }
        return acc.upload()
    }

    fun buildSuspensionStrutMesh(): GpuMesh {
        val acc = SolidMeshAccumulator()
        acc.addCylinderY(0f, 0f, 0f, 0.045f, 0.045f, 1.0f, 8, 0.74f, 0.76f, 0.78f, 0.24f, 0f)
        for (i in 0..5) {
            val y = 0.18f + i * 0.13f
            acc.addCylinderY(0f, y, 0f, 0.095f, 0.095f, 0.048f, 10, 0.92f, 0.44f, 0.15f, 0.32f, 0f)
        }
        return acc.upload()
    }

    fun buildSteeringWheelMesh(): GpuMesh {
        val acc = SolidMeshAccumulator()
        val segs = 16
        val rad = 0.19f
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * (2f * PI.toFloat())
            val x = cos(a) * rad
            val y = sin(a) * rad
            acc.addBox(x, y, 0f, 0.055f, 0.055f, 0.036f, 0.14f, 0.15f, 0.16f, 0.62f, 0f)
        }
        acc.addBox(0f, 0f, 0f, 0.10f, 0.10f, 0.045f, 0.18f, 0.19f, 0.20f, 0.50f, 0f)
        acc.addBox(0f, 0f, 0f, 0.36f, 0.035f, 0.03f, 0.64f, 0.66f, 0.68f, 0.30f, 0f)
        acc.addBox(0f, -0.09f, 0f, 0.038f, 0.18f, 0.03f, 0.64f, 0.66f, 0.68f, 0.30f, 0f)
        acc.addBox(0f, rad, 0.005f, 0.035f, 0.058f, 0.040f, 0.92f, 0.52f, 0.20f, 0.38f, 0f)
        return acc.upload()
    }
}
