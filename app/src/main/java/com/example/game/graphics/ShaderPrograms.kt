package com.example.game.graphics

import android.opengl.GLES30
import android.util.Log

/**
 * Stylized Painterly 3D Realism OpenGL ES 3.00 Shader Suite:
 * - Real-time Shadow Depth Shaders (Solid & Instanced)
 * - Painterly Atmospheric Sky Dome with Soft Horizon Glow, Wispy Clouds & Dual Day/Sunset Moods
 * - Multi-Layered Distant Alpine Mountain Range Shader with Aerial Perspective & Snow Veins
 * - Painterly Multi-Biome Terrain Shader (Golden Meadows / Sunset Plum Hills, Ochre Dirt Roads,
 *   Stratified Blue-Slate Cliffs, Lakeside Sand, 3x3 PCF Soft Shadows & Headlight Cones)
 * - Turquoise Mirrored Lake & River Water Shader with Shoreline Treeline Reflections & Ripples
 * - Animated Multi-Tier Cliff Waterfall Shader
 * - Instanced Forest & Foliage Shader (Slender Emerald Pines, Luminous Golden Larch Spires,
 *   Dense Waving Golden/Burnt-Orange Grass with Subsurface Rim Backlighting)
 * - Satin-Painterly PBR 4x4 Vehicle & Architecture Shader with Trail Mud Patina & Emissive Lamps
 * - Pooled Atmospheric Particle & Rain Shader
 */
class ShaderPrograms {
    val skyProgram: Int
    val mountainProgram: Int
    val terrainProgram: Int
    val waterProgram: Int
    val waterfallProgram: Int
    val instancedProgram: Int
    val solidProgram: Int
    val particleProgram: Int
    val shadowSolidProgram: Int
    val shadowInstancedProgram: Int

    // Pre-cached uniform locations (zero per-frame glGetUniformLocation JNI lookups)
    val locShadowSolidLightVp: Int
    val locShadowSolidModel: Int
    val locShadowInstLightVp: Int

    val locSkyVp: Int
    val locSkyCamPos: Int
    val locSkyZenith: Int
    val locSkyHorizon: Int
    val locSkySunDir: Int
    val locSkySunColor: Int
    val locSkyCloudCov: Int
    val locSkyTime: Int
    val locSkyStarVis: Int
    val locSkyQuality: Int

    val locMtnVp: Int
    val locMtnCamPos: Int
    val locMtnSunDir: Int
    val locMtnSunColor: Int
    val locMtnSkyZenith: Int
    val locMtnSkyHorizon: Int
    val locMtnFogColor: Int
    val locMtnSunset: Int

    val locTerrShadowMap: Int
    val locTerrVp: Int
    val locTerrLightVp: Int
    val locTerrCamPos: Int
    val locTerrSunDir: Int
    val locTerrSunColor: Int
    val locTerrAmbSky: Int
    val locTerrAmbGround: Int
    val locTerrFogColor: Int
    val locTerrFogDensity: Int
    val locTerrWetness: Int
    val locTerrSunset: Int
    val locTerrQuality: Int
    val locTerrVehPos: Int
    val locTerrVehFwd: Int
    val locTerrVehRight: Int
    val locTerrHeadlights: Int
    val locTerrShadowStr: Int
    val locTerrShadowUvScale: Int
    val locTerrShadowTapMode: Int

    val locWaterShadowMap: Int
    val locWaterVp: Int
    val locWaterLightVp: Int
    val locWaterCamPos: Int
    val locWaterSunDir: Int
    val locWaterSunColor: Int
    val locWaterSkyZenith: Int
    val locWaterSkyHorizon: Int
    val locWaterFogColor: Int
    val locWaterFogDensity: Int
    val locWaterTime: Int
    val locWaterSunset: Int
    val locWaterQuality: Int
    val locWaterShadowStr: Int
    val locWaterShadowUvScale: Int
    val locWaterShadowTapMode: Int

    val locWfVp: Int
    val locWfCamPos: Int
    val locWfSunDir: Int
    val locWfSunColor: Int
    val locWfAmbSky: Int
    val locWfFogColor: Int
    val locWfFogDensity: Int
    val locWfTime: Int

    val locInstShadowMap: Int
    val locInstVp: Int
    val locInstLightVp: Int
    val locInstCamPos: Int
    val locInstSunDir: Int
    val locInstSunColor: Int
    val locInstAmbSky: Int
    val locInstAmbGround: Int
    val locInstFogColor: Int
    val locInstFogDensity: Int
    val locInstTime: Int
    val locInstWind: Int
    val locInstSunset: Int
    val locInstFoliageMode: Int
    val locInstShadowStr: Int
    val locInstShadowUvScale: Int
    val locInstShadowTapMode: Int
    val locInstSway: Int
    val locInstAutumn: Int
    val locInstSubsurf: Int
    val locInstFadeStart: Int
    val locInstFadeEnd: Int

    val locSolidShadowMap: Int
    val locSolidModel: Int
    val locSolidVp: Int
    val locSolidLightVp: Int
    val locSolidCamPos: Int
    val locSolidSunDir: Int
    val locSolidSunColor: Int
    val locSolidAmbSky: Int
    val locSolidAmbGround: Int
    val locSolidFogColor: Int
    val locSolidFogDensity: Int
    val locSolidPaint: Int
    val locSolidHlEm: Int
    val locSolidBrkEm: Int
    val locSolidRevEm: Int
    val locSolidWetness: Int
    val locSolidShadowStr: Int
    val locSolidShadowUvScale: Int
    val locSolidShadowTapMode: Int
    val locSolidMud: Int

    val locPartVp: Int
    val locPartRight: Int
    val locPartUp: Int

