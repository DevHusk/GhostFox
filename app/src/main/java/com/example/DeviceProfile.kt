package com.example

import org.json.JSONObject
import kotlin.random.Random

/**
 * Represents a realistic Snapdragon/Adreno Android flagship profile running Firefox for Android.
 *
 * IMPORTANT:
 * - All User-Agent strings strictly match Firefox for Android (Gecko 140) so HTTP headers
 *   remain aligned with GeckoView's TLS fingerprint.
 * - All devices share Snapdragon/Adreno GPU architectures to avoid WebGL renderer mismatches.
 * - navigator.deviceMemory is intentionally omitted because Gecko/Firefox does not support it.
 */
data class DeviceProfile(
    val name: String,
    val userAgent: String,
    val hardwareConcurrency: Int,
    val canvasNoiseSeed: Int
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("name", name)
        put("userAgent", userAgent)
        put("hardwareConcurrency", hardwareConcurrency)
        put("canvasNoiseSeed", canvasNoiseSeed)
    }

    companion object {
        private const val GECKO_MAJOR = "140.0"

        private data class DeviceTemplate(
            val name: String,
            val androidVersion: String,
            val hardwareConcurrency: Int
        )

        private val PROFILE_POOL: List<DeviceTemplate> = listOf(
            DeviceTemplate(
                name = "OnePlus 12R",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "OnePlus 12",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "Samsung S23",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "Samsung S24",
                androidVersion = "15",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "Nothing Phone 2",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "Xiaomi 14",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "iQOO 12",
                androidVersion = "14",
                hardwareConcurrency = 8
            ),
            DeviceTemplate(
                name = "Motorola Edge 50 Pro",
                androidVersion = "14",
                hardwareConcurrency = 8
            )
        )

        /**
         * Generates a new random [DeviceProfile] with a fresh per-session canvas noise seed (1..5).
         * Avoids repeating [excludeName] consecutively when rotating identities.
         */
        fun generate(excludeName: String? = null): DeviceProfile {
            val candidates = if (excludeName != null && PROFILE_POOL.size > 1) {
                PROFILE_POOL.filter { it.name != excludeName }
            } else {
                PROFILE_POOL
            }
            val selected = candidates[Random.nextInt(candidates.size)]
            val seed = Random.nextInt(from = 1, until = 6) // 1..5 inclusive
            val userAgent =
                "Mozilla/5.0 (Android ${selected.androidVersion}; Mobile; rv:$GECKO_MAJOR) Gecko/$GECKO_MAJOR Firefox/$GECKO_MAJOR"

            return DeviceProfile(
                name = selected.name,
                userAgent = userAgent,
                hardwareConcurrency = selected.hardwareConcurrency,
                canvasNoiseSeed = seed
            )
        }
    }
}
