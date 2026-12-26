package net.thunderbird.core.featureflag.model

import kotlinx.serialization.Serializable

/**
 * Container for application-specific feature flag overrides.
 *
 * @property thunderbird the current overrides for Thunderbird for Android.
 */
@Serializable
data class FlagRegistryOverride(val thunderbird: AppVariantOverrides) {
    operator fun get(key: String): AppVariantOverrides? = when (key) {
        ::thunderbird.name -> thunderbird
        else -> null
    }
}