    init {
        skyProgram = compileProgram(SKY_VS, SKY_FS, "Sky")
        mountainProgram = compileProgram(MOUNTAIN_VS, MOUNTAIN_FS, "DistantMountains")
        terrainProgram = compileProgram(TERRAIN_VS, TERRAIN_FS, "Terrain")
        waterProgram = compileProgram(WATER_VS, WATER_FS, "Water")
        waterfallProgram = compileProgram(WATERFALL_VS, WATERFALL_FS, "Waterfall")
        instancedProgram = compileProgram(INSTANCED_VS, INSTANCED_FS, "Instanced")
        solidProgram = compileProgram(SOLID_VS, SOLID_FS, "Solid")
        particleProgram = compileProgram(PARTICLE_VS, PARTICLE_FS, "Particle")
        shadowSolidProgram = compileProgram(SHADOW_SOLID_VS, SHADOW_FS, "ShadowSolid")
        shadowInstancedProgram = compileProgram(SHADOW_INSTANCED_VS, SHADOW_FS, "ShadowInstanced")

        locShadowSolidLightVp = GLES30.glGetUniformLocation(shadowSolidProgram, "uLightViewProj")
        locShadowSolidModel = GLES30.glGetUniformLocation(shadowSolidProgram, "uModel")
        locShadowInstLightVp = GLES30.glGetUniformLocation(shadowInstancedProgram, "uLightViewProj")

        locSkyVp = GLES30.glGetUniformLocation(skyProgram, "uViewProj")
        locSkyCamPos = GLES30.glGetUniformLocation(skyProgram, "uCamPos")
        locSkyZenith = GLES30.glGetUniformLocation(skyProgram, "uZenithColor")
        locSkyHorizon = GLES30.glGetUniformLocation(skyProgram, "uHorizonColor")
        locSkySunDir = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
        locSkySunColor = GLES30.glGetUniformLocation(skyProgram, "uSunColor")
        locSkyCloudCov = GLES30.glGetUniformLocation(skyProgram, "uCloudCoverage")
        locSkyTime = GLES30.glGetUniformLocation(skyProgram, "uTime")
        locSkyStarVis = GLES30.glGetUniformLocation(skyProgram, "uStarVis")
        locSkyQuality = GLES30.glGetUniformLocation(skyProgram, "uQualityLevel")

        locMtnVp = GLES30.glGetUniformLocation(mountainProgram, "uViewProj")
        locMtnCamPos = GLES30.glGetUniformLocation(mountainProgram, "uCamPos")
        locMtnSunDir = GLES30.glGetUniformLocation(mountainProgram, "uSunDir")
        locMtnSunColor = GLES30.glGetUniformLocation(mountainProgram, "uSunColor")
        locMtnSkyZenith = GLES30.glGetUniformLocation(mountainProgram, "uSkyZenith")
        locMtnSkyHorizon = GLES30.glGetUniformLocation(mountainProgram, "uSkyHorizon")
        locMtnFogColor = GLES30.glGetUniformLocation(mountainProgram, "uFogColor")
        locMtnSunset = GLES30.glGetUniformLocation(mountainProgram, "uSunsetFactor")

        locTerrShadowMap = GLES30.glGetUniformLocation(terrainProgram, "uShadowMap")
        locTerrVp = GLES30.glGetUniformLocation(terrainProgram, "uViewProj")
        locTerrLightVp = GLES30.glGetUniformLocation(terrainProgram, "uLightViewProj")
        locTerrCamPos = GLES30.glGetUniformLocation(terrainProgram, "uCamPos")
        locTerrSunDir = GLES30.glGetUniformLocation(terrainProgram, "uSunDir")
        locTerrSunColor = GLES30.glGetUniformLocation(terrainProgram, "uSunColor")
        locTerrAmbSky = GLES30.glGetUniformLocation(terrainProgram, "uAmbientSky")
        locTerrAmbGround = GLES30.glGetUniformLocation(terrainProgram, "uAmbientGround")
        locTerrFogColor = GLES30.glGetUniformLocation(terrainProgram, "uFogColor")
        locTerrFogDensity = GLES30.glGetUniformLocation(terrainProgram, "uFogDensity")
        locTerrWetness = GLES30.glGetUniformLocation(terrainProgram, "uWetness")
        locTerrSunset = GLES30.glGetUniformLocation(terrainProgram, "uSunsetFactor")
        locTerrQuality = GLES30.glGetUniformLocation(terrainProgram, "uQualityLevel")
        locTerrVehPos = GLES30.glGetUniformLocation(terrainProgram, "uVehiclePos")
        locTerrVehFwd = GLES30.glGetUniformLocation(terrainProgram, "uVehicleFwd")
        locTerrVehRight = GLES30.glGetUniformLocation(terrainProgram, "uVehicleRight")
        locTerrHeadlights = GLES30.glGetUniformLocation(terrainProgram, "uHeadlightsOn")
        locTerrShadowStr = GLES30.glGetUniformLocation(terrainProgram, "uShadowStrength")
        locTerrShadowUvScale = GLES30.glGetUniformLocation(terrainProgram, "uShadowUvScale")
        locTerrShadowTapMode = GLES30.glGetUniformLocation(terrainProgram, "uShadowTapMode")

        locWaterShadowMap = GLES30.glGetUniformLocation(waterProgram, "uShadowMap")
        locWaterVp = GLES30.glGetUniformLocation(waterProgram, "uViewProj")
        locWaterLightVp = GLES30.glGetUniformLocation(waterProgram, "uLightViewProj")
        locWaterCamPos = GLES30.glGetUniformLocation(waterProgram, "uCamPos")
        locWaterSunDir = GLES30.glGetUniformLocation(waterProgram, "uSunDir")
        locWaterSunColor = GLES30.glGetUniformLocation(waterProgram, "uSunColor")
        locWaterSkyZenith = GLES30.glGetUniformLocation(waterProgram, "uSkyZenith")
        locWaterSkyHorizon = GLES30.glGetUniformLocation(waterProgram, "uSkyHorizon")
        locWaterFogColor = GLES30.glGetUniformLocation(waterProgram, "uFogColor")
        locWaterFogDensity = GLES30.glGetUniformLocation(waterProgram, "uFogDensity")
        locWaterTime = GLES30.glGetUniformLocation(waterProgram, "uTime")
        locWaterSunset = GLES30.glGetUniformLocation(waterProgram, "uSunsetFactor")
        locWaterQuality = GLES30.glGetUniformLocation(waterProgram, "uQualityLevel")
        locWaterShadowStr = GLES30.glGetUniformLocation(waterProgram, "uShadowStrength")
        locWaterShadowUvScale = GLES30.glGetUniformLocation(waterProgram, "uShadowUvScale")
        locWaterShadowTapMode = GLES30.glGetUniformLocation(waterProgram, "uShadowTapMode")

        locWfVp = GLES30.glGetUniformLocation(waterfallProgram, "uViewProj")
        locWfCamPos = GLES30.glGetUniformLocation(waterfallProgram, "uCamPos")
        locWfSunDir = GLES30.glGetUniformLocation(waterfallProgram, "uSunDir")
        locWfSunColor = GLES30.glGetUniformLocation(waterfallProgram, "uSunColor")
        locWfAmbSky = GLES30.glGetUniformLocation(waterfallProgram, "uAmbientSky")
        locWfFogColor = GLES30.glGetUniformLocation(waterfallProgram, "uFogColor")
        locWfFogDensity = GLES30.glGetUniformLocation(waterfallProgram, "uFogDensity")
        locWfTime = GLES30.glGetUniformLocation(waterfallProgram, "uTime")

        locInstShadowMap = GLES30.glGetUniformLocation(instancedProgram, "uShadowMap")
        locInstVp = GLES30.glGetUniformLocation(instancedProgram, "uViewProj")
        locInstLightVp = GLES30.glGetUniformLocation(instancedProgram, "uLightViewProj")
        locInstCamPos = GLES30.glGetUniformLocation(instancedProgram, "uCamPos")
        locInstSunDir = GLES30.glGetUniformLocation(instancedProgram, "uSunDir")
        locInstSunColor = GLES30.glGetUniformLocation(instancedProgram, "uSunColor")
        locInstAmbSky = GLES30.glGetUniformLocation(instancedProgram, "uAmbientSky")
        locInstAmbGround = GLES30.glGetUniformLocation(instancedProgram, "uAmbientGround")
        locInstFogColor = GLES30.glGetUniformLocation(instancedProgram, "uFogColor")
        locInstFogDensity = GLES30.glGetUniformLocation(instancedProgram, "uFogDensity")
        locInstTime = GLES30.glGetUniformLocation(instancedProgram, "uTime")
        locInstWind = GLES30.glGetUniformLocation(instancedProgram, "uWindStrength")
        locInstSunset = GLES30.glGetUniformLocation(instancedProgram, "uSunsetFactor")
        locInstFoliageMode = GLES30.glGetUniformLocation(instancedProgram, "uFoliageMode")
        locInstShadowStr = GLES30.glGetUniformLocation(instancedProgram, "uShadowStrength")
        locInstShadowUvScale = GLES30.glGetUniformLocation(instancedProgram, "uShadowUvScale")
        locInstShadowTapMode = GLES30.glGetUniformLocation(instancedProgram, "uShadowTapMode")
        locInstSway = GLES30.glGetUniformLocation(instancedProgram, "uSwayFactor")
        locInstAutumn = GLES30.glGetUniformLocation(instancedProgram, "uAutumnShift")
        locInstSubsurf = GLES30.glGetUniformLocation(instancedProgram, "uSubsurface")
        locInstFadeStart = GLES30.glGetUniformLocation(instancedProgram, "uFadeStart")
        locInstFadeEnd = GLES30.glGetUniformLocation(instancedProgram, "uFadeEnd")

        locSolidShadowMap = GLES30.glGetUniformLocation(solidProgram, "uShadowMap")
        locSolidModel = GLES30.glGetUniformLocation(solidProgram, "uModel")
        locSolidVp = GLES30.glGetUniformLocation(solidProgram, "uViewProj")
        locSolidLightVp = GLES30.glGetUniformLocation(solidProgram, "uLightViewProj")
        locSolidCamPos = GLES30.glGetUniformLocation(solidProgram, "uCamPos")
        locSolidSunDir = GLES30.glGetUniformLocation(solidProgram, "uSunDir")
        locSolidSunColor = GLES30.glGetUniformLocation(solidProgram, "uSunColor")
        locSolidAmbSky = GLES30.glGetUniformLocation(solidProgram, "uAmbientSky")
        locSolidAmbGround = GLES30.glGetUniformLocation(solidProgram, "uAmbientGround")
        locSolidFogColor = GLES30.glGetUniformLocation(solidProgram, "uFogColor")
        locSolidFogDensity = GLES30.glGetUniformLocation(solidProgram, "uFogDensity")
        locSolidPaint = GLES30.glGetUniformLocation(solidProgram, "uPaintColor")
        locSolidHlEm = GLES30.glGetUniformLocation(solidProgram, "uHeadlightEmissive")
        locSolidBrkEm = GLES30.glGetUniformLocation(solidProgram, "uBrakeEmissive")
        locSolidRevEm = GLES30.glGetUniformLocation(solidProgram, "uReverseEmissive")
        locSolidWetness = GLES30.glGetUniformLocation(solidProgram, "uWetness")
        locSolidShadowStr = GLES30.glGetUniformLocation(solidProgram, "uShadowStrength")
        locSolidShadowUvScale = GLES30.glGetUniformLocation(solidProgram, "uShadowUvScale")
        locSolidShadowTapMode = GLES30.glGetUniformLocation(solidProgram, "uShadowTapMode")
        locSolidMud = GLES30.glGetUniformLocation(solidProgram, "uMudDirtiness")

        locPartVp = GLES30.glGetUniformLocation(particleProgram, "uViewProj")
        locPartRight = GLES30.glGetUniformLocation(particleProgram, "uCamRight")
        locPartUp = GLES30.glGetUniformLocation(particleProgram, "uCamUp")
    }

    fun release() {
        val progs = intArrayOf(
            skyProgram, mountainProgram, terrainProgram, waterProgram, waterfallProgram,
            instancedProgram, solidProgram, particleProgram,
            shadowSolidProgram, shadowInstancedProgram
        )
        for (p in progs) {
            if (p != 0) GLES30.glDeleteProgram(p)
        }
    }

    private fun compileProgram(vsSrc: String, fsSrc: String, tag: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc, "${tag}_VS")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc, "${tag}_FS")
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ShaderPrograms", "Link error ($tag): ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String, tag: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("ShaderPrograms", "Compile error ($tag): ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    companion object {
        // Shared GLSL snippet: Filmic ACES Tone Mapping + Soft PCF Shadows + Painterly Atmospheric Fog
        private const val COMMON_PBR_LIB = """
vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    vec3 mapped = clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
    return pow(mapped, vec3(1.0 / 2.2));
}

float calcSoftShadow(sampler2D shadowMap, vec4 lightSpacePos, float ndotl, float shadowStrength, float uvScale, float tapMode) {
    if (shadowStrength < 0.05 || ndotl < 0.01) return 1.0;
    vec3 proj = lightSpacePos.xyz / lightSpacePos.w;
    proj = proj * 0.5 + 0.5;
    if (proj.x < 0.01 || proj.x > 0.99 || proj.y < 0.01 || proj.y > 0.99 || proj.z > 0.995) {
        return 1.0;
    }
    float edgeDist = max(abs(proj.x - 0.5), abs(proj.y - 0.5)) * 2.0;
    float edgeFade = 1.0 - smoothstep(0.80, 0.99, edgeDist);

    float bias = max(0.0020 * (1.0 - ndotl), 0.0007);
    vec2 scaledUv = proj.xy * uvScale;
    vec2 texel = 1.0 / vec2(textureSize(shadowMap, 0));
    float occ = 0.0;
    if (tapMode < 1.5) {
        vec2 t = texel * 1.35;
        occ += (proj.z - bias > texture(shadowMap, scaledUv + vec2(-t.x, -t.y)).r) ? 1.0 : 0.0;
        occ += (proj.z - bias > texture(shadowMap, scaledUv + vec2( t.x, -t.y)).r) ? 1.0 : 0.0;
        occ += (proj.z - bias > texture(shadowMap, scaledUv + vec2(-t.x,  t.y)).r) ? 1.0 : 0.0;
        occ += (proj.z - bias > texture(shadowMap, scaledUv + vec2( t.x,  t.y)).r) ? 1.0 : 0.0;
        occ *= 0.25;
    } else {
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                float pcfDepth = texture(shadowMap, scaledUv + vec2(float(x), float(y)) * texel * 1.45).r;
                occ += (proj.z - bias > pcfDepth) ? 1.0 : 0.0;
            }
        }
        occ /= 9.0;
    }
    // Stylized painterly shadow softness: crisp silhouettes without muddy black crushing
    return 1.0 - occ * 0.62 * shadowStrength * edgeFade;
}

vec3 applyAtmosphericFog(vec3 color, vec3 worldPos, vec3 camPos, vec3 sunDir, vec3 sunColor, vec3 fogColor, float fogDensity) {
    vec3 toFrag = worldPos - camPos;
    float dist = length(toFrag);
    vec3 viewDir = toFrag / max(dist, 0.001);

    // Layered painterly aerial perspective
    float distFog = 1.0 - exp(-pow(dist * fogDensity, 1.42));
    // Soft luminous valley mist pooling gently in lower lakes & hollows
    float heightFactor = exp(-max(0.0, worldPos.y + 1.2) * 0.14);
    float valleyMist = clamp((1.0 - exp(-dist * fogDensity * 1.55)) * heightFactor * 0.36, 0.0, 0.56);
    float totalFog = clamp(distFog + valleyMist * (1.0 - distFog), 0.0, 0.94);

    // Soft Mie sun haze scattering when looking toward the sun
    float sunAlign = max(dot(viewDir, normalize(sunDir)), 0.0);
    vec3 scatterFog = mix(fogColor, fogColor + sunColor * 0.30, pow(sunAlign, 5.0) * 0.55);
    return mix(color, scatterFog, totalFog);
}

// Cook-Torrance GGX Specular Microfacet BRDF
vec3 evalPbrSpecular(vec3 N, vec3 V, vec3 L, vec3 F0, float roughness) {
    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float ndotv = max(dot(N, V), 0.001);
    float ndotl = max(dot(N, L), 0.001);
    float vdoth = max(dot(V, H), 0.0);

    float a = roughness * roughness;
    float a2 = a * a;
    float denom = (ndoth * ndoth * (a2 - 1.0) + 1.0);
    float D = a2 / max(3.14159 * denom * denom, 0.0001);

    vec3 F = F0 + (1.0 - F0) * pow(1.0 - vdoth, 5.0);

    float k = (roughness + 1.0);
    k = (k * k) / 8.0;
    float g1 = ndotv / (ndotv * (1.0 - k) + k);
    float g2 = ndotl / (ndotl * (1.0 - k) + k);
    float G = g1 * g2;

    return (D * F * G) / max(4.0 * ndotv * ndotl, 0.001);
}
"""

        // 0. SHADOW DEPTH PASS SHADERS
        private const val SHADOW_SOLID_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uLightViewProj;
uniform mat4 uModel;
void main() {
    gl_Position = uLightViewProj * uModel * vec4(aPos, 1.0);
}
"""
        private const val SHADOW_INSTANCED_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 3) in vec4 aInstPosScale;
layout(location = 4) in vec2 aInstYawVar;
uniform mat4 uLightViewProj;
void main() {
    float yaw = aInstYawVar.x;
    float c = cos(yaw);
    float s = sin(yaw);
    vec3 sc = aPos * aInstPosScale.w;
    vec3 rp = vec3(sc.x * c - sc.z * s, sc.y, sc.x * s + sc.z * c);
    vec3 wp = aInstPosScale.xyz + rp;
    gl_Position = uLightViewProj * vec4(wp, 1.0);
}
"""
        private const val SHADOW_FS = """#version 300 es
precision highp float;
void main() {
}
"""

        // 1. PAINTERLY ATMOSPHERIC SKY DOME SHADER
        private const val SKY_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
uniform vec3 uCamPos;
out vec3 vDir;
void main() {
    vDir = normalize(aPos);
    vec3 worldPos = uCamPos + aPos * 500.0;
    vec4 clip = uViewProj * vec4(worldPos, 1.0);
    gl_Position = clip.xyww;
}
"""
        private const val SKY_FS = """#version 300 es
precision highp float;
in vec3 vDir;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uCloudCoverage;
uniform float uTime;
uniform float uStarVis;
uniform float uQualityLevel;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbmFast(vec2 p) {
    return 0.64 * noise(p) + 0.36 * noise(p * 2.04 + vec2(2.3, 6.7));
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.54;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.02 + vec2(2.3, 6.7);
        a *= 0.48;
    }
    return v;
}

vec3 acesToneMap(vec3 x) {
    vec3 m = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
    return pow(m, vec3(1.0 / 2.2));
}

void main() {
    vec3 d = normalize(vDir);
    float h = clamp(d.y, 0.0, 1.0);

    // Painterly multi-stop sky gradient: soft luminous horizon mist -> serene mid-sky -> rich zenith
    vec3 midSky = mix(uHorizonColor, uZenithColor, 0.52);
    vec3 sky = mix(uHorizonColor * 1.05, midSky, smoothstep(0.0, 0.34, h));
    sky = mix(sky, uZenithColor * 0.96, smoothstep(0.24, 0.92, h));
    float horizonGlow = exp(-abs(d.y) * 7.2);
    sky += uHorizonColor * horizonGlow * 0.16;

    // Soft painterly Sun / Moon disc & warm atmospheric halo
    vec3 L = normalize(uSunDir);
    float sunDot = max(dot(d, L), 0.0);
    float broadHaze = pow(sunDot, 3.8) * 0.28;
    float tightGlow = pow(sunDot, 36.0) * 0.55;
    float disc = smoothstep(0.9964, 0.9986, sunDot);
    float clearFactor = 1.0 - uCloudCoverage * 0.62;
    sky += uSunColor * (broadHaze * clearFactor + tightGlow * clearFactor + disc * 2.8 * (1.0 - uCloudCoverage * 0.72));

    // Crisp alpine starfield at night (plus subtle bright stars in upper dusk)
    if (uStarVis > 0.02 && d.y > 0.08) {
        vec2 starUv = floor(d.xz / (d.y + 0.15) * 110.0);
        float s = hash21(starUv);
        if (s > 0.991) {
            float twinkle = 0.65 + 0.35 * sin(uTime * 3.0 + s * 75.0);
            sky += vec3(0.92, 0.96, 1.0) * uStarVis * twinkle * 1.40 * smoothstep(0.08, 0.32, d.y);
        }
    }

    // Soft silky painterly clouds drifting gently over mountain ranges (scaled octaves for mobile GPU)
    if (d.y > 0.04) {
        vec2 uv1 = d.xz / (d.y + 0.22) * 1.15 + vec2(uTime * 0.008, uTime * 0.003);
        float thresh = mix(0.66, 0.28, uCloudCoverage);
        float cloudVal;
        float litSide;
        if (uQualityLevel < 1.5) {
            cloudVal = fbmFast(uv1);
            litSide = clamp(0.55 + cloudVal * 0.35, 0.25, 1.0);
        } else {
            vec2 uv2 = d.xz / (d.y + 0.30) * 2.10 + vec2(uTime * 0.004, -uTime * 0.002);
            float c1 = fbm(uv1);
            float c2 = fbmFast(uv2);
            cloudVal = c1 * 0.76 + c2 * 0.24;
            float cSunOffset = fbmFast(uv1 + L.xz * 0.10);
            litSide = clamp((cloudVal - cSunOffset) * 1.8 + 0.62, 0.18, 1.0);
        }
        float cloudAlpha = smoothstep(thresh, thresh + 0.28, cloudVal) * smoothstep(0.04, 0.24, d.y);
        float rimGlow = pow(sunDot, 10.0) * smoothstep(thresh, thresh + 0.18, cloudVal) * 0.75;

        vec3 cloudLit = mix(uHorizonColor * 1.08, vec3(1.10, 1.04, 0.96) * max(0.38, uSunColor.r), 0.54);
        vec3 cloudDark = mix(uZenithColor * 0.56, uHorizonColor * 0.64, 0.50);
        vec3 cloudCol = mix(cloudDark, cloudLit, litSide) + uSunColor * rimGlow;
        sky = mix(sky, cloudCol, cloudAlpha * mix(0.42, 0.88, uCloudCoverage));
    }

    fragColor = vec4(acesToneMap(sky), 1.0);
}
"""

        // 1B. MULTI-LAYERED DISTANT ALPINE MOUNTAIN PANORAMA SHADER
        private const val MOUNTAIN_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aMeta; // x = heightNorm (0..1), y = layerDepth (0=near, 1=far), z = snowStreak (0..1)

uniform mat4 uViewProj;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vMeta;

void main() {
    vWorldPos = aPos;
    vNormal = normalize(aNormal);
    vMeta = aMeta;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""
        private const val MOUNTAIN_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vMeta;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyZenith;
uniform vec3 uSkyHorizon;
uniform vec3 uFogColor;
uniform float uSunsetFactor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float mnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec3 acesToneMap(vec3 x) {
    vec3 m = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
    return pow(m, vec3(1.0 / 2.2));
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    float hNorm = clamp(vMeta.x, 0.0, 1.0);
    float layer = clamp(vMeta.y, 0.0, 1.0);
    float snowHint = clamp(vMeta.z, 0.0, 1.0);

    float ndotl = clamp(dot(N, L) * 0.72 + 0.28, 0.0, 1.0);

    // Painterly snow gullies & rocky ridge streaks along alpine faces
    float ridgeNoise = mnoise(vWorldPos.xz * 0.022 + vec2(vWorldPos.y * 0.03, 0.0));
    float fineStreak = mnoise(vWorldPos.xz * 0.065 + vec2(0.0, vWorldPos.y * 0.08));
    float snowMask = smoothstep(0.42, 0.84, hNorm + (ridgeNoise - 0.45) * 0.34 + snowHint * 0.22)
                   * smoothstep(0.20, 0.68, N.y + fineStreak * 0.24);

    // Hazy distant forest band carpeting lower foothills
    float forestBand = (1.0 - smoothstep(0.10, 0.44, hNorm)) * (1.0 - layer * 0.45);

    // Sunny Day palette: Misty teal-emerald foothills -> Glacial powder-blue peaks -> Soft snow ridges
    vec3 dayForest = vec3(0.11, 0.30, 0.26);
    vec3 dayRock   = mix(vec3(0.22, 0.42, 0.49), vec3(0.36, 0.56, 0.62), ndotl);
    vec3 daySnow   = mix(vec3(0.58, 0.74, 0.79), vec3(0.86, 0.91, 0.90), ndotl);
    vec3 colDay = mix(dayRock, dayForest, forestBand * 0.75);
    colDay = mix(colDay, daySnow, snowMask * 0.78);

    // Sunset palette: Deep indigo-teal wooded base -> Dusty violet slopes -> Rose-peach alpenglow peaks
    vec3 sunForest = vec3(0.07, 0.12, 0.21);
    vec3 sunRock   = mix(vec3(0.16, 0.11, 0.27), vec3(0.46, 0.23, 0.36), ndotl);
    vec3 sunSnow   = mix(vec3(0.36, 0.24, 0.44), vec3(0.86, 0.44, 0.48), ndotl);
    vec3 colSun = mix(sunRock, sunForest, forestBand * 0.75);
    colSun = mix(colSun, sunSnow, snowMask * 0.72);

    vec3 col = mix(colDay, colSun, uSunsetFactor);

    // Night darkening gracefully follows sunColor luminance
    float dayLight = clamp(max(uSunColor.r, uSunColor.b) * 1.15, 0.18, 1.15);
    col *= dayLight;

    // Multi-layered atmospheric perspective: far mountain layers melt effortlessly into horizon sky!
    vec3 aerialTint = mix(uFogColor, uSkyHorizon * 0.96, 0.45 + layer * 0.35);
    float layerHaze = mix(0.36, 0.76, layer);
    // Soft valley mist hugs the lower mountain base while peaks stay softly sculpted
    float baseMist = (1.0 - smoothstep(0.0, 0.55, hNorm)) * 0.28;
    float totalHaze = clamp(layerHaze + baseMist, 0.0, 0.88);
    col = mix(col, aerialTint, totalHaze);

    fragColor = vec4(acesToneMap(col), 1.0);
}
"""

        // 2. STYLIZED PAINTERLY MULTI-BIOME TERRAIN SHADER WITH SOFT SHADOWS
        private const val TERRAIN_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aBiome1; // grass, mud, gravel, rock
layout(location = 3) in vec2 aBiome2; // sand, snow

uniform mat4 uViewProj;
uniform mat4 uLightViewProj;

out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vBiome1;
out vec2 vBiome2;
out vec4 vLightSpacePos;

void main() {
    vWorldPos = aPos;
    vNormal = normalize(aNormal);
    vBiome1 = aBiome1;
    vBiome2 = aBiome2;
    vLightSpacePos = uLightViewProj * vec4(aPos, 1.0);
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
"""
        private const val TERRAIN_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vBiome1;
in vec2 vBiome2;
in vec4 vLightSpacePos;

uniform sampler2D uShadowMap;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientSky;
uniform vec3 uAmbientGround;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uWetness;
uniform float uSunsetFactor;
uniform float uQualityLevel;
uniform vec3 uVehiclePos;
uniform vec3 uVehicleFwd;
uniform vec3 uVehicleRight;
uniform float uHeadlightsOn;
uniform float uShadowStrength;
uniform float uShadowUvScale;
uniform float uShadowTapMode;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// Smooth painterly micro-brush relief (HIGH/ULTRA only; LOW/MEDIUM use smooth analytic normals!)
float microHeight(vec2 xz) {
    float n1 = vnoise(xz * 0.55);
    float n2 = vnoise(xz * 1.95);
    return n1 * 0.68 + n2 * 0.32;
}
""" + COMMON_PBR_LIB + """
void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    // Scalable procedural painterly brushstrokes: cuts noise evaluations by 55-70% on LOW/MEDIUM!
    vec2 warpedXZ;
    float nHuge;
    float nMacro;
    float nMed;
    float nFine;
    if (uQualityLevel < 0.5) {
        warpedXZ = vWorldPos.xz;
        nHuge  = vnoise(warpedXZ * 0.024);
        nMacro = vnoise(warpedXZ * 0.068);
        nMed   = vnoise(warpedXZ * 0.36);
        nFine  = 0.5;
    } else if (uQualityLevel < 1.5) {
        vec2 warpOff = vec2(vnoise(vWorldPos.xz * 0.022 + vec2(3.7, -1.9)) - 0.5) * 10.0;
        warpedXZ = vWorldPos.xz + warpOff;
        nHuge  = vnoise(warpedXZ * 0.020);
        nMacro = vnoise(warpedXZ * 0.062);
        nMed   = vnoise(warpedXZ * 0.36);
        nFine  = vnoise(vWorldPos.xz * 1.75);
    } else {
        vec2 warpOff = vec2(
            vnoise(vWorldPos.xz * 0.022 + vec2(3.7, -1.9)),
            vnoise(vWorldPos.xz * 0.022 + vec2(-6.4, 4.8))
        ) * 14.0;
        warpedXZ = vWorldPos.xz + warpOff;
        vec2 rotXZ = vec2(
            warpedXZ.x * 0.80 - warpedXZ.y * 0.60,
            warpedXZ.x * 0.60 + warpedXZ.y * 0.80
        );
        nHuge  = vnoise(warpedXZ * 0.018);
        nMacro = vnoise(warpedXZ * 0.058) * 0.64 + vnoise(rotXZ * 0.095) * 0.36;
        nMed   = vnoise(warpedXZ * 0.34) * 0.60 + vnoise(rotXZ * 0.62) * 0.40;
        nFine  = vnoise(vWorldPos.xz * 1.8) * 0.62 + vnoise(rotXZ * 3.1) * 0.38;
    }
    float strata = sin(vWorldPos.y * 1.65 + nHuge * 4.5 + nMacro * 2.6) * 0.5 + 0.5;
    float brushVar = (nMacro * 0.52 + nMed * 0.34 + nFine * 0.14) - 0.5;

    // 1. PAINTERLY MEADOW & FOREST FLOOR GRASS
    // Sunny Day: Radiant golden-yellow rolling meadows blending into deep pine forest pockets
    vec3 dayGoldenMeadow = mix(vec3(0.54, 0.33, 0.055), vec3(0.76, 0.49, 0.085), smoothstep(0.24, 0.78, nMacro));
    vec3 dayForestFloor  = mix(vec3(0.11, 0.27, 0.14), vec3(0.20, 0.34, 0.12), nMed);
    float forestPocket   = smoothstep(0.48, 0.84, nHuge) * smoothstep(2.5, 13.0, vWorldPos.y);
    vec3 colGrassDay     = mix(dayGoldenMeadow, dayForestFloor, forestPocket * 0.58) + brushVar * 0.055;

    // Sunset: Velvety dark plum-earth hillsides with warm copper-orange sunlit crests
    vec3 sunPlumHill     = mix(vec3(0.09, 0.048, 0.075), vec3(0.18, 0.085, 0.095), smoothstep(0.22, 0.78, nMacro));
    vec3 sunCopperSlope  = vec3(0.38, 0.14, 0.055);
    vec3 colGrassSun     = mix(sunPlumHill, sunCopperSlope, smoothstep(0.45, 0.88, nHuge) * 0.45) + brushVar * 0.028;

    vec3 colGrass = mix(colGrassDay, colGrassSun, uSunsetFactor);

    // 2. RICH WHEEL-RUTTED FOREST MUD WITH SKY-REFLECTIVE PUDDLES
    float mudPuddle = smoothstep(0.48, 0.74, nMed);
    vec3 colMudDay = mix(vec3(0.22, 0.12, 0.055), vec3(0.085, 0.050, 0.028), mudPuddle);
    vec3 colMudSun = mix(vec3(0.14, 0.068, 0.055), vec3(0.058, 0.032, 0.038), mudPuddle);
    vec3 colMud = mix(colMudDay, colMudSun, uSunsetFactor) + (nFine - 0.5) * 0.024;

    // 3. SMOOTH PAINTERLY OCHRE DIRT ROADS & BACKCOUNTRY TRAILS
    vec3 colRoadDay = mix(vec3(0.58, 0.34, 0.13), vec3(0.44, 0.25, 0.10), nMed * 0.65 + nHuge * 0.35);
    vec3 colRoadSun = mix(vec3(0.24, 0.11, 0.09), vec3(0.15, 0.075, 0.085), nMed * 0.65 + nHuge * 0.35);
    vec3 colGravel = mix(colRoadDay, colRoadSun, uSunsetFactor) + (nFine - 0.5) * 0.040;

    // 4. PAINTERLY STRATIFIED ALPINE CLIFFS (Glacial Blue-Slate & Warm Sandstone)
    vec3 rockDarkDay = vec3(0.16, 0.22, 0.26);
    vec3 rockMidDay  = vec3(0.29, 0.37, 0.40);
    vec3 rockWarmDay = vec3(0.42, 0.35, 0.26);
    vec3 colRockDay  = mix(rockDarkDay, rockMidDay, strata * 0.58 + nMed * 0.42);
    colRockDay = mix(colRockDay, rockWarmDay, smoothstep(0.52, 0.85, nHuge) * 0.42);

    vec3 rockDarkSun = vec3(0.11, 0.09, 0.16);
    vec3 rockMidSun  = vec3(0.24, 0.15, 0.24);
    vec3 colRockSun  = mix(rockDarkSun, rockMidSun, strata * 0.58 + nMed * 0.42);

    vec3 colRock = mix(colRockDay, colRockSun, uSunsetFactor) + (nFine - 0.5) * 0.038;
    float rockMoss = smoothstep(0.66, 0.90, N.y) * smoothstep(0.40, 0.74, nMacro) * (1.0 - vBiome2.y);
    colRock = mix(colRock, colGrass * 0.85, rockMoss * 0.55);
    float shelfSnow = smoothstep(0.64, 0.90, N.y) * smoothstep(14.5, 22.0, vWorldPos.y);
    vec3 snowTint = mix(vec3(0.84, 0.90, 0.93), vec3(0.72, 0.44, 0.54), uSunsetFactor * 0.65);
    colRock = mix(colRock, snowTint, shelfSnow * 0.62);

    // 5. WARM GOLDEN LAKESIDE SAND SHORELINE
    float ripple = sin(warpedXZ.x * 2.8 + warpedXZ.y * 2.1 + nMed * 3.5) * 0.018;
    vec3 colSandDay = mix(vec3(0.68, 0.47, 0.21), vec3(0.52, 0.36, 0.17), nMed) + ripple;
    vec3 colSandSun = mix(vec3(0.32, 0.15, 0.12), vec3(0.20, 0.095, 0.10), nMed) + ripple * 0.5;
    vec3 colSand = mix(colSandDay, colSandSun, uSunsetFactor);

    // 6. PAINTERLY ALPINE SNOW
    vec3 colSnowDay = mix(vec3(0.66, 0.80, 0.88), vec3(0.94, 0.96, 0.97), nMacro * 0.55 + nMed * 0.25 + 0.2);
    vec3 colSnowSun = mix(vec3(0.36, 0.25, 0.44), vec3(0.86, 0.52, 0.58), nMacro * 0.55 + 0.35);
    vec3 colSnow = mix(colSnowDay, colSnowSun, uSunsetFactor);

    vec3 albedo = colGrass * vBiome1.x
                + colMud * vBiome1.y
                + colGravel * vBiome1.z
                + colRock * vBiome1.w
                + colSand * vBiome2.x
                + colSnow * vBiome2.y;

    // Stylized matte-painterly roughness (smooth matte earth/grass, glossy mud/wet shore)
    float baseRough = 0.92 * vBiome1.x
                    + mix(0.46, 0.14, mudPuddle) * vBiome1.y
                    + 0.84 * vBiome1.z
                    + 0.76 * vBiome1.w
                    + 0.86 * vBiome2.x
                    + 0.42 * vBiome2.y;

    float shoreWet = 1.0 - smoothstep(-1.55, -0.40, vWorldPos.y);
    float localWet = clamp(uWetness * 0.88 + vBiome1.y * 0.46 * mudPuddle + shoreWet * 0.90, 0.0, 1.0);
    albedo *= mix(1.0, 0.64, localWet * 0.68);
    float roughness = clamp(mix(baseRough, 0.15, localWet * 0.80), 0.12, 0.96);

    // Scalable painterly bump normal: HIGH/ULTRA evaluate finite-diff microHeight; LOW/MEDIUM stay ultra-fast!
    vec3 pertN = N;
    float hC = nMed;
    if (uQualityLevel >= 1.5) {
        float bumpEps = 0.24;
        hC = microHeight(vWorldPos.xz);
        float hX = microHeight(vWorldPos.xz + vec2(bumpEps, 0.0));
        float hZ = microHeight(vWorldPos.xz + vec2(0.0, bumpEps));
        float bumpStrength = mix(0.14, 0.36, vBiome1.w + vBiome1.z * 0.45) * (1.0 - localWet * 0.50);
        pertN = normalize(N + vec3((hC - hX) * bumpStrength, 0.0, (hC - hZ) * bumpStrength));
    }

    float rawNdotL = max(dot(pertN, L), 0.0);
    // Soft wrap shading produces lush cinematic sunlit hills without harsh black creases
    float softNdotL = clamp((dot(pertN, L) + 0.18) / 1.18, 0.0, 1.0);

    // Real-time PCF Directional Shadow Map + Grounded Vehicle Contact AO
    float shadow = calcSoftShadow(uShadowMap, vLightSpacePos, rawNdotL, uShadowStrength, uShadowUvScale, uShadowTapMode);
    vec2 toVeh = vWorldPos.xz - uVehiclePos.xz;
    float vehDist = length(toVeh);
    float vehHeightAbove = max(0.0, uVehiclePos.y - vWorldPos.y);
    float contactAo = 1.0;
    if (vehDist < 3.1 && vehHeightAbove < 2.6) {
        float rad = smoothstep(2.55, 0.80, vehDist) * (1.0 - smoothstep(0.25, 2.4, vehHeightAbove));
        contactAo = 1.0 - rad * 0.60;
    }

    vec3 directLight;
    if (uQualityLevel < 0.5) {
        // Fast stylized diffuse on LOW preset (skips Cook-Torrance GGX specular BRDF)
        directLight = albedo * 0.46 * uSunColor * 1.95 * softNdotL * shadow;
    } else {
        vec3 F0 = mix(vec3(0.025), vec3(0.055), localWet);
        vec3 specBrdf = evalPbrSpecular(pertN, V, L, F0, roughness);
        directLight = (albedo * 0.46 + specBrdf * 0.65) * uSunColor * 1.95 * softNdotL * shadow;
    }

    float microAo = 0.88 + 0.12 * hC;
    vec3 hemiAmbient = mix(uAmbientGround * 0.90, uAmbientSky * 1.15, pertN.y * 0.5 + 0.5) * microAo * contactAo;
    vec3 color = albedo * hemiAmbient + directLight;
    if (uQualityLevel >= 0.5 && localWet > 0.08) {
        vec3 envRefl = mix(uAmbientGround, uAmbientSky, clamp(reflect(-V, pertN).y * 0.5 + 0.5, 0.0, 1.0));
        float fresnelWet = pow(1.0 - max(dot(pertN, V), 0.0), 4.0) * (1.0 - roughness) * 0.48;
        color += envRefl * fresnelWet * contactAo;
    }

    // Dual Realistic SUV Headlight Beam Projections
    if (uHeadlightsOn > 0.5) {
        vec3 fwd = normalize(uVehicleFwd);
        vec3 right = normalize(uVehicleRight);
        for (int i = -1; i <= 1; i += 2) {
            vec3 lampPos = uVehiclePos + vec3(0.0, 0.82, 0.0) + fwd * 1.8 + right * (float(i) * 0.68);
            vec3 toFrag = vWorldPos - lampPos;
            float dist = length(toFrag);
            if (dist > 0.8 && dist < 46.0) {
                vec3 dirToFrag = toFrag / dist;
                float align = dot(dirToFrag, fwd);
                float cone = smoothstep(0.74, 0.94, align);
                float atten = 1.0 / (1.0 + 0.0072 * dist * dist);
                color += albedo * vec3(1.22, 1.02, 0.76) * cone * atten * 2.55;
            }
        }
    }

    if (uQualityLevel < 0.5) {
        float dist = length(vWorldPos - uCamPos);
        float simpleFog = clamp(1.0 - exp(-dist * uFogDensity * 1.15), 0.0, 0.92);
        color = mix(color, uFogColor, simpleFog);
    } else {
        color = applyAtmosphericFog(color, vWorldPos, uCamPos, uSunDir, uSunColor, uFogColor, uFogDensity);
    }
    fragColor = vec4(acesToneMap(color), 1.0);
}
"""

        // 3. LUMINOUS TURQUOISE REFLECTIVE LAKE & RIVER WATER SHADER
        private const val WATER_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in float aDepth;

uniform mat4 uViewProj;
uniform mat4 uLightViewProj;
uniform float uTime;

out vec3 vWorldPos;
out float vDepth;
out vec4 vLightSpacePos;

void main() {
    vec3 pos = aPos;
    float waveScale = clamp(aDepth * 0.70, 0.12, 1.0);
    pos.y += (sin(pos.x * 0.46 + uTime * 1.9) * 0.032 + cos(pos.z * 0.58 - uTime * 1.6) * 0.028) * waveScale;
    vWorldPos = pos;
    vDepth = aDepth;
    vLightSpacePos = uLightViewProj * vec4(pos, 1.0);
    gl_Position = uViewProj * vec4(pos, 1.0);
}
"""
        private const val WATER_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in float vDepth;
in vec4 vLightSpacePos;

uniform sampler2D uShadowMap;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyZenith;
uniform vec3 uSkyHorizon;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uTime;
uniform float uSunsetFactor;
uniform float uQualityLevel;
uniform float uShadowStrength;
uniform float uShadowUvScale;
uniform float uShadowTapMode;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float wnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
""" + COMMON_PBR_LIB + """
void main() {
    vec2 p = vWorldPos.xz;

    // Gentle painterly horizontal lake & river ripples (1-layer fast path on LOW, 2-layer on MEDIUM+)
    vec2 flow1 = p * 0.68 + vec2(uTime * 0.24, uTime * 0.42);
    float n1 = wnoise(flow1);
    float n2;
    float nx;
    float nz;
    if (uQualityLevel < 0.5) {
        n2 = n1;
        nx = (wnoise(flow1 + vec2(0.24, 0.0)) - n1) * 0.26;
        nz = (wnoise(flow1 + vec2(0.0, 0.24)) - n1) * 0.26;
    } else {
        vec2 flow2 = p * 1.48 - vec2(uTime * 0.30, uTime * 0.18);
        n2 = wnoise(flow2);
        nx = (wnoise(flow1 + vec2(0.24, 0.0)) - n1) * 0.22 + (wnoise(flow2 + vec2(0.18, 0.0)) - n2) * 0.14;
        nz = (wnoise(flow1 + vec2(0.0, 0.24)) - n1) * 0.22 + (wnoise(flow2 + vec2(0.0, 0.18)) - n2) * 0.14;
    }
    vec3 N = normalize(vec3(nx, 1.0, nz));

    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    float ndotl = max(dot(N, L), 0.0);
    float shadow = calcSoftShadow(uShadowMap, vLightSpacePos, ndotl, uShadowStrength, uShadowUvScale, uShadowTapMode);

    // Rich Turquoise Lake & River Depth Gradient (Day: luminous alpine turquoise, Sunset: indigo-teal dusk)
    float depth = max(0.0, vDepth);
    float absorb = 1.0 - exp(-depth * 1.25);

    vec3 shallowDay = vec3(0.14, 0.62, 0.62); // Bright sunlit turquoise shallows
    vec3 deepDay    = vec3(0.04, 0.30, 0.38); // Deep jewel turquoise-blue lake core
    vec3 shallowSun = vec3(0.14, 0.25, 0.34);
    vec3 deepSun    = vec3(0.05, 0.09, 0.19);

    vec3 waterBody = mix(mix(shallowDay, deepDay, absorb), mix(shallowSun, deepSun, absorb), uSunsetFactor);

    // Subtle sunlit caustics shimmering in shallow water crossings (MEDIUM+)
    if (uQualityLevel >= 0.5) {
        float caust1 = abs(sin(p.x * 2.0 + uTime * 1.8 + n1 * 4.0) * cos(p.y * 2.0 - uTime * 1.5 + n2 * 4.0));
        float caustics = pow(1.0 - caust1, 4.0) * (1.0 - absorb) * 0.34 * shadow;
        waterBody += uSunColor * caustics;
    }

    // Mirror-like Fresnel Sky + Stylized Lakeside Pine & Golden Larch Reflections!
    vec3 R = reflect(-V, N);
    float fresnel = 0.08 + 0.92 * pow(1.0 - max(dot(N, V), 0.0), 3.4);
    vec3 skyRefl = mix(uSkyHorizon * 1.02, uSkyZenith * 0.98, clamp(pow(max(R.y, 0.0), 0.50), 0.0, 1.0));

    // Vertical mirrored spruce + golden larch silhouette bands shimmering across the lake surface
    float reflCoord = (p.x * 0.24 + p.y * 0.17) + nx * 1.65;
    float treeSilhouette = smoothstep(0.32, 0.02, R.y) * smoothstep(0.18, 0.66, sin(reflCoord * 2.3) * 0.5 + 0.5);
    float larchBand = smoothstep(0.68, 0.92, wnoise(vec2(reflCoord * 0.65, 1.7)));
    vec3 pineReflCol = mix(vec3(0.05, 0.22, 0.16), vec3(0.04, 0.08, 0.14), uSunsetFactor);
    vec3 larchReflCol = mix(vec3(0.68, 0.48, 0.07), vec3(0.56, 0.22, 0.10), uSunsetFactor);
    vec3 shoreRefl = mix(pineReflCol, larchReflCol, larchBand) * max(0.32, uSunColor.r);
    skyRefl = mix(skyRefl, shoreRefl, treeSilhouette * 0.58);

    // Crisp sun specular sparkle on ripples
    vec3 H = normalize(L + V);
    float sunGlint = pow(max(dot(N, H), 0.0), 140.0) * 2.6 * shadow;

    float litScale = clamp(max(uSunColor.r, uSunColor.b), 0.24, 1.15);
    vec3 col = mix(waterBody * litScale * (0.58 + 0.42 * shadow), skyRefl, clamp(fresnel * 0.84, 0.12, 0.86)) + uSunColor * sunGlint;

    // Gentle animated shoreline foam & shallow ripple highlight
    float foamBand = (1.0 - smoothstep(0.02, 0.34, depth)) * smoothstep(0.34, 0.74, n1 * 0.62 + n2 * 0.38 + 0.16 * sin(uTime * 2.2 + p.x));
    vec3 foamCol = mix(vec3(0.84, 0.95, 0.94), vec3(0.86, 0.64, 0.68), uSunsetFactor) * (0.62 + 0.38 * shadow * ndotl);
    col = mix(col, foamCol, clamp(foamBand * 0.78, 0.0, 0.82));

    col = applyAtmosphericFog(col, vWorldPos, uCamPos, uSunDir, uSunColor, uFogColor, uFogDensity);

    float shoreAlpha = smoothstep(0.0, 0.18, depth);
    float alpha = clamp((0.52 + absorb * 0.40 + foamBand * 0.38 + fresnel * 0.18) * (0.35 + 0.65 * shoreAlpha), 0.24, 0.95);
    fragColor = vec4(acesToneMap(col), alpha);
}
"""

        // 3B. ANIMATED 3D WATERFALL CASCADE & PLUNGE-POOL FOAM SHADER
        private const val WATERFALL_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uViewProj;
uniform float uTime;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;

void main() {
    vec3 pos = aPos;
    if (aUv.y <= 1.05) {
        float sway = sin(aUv.y * 14.0 - uTime * 9.5 + aUv.x * 8.0) * 0.10 * sin(aUv.y * 3.14159);
        pos += aNormal * sway;
    } else {
        pos.y += sin(aUv.x * 18.0 + uTime * 7.0) * 0.05;
    }
    vWorldPos = pos;
    vNormal = normalize(aNormal);
    vUv = aUv;
    gl_Position = uViewProj * vec4(pos, 1.0);
}
"""
        private const val WATERFALL_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;

uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientSky;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uTime;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

float wnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
""" + COMMON_PBR_LIB + """
void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    float ndotl = max(dot(N, L), 0.0);

    vec3 deepWater = vec3(0.12, 0.52, 0.54);
    vec3 foamWhite = vec3(0.92, 0.97, 0.99);
    vec3 col;
    float alpha;

    if (vUv.y > 1.05) {
        float rNorm = clamp((vUv.y - 1.25) / 0.60, 0.0, 1.0);
        float swirl = wnoise(vec2(vUv.x * 16.0, rNorm * 5.0 - uTime * 2.2));
        float swirl2 = wnoise(vec2(vUv.x * 28.0 + uTime * 0.8, rNorm * 9.0 - uTime * 3.4));
        float foam = smoothstep(0.18, 0.72, (1.0 - rNorm) * 0.85 + swirl * 0.45 + swirl2 * 0.25);
        col = mix(deepWater, foamWhite, foam) * (uAmbientSky * 0.75 + uSunColor * (0.45 + 0.75 * ndotl));
        alpha = (1.0 - smoothstep(0.55, 1.0, rNorm)) * clamp(0.45 + foam * 0.55, 0.0, 0.92);
    } else {
        vec2 uv1 = vec2(vUv.x * 10.5, vUv.y * 4.5 - uTime * 2.65);
        vec2 uv2 = vec2(vUv.x * 22.0 + 3.1, vUv.y * 8.5 - uTime * 4.10);
        float s1 = wnoise(uv1);
        float s2 = wnoise(uv2);
        float streaks = smoothstep(0.32, 0.78, s1 * 0.58 + s2 * 0.42);

        float crestFoam = 1.0 - smoothstep(0.0, 0.16, vUv.y);
        float baseFoam  = smoothstep(0.76, 1.0, vUv.y);
        float edgeFade  = smoothstep(0.0, 0.14, vUv.x) * smoothstep(1.0, 0.86, vUv.x);
        float foamAmt   = clamp(streaks * 0.78 + crestFoam * 0.65 + baseFoam * 0.85, 0.0, 1.0);

        float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
        vec3 litBase = mix(deepWater, foamWhite, foamAmt);
        vec3 sunBounce = uSunColor * (0.55 + 0.95 * ndotl + fresnel * 0.45);
        col = litBase * (uAmbientSky * 0.78 + sunBounce);
        alpha = edgeFade * clamp(0.58 + foamAmt * 0.36 + fresnel * 0.18, 0.0, 0.95);
    }

    col = applyAtmosphericFog(col, vWorldPos, uCamPos, uSunDir, uSunColor, uFogColor, uFogDensity);
    fragColor = vec4(acesToneMap(col), alpha);
}
"""

        // 4. STYLIZED INSTANCED FOREST, GOLDEN LARCH & WAVING GOLDEN/ORANGE GRASS SHADER
        private const val INSTANCED_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec4 aInstPosScale; // xyz = pos, w = scale
layout(location = 4) in vec2 aInstYawVar;   // x = yaw, y = organic variant (0..1)

uniform mat4 uViewProj;
uniform mat4 uLightViewProj;
uniform vec3 uCamPos;
uniform float uTime;
uniform float uWindStrength;
uniform float uSunsetFactor;
uniform float uFoliageMode; // 0=rock/wood, 1=pine/golden larch, 2=golden/orange grass, 3=birch/bush/fern/reed
uniform float uSwayFactor;
uniform float uAutumnShift;
uniform float uFadeStart;
uniform float uFadeEnd;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vColor;
out vec4 vLightSpacePos;
out float vHeightLocal;
out float vTipRim;

void main() {
    float yaw = aInstYawVar.x;
    float c = cos(yaw);
    float s = sin(yaw);

    float camDist = length(aInstPosScale.xz - uCamPos.xz);
    float distFade = 1.0 - smoothstep(uFadeStart, uFadeEnd, camDist);

    // Organic height & silhouette diversity across trees and grass clusters
    float v = aInstYawVar.y;
    float heightStretch = (uFoliageMode > 0.5 && uFoliageMode < 1.5) ? (0.86 + v * 0.34) : 1.0;
    vec3 scaled = vec3(aPos.x, aPos.y * heightStretch, aPos.z) * (aInstPosScale.w * distFade);

    // Fluid directional wind waves rippling across golden meadows & swaying pine crowns
    float swayHeight = max(0.0, scaled.y);
    float wavePhase = (uFoliageMode > 1.5 && uFoliageMode < 2.5)
        ? (uTime * (2.1 + uWindStrength * 2.4) + aInstPosScale.x * 0.14 + aInstPosScale.z * 0.11)
        : (uTime * (1.5 + uWindStrength * 2.0) + aInstPosScale.x * 0.22 + aInstPosScale.z * 0.22);
    float gust = sin(wavePhase) + 0.42 * cos(wavePhase * 1.85 + v * 6.28);
    float swayPow = (uFoliageMode > 1.5 && uFoliageMode < 2.5) ? (swayHeight * swayHeight * 0.18 + swayHeight * 0.08) : (swayHeight * 0.044);
    float sway = gust * swayPow * (0.34 + uWindStrength) * uSwayFactor;
    scaled.x += sway;
    scaled.z += sway * 0.52;

    vec3 rotPos = vec3(scaled.x * c - scaled.z * s, scaled.y, scaled.x * s + scaled.z * c);
    vec3 rotN = vec3(aNormal.x * c - aNormal.z * s, aNormal.y, aNormal.x * s + aNormal.z * c);

    vec3 worldPos = aInstPosScale.xyz + rotPos;
    vWorldPos = worldPos;
    vNormal = normalize(rotN);

    vec3 col = aColor * vec3(0.88 + v * 0.24, 0.90 + v * 0.20, 0.86 + v * 0.22);
    vTipRim = 0.0;

    if (uFoliageMode > 0.5 && uFoliageMode < 1.5) {
        // MODE 1: STYLIZED ALPINE SPRUCE + LUMINOUS GOLDEN LARCH SPIRES!
        vHeightLocal = clamp(aPos.y / 11.2, 0.0, 1.0);
        bool isFoliage = aColor.g >= aColor.r * 1.12;
        if (isFoliage) {
            // ~24% of trees are glowing golden autumn larch spires standing out dramatically!
            bool isGoldenLarch = v > 0.76;
            float tierGrad = 0.72 + vHeightLocal * 0.52;
            if (isGoldenLarch) {
                vec3 larchDay = mix(vec3(0.76, 0.46, 0.03), vec3(0.98, 0.72, 0.06), vHeightLocal);
                vec3 larchSun = mix(vec3(0.42, 0.14, 0.05), vec3(0.92, 0.36, 0.09), vHeightLocal);
                col = mix(larchDay, larchSun, uSunsetFactor) * (0.90 + (v - 0.76) * 0.80);
                vTipRim = 0.55;
            } else {
                // Rich painterly spruce-emerald in Sunny Day -> Deep indigo-teal silhouettes in Sunset
                vec3 pineDarkDay = vec3(0.038, 0.175, 0.125);
                vec3 pineRichDay = vec3(0.085, 0.285, 0.175);
                vec3 pineDay = mix(pineDarkDay, pineRichDay, clamp(v * 1.32, 0.0, 1.0)) * tierGrad;

                vec3 pineDarkSun = vec3(0.018, 0.072, 0.115);
                vec3 pineRichSun = vec3(0.042, 0.135, 0.165);
                vec3 pineSun = mix(pineDarkSun, pineRichSun, clamp(v * 1.32, 0.0, 1.0)) * tierGrad;

                col = mix(pineDay, pineSun, uSunsetFactor);
                vTipRim = 0.25 * vHeightLocal;
            }
        }
    } else if (uFoliageMode > 1.5 && uFoliageMode < 2.5) {
        // MODE 2: DENSE PAINTERLY GOLDEN-YELLOW (SUNNY) -> BURNT-ORANGE (SUNSET) GRASS!
        float gH = clamp(aPos.y / 0.88, 0.0, 1.0);
        vHeightLocal = gH;
        vTipRim = gH * gH;

        // Sunny Day: Luminous marigold/golden-yellow grass with occasional dark-green meadow pockets
        vec3 dayRoot = vec3(0.36, 0.20, 0.035);
        vec3 dayMid  = vec3(0.84, 0.53, 0.065);
        vec3 dayTip  = vec3(0.98, 0.74, 0.140);
        vec3 goldDay = mix(mix(dayRoot, dayMid, smoothstep(0.0, 0.55, gH)), dayTip, smoothstep(0.45, 1.0, gH));
        // Subtle natural variation: ~18% lush deep-green grass tufts woven into shaded hollows
        vec3 greenDay = mix(vec3(0.06, 0.16, 0.07), vec3(0.18, 0.34, 0.11), gH);
        float greenPatch = 1.0 - smoothstep(0.10, 0.22, v);
        vec3 colDay = mix(goldDay, greenDay, greenPatch * 0.78) * (0.86 + v * 0.28);

        // Sunset: Deep plum-copper root shadow -> Vibrant burnt-orange blades -> Glowing amber sunset tips!
        vec3 sunRoot = vec3(0.11, 0.045, 0.068);
        vec3 sunMid  = vec3(0.68, 0.21, 0.042);
        vec3 sunTip  = vec3(0.98, 0.44, 0.105);
        vec3 colSun  = mix(mix(sunRoot, sunMid, smoothstep(0.0, 0.55, gH)), sunTip, smoothstep(0.45, 1.0, gH)) * (0.84 + v * 0.32);

        col = mix(colDay, colSun, uSunsetFactor);
    } else if (uFoliageMode > 2.5) {
        // MODE 3: GOLDEN BIRCHES, WOODLAND SHRUBS, FERNS & LAKESIDE REEDS
        vHeightLocal = clamp(aPos.y / 5.5, 0.0, 1.0);
        if (uAutumnShift > 0.5 && aColor.g > aColor.r * 1.05) {
            vec3 goldDay = vec3(0.84, 0.58, 0.06);
            vec3 goldSun = vec3(0.82, 0.32, 0.08);
            col = mix(col, mix(goldDay, goldSun, uSunsetFactor), smoothstep(0.32, 0.85, v) * 0.86);
        } else if (aColor.g > aColor.r * 1.05) {
            // Harmonize bushes/ferns/reeds into sunset warmth
            vec3 duskTint = vec3(col.r * 1.15 + 0.08, col.g * 0.58, col.b * 0.72 + 0.04);
            col = mix(col, duskTint, uSunsetFactor * 0.75);
        }
        vTipRim = 0.25;
    } else {
        // MODE 0: ROCKS, FALLEN LOGS & WOODEN FENCE POSTS
        vHeightLocal = clamp(aPos.y / 3.0, 0.0, 1.0);
        vec3 duskRock = col * vec3(0.75, 0.58, 0.78);
        col = mix(col, duskRock, uSunsetFactor * 0.60);
    }

    vColor = col;
    vLightSpacePos = uLightViewProj * vec4(worldPos, 1.0);
    gl_Position = uViewProj * vec4(worldPos, 1.0);
}
"""
        private const val INSTANCED_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vColor;
in vec4 vLightSpacePos;
in float vHeightLocal;
in float vTipRim;

uniform sampler2D uShadowMap;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientSky;
uniform vec3 uAmbientGround;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform float uSunsetFactor;
uniform float uShadowStrength;
uniform float uShadowUvScale;
uniform float uShadowTapMode;
uniform float uSubsurface;

out vec4 fragColor;
""" + COMMON_PBR_LIB + """
void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    // Painterly wrapped diffuse shading gives stylized trees & dense grass smooth sculptural softness
    float rawNdotL = max(dot(N, L), 0.0);
    float wrapNdotL = clamp((dot(N, L) + 0.42) / 1.42, 0.0, 1.0);
    float shadow = calcSoftShadow(uShadowMap, vLightSpacePos, rawNdotL, uShadowStrength * 0.80, uShadowUvScale, uShadowTapMode);

    // Luminous subsurface rim-backlighting glowing through golden grass blades & larch needles!
    float backLit = pow(clamp(dot(-L, V), 0.0, 1.0), 2.5) * uSubsurface;
    float fresnelRim = pow(1.0 - abs(dot(N, V)), 2.4) * vTipRim * (0.45 + 0.85 * uSunsetFactor);
    vec3 sssGlow = vColor * uSunColor * (backLit * 0.58 + fresnelRim * 0.72) * (0.35 + 0.65 * shadow);

    // Grounded vertical ambient occlusion (soft shaded base -> bright sunlit crown/tips)
    float verticalAo = mix(0.66, 1.16, vHeightLocal);
    vec3 hemi = mix(uAmbientGround * 0.92, uAmbientSky * 1.18, N.y * 0.5 + 0.5) * verticalAo;

    vec3 col = vColor * (hemi + uSunColor * wrapNdotL * 1.38 * shadow) + sssGlow;

    col = applyAtmosphericFog(col, vWorldPos, uCamPos, uSunDir, uSunColor, uFogColor, uFogDensity);
    fragColor = vec4(acesToneMap(col), 1.0);
}
"""

        // 5. STYLIZED SATIN-PAINTERLY PBR VEHICLE & ARCHITECTURE SHADER
        private const val SOLID_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;
layout(location = 3) in vec2 aMaterial; // x = roughness (0..1), y = material tag

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform mat4 uLightViewProj;

out vec3 vWorldPos;
out vec3 vLocalPos;
out vec3 vNormal;
out vec3 vColor;
out vec2 vMaterial;
out vec4 vLightSpacePos;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vLocalPos = aPos;
    vNormal = normalize(mat3(uModel) * aNormal);
    vColor = aColor;
    vMaterial = aMaterial;
    vLightSpacePos = uLightViewProj * wp;
    gl_Position = uViewProj * wp;
}
"""
        private const val SOLID_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vLocalPos;
in vec3 vNormal;
in vec3 vColor;
in vec2 vMaterial;
in vec4 vLightSpacePos;

uniform sampler2D uShadowMap;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uAmbientSky;
uniform vec3 uAmbientGround;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform vec3 uPaintColor;
uniform float uHeadlightEmissive;
uniform float uBrakeEmissive;
uniform float uReverseEmissive;
uniform float uWetness;
uniform float uShadowStrength;
uniform float uShadowUvScale;
uniform float uShadowTapMode;
uniform float uMudDirtiness;

out vec4 fragColor;
""" + COMMON_PBR_LIB + """
void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    float tag = vMaterial.y;
    bool isPaint = abs(tag - 1.0) < 0.15;
    bool isGlass = abs(tag - 6.0) < 0.15;

    // Stylized satin-matte vehicle paint avoids harsh toy-plastic shine while staying crisp
    float baseRough = isPaint ? clamp(vMaterial.x + 0.14 - uWetness * 0.14, 0.22, 0.94)
                              : clamp(vMaterial.x - uWetness * 0.14, 0.08, 0.96);

    vec3 baseColor = pow(isPaint ? uPaintColor : vColor, vec3(1.55));

    // Organic off-road mud splatter along lower doors & wheel arches
    if (isPaint && uMudDirtiness > 0.04) {
        float lowMask = 1.0 - smoothstep(0.16, 0.78, vLocalPos.y);
        float sp1 = fract(sin(dot(floor(vLocalPos.xz * 14.0 + vLocalPos.y * 9.0), vec2(12.9898, 78.233))) * 43758.5453);
        float sp2 = fract(sin(dot(floor(vLocalPos.xz * 26.0 - vLocalPos.y * 12.0), vec2(39.346, 11.135))) * 24634.6345);
        float splatter = sp1 * 0.65 + sp2 * 0.35;
        float mudMix = lowMask * uMudDirtiness * smoothstep(0.28, 0.72, splatter) * 0.82;
        baseColor = mix(baseColor, vec3(0.08, 0.048, 0.028), mudMix);
        baseRough = mix(baseRough, 0.88, mudMix);
    }

    float rawNdotL = max(dot(N, L), 0.0);
    float softNdotL = clamp((dot(N, L) + 0.16) / 1.16, 0.0, 1.0);
    float shadow = calcSoftShadow(uShadowMap, vLightSpacePos, rawNdotL, uShadowStrength, uShadowUvScale, uShadowTapMode);

    vec3 F0 = isPaint ? mix(vec3(0.045), baseColor * 0.24, 0.20) : (isGlass ? vec3(0.16) : vec3(0.04));
    vec3 specBrdf = evalPbrSpecular(N, V, L, F0, baseRough);

    // Painterly sky/horizon reflections + crisp sunlit rim highlight
    vec3 R = reflect(-V, N);
    vec3 envRefl = mix(uAmbientGround * 0.85, mix(uFogColor, uAmbientSky * 1.35, clamp(R.y, 0.0, 1.0)), clamp(R.y * 0.5 + 0.5, 0.0, 1.0));
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.4);
    float reflBoost = isGlass ? 0.90 : (isPaint ? 0.42 : (1.0 - baseRough) * 0.28);

    vec3 hemi = mix(uAmbientGround * 0.92, uAmbientSky * 1.18, N.y * 0.5 + 0.5);
    vec3 col = baseColor * (hemi + uSunColor * softNdotL * 1.52 * shadow)
             + specBrdf * uSunColor * 1.35 * rawNdotL * shadow
             + envRefl * fresnel * reflBoost;

    // Emissive lamps & warm expedition lanterns
    if (abs(tag - 2.0) < 0.15) {
        col += vec3(1.4, 1.28, 0.96) * (0.45 + uHeadlightEmissive * 2.4);
    } else if (abs(tag - 3.0) < 0.15) {
        col += vec3(1.5, 0.14, 0.08) * (0.32 + uBrakeEmissive * 2.2);
    } else if (abs(tag - 4.0) < 0.15) {
        col += vec3(1.3, 1.35, 1.45) * (0.14 + uReverseEmissive * 2.1);
    } else if (abs(tag - 5.0) < 0.15) {
        col = vColor * 2.25;
    }

    col = applyAtmosphericFog(col, vWorldPos, uCamPos, uSunDir, uSunColor, uFogColor, uFogDensity);
    fragColor = vec4(acesToneMap(col), 1.0);
}
"""

        // 6. BILLBOARD PARTICLE & RAIN SHADER
        private const val PARTICLE_VS = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aQuadPos;
layout(location = 1) in vec4 aPosSize;
layout(location = 2) in vec4 aColor;
layout(location = 3) in float aStretch;

uniform mat4 uViewProj;
uniform vec3 uCamRight;
uniform vec3 uCamUp;

out vec2 vUv;
out vec4 vColor;
out float vStretch;

void main() {
    vec3 right = uCamRight * (aQuadPos.x * aPosSize.w * (aStretch > 0.5 ? 0.12 : 1.0));
    vec3 up = (aStretch > 0.5 ? vec3(0.08, 1.0, 0.04) : uCamUp) * (aQuadPos.y * aPosSize.w * (aStretch > 0.5 ? 4.0 : 1.0));
    vec3 worldPos = aPosSize.xyz + right + up;
    vUv = aQuadPos + vec2(0.5);
    vColor = aColor;
    vStretch = aStretch;
    gl_Position = uViewProj * vec4(worldPos, 1.0);
}
"""
        private const val PARTICLE_FS = """#version 300 es
precision highp float;
in vec2 vUv;
in vec4 vColor;
in float vStretch;
out vec4 fragColor;

void main() {
    float alpha = vColor.a;
    if (vStretch < 0.5) {
        float d = length(vUv - vec2(0.5)) * 2.0;
        if (d > 1.0) discard;
        alpha *= pow(1.0 - d * d, 1.35);
    } else {
        float xDist = abs(vUv.x - 0.5) * 2.0;
        float yFade = 1.0 - abs(vUv.y - 0.5) * 2.0;
        alpha *= (1.0 - xDist) * yFade;
    }
    if (alpha < 0.02) discard;
    fragColor = vec4(vColor.rgb, alpha);
}
"""
    }
}
