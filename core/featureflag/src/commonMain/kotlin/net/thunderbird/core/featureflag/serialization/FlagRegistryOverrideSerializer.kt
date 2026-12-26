package net.thunderbird.core.featureflag.serialization

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonIgnoreUnknownKeys
import net.thunderbird.core.featureflag.model.AppVariantOverrides
import net.thunderbird.core.featureflag.model.AppVariantOverridesRawType
import net.thunderbird.core.featureflag.model.FlagRegistryOverride

class FlagRegistryOverrideSerializer(
    private val thunderbirdFactory: AppVariantOverrides.Factory,
) : KSerializer<FlagRegistryOverride> {
    private val delegate = FlagRegistryOverrideSurrogate.serializer()
    override val descriptor: SerialDescriptor = SerialDescriptor(
        serialName = requireNotNull(FlagRegistryOverride::class.qualifiedName),
        original = delegate.descriptor,
    )

    override fun serialize(encoder: Encoder, value: FlagRegistryOverride) {
        encoder.encodeSerializableValue(
            serializer = delegate,
            value = FlagRegistryOverrideSurrogate(thunderbird = value.thunderbird),
        )
    }

    override fun deserialize(decoder: Decoder): FlagRegistryOverride {
        val surrogate = decoder.decodeSerializableValue(deserializer = delegate)
        return FlagRegistryOverride(
            thunderbird = thunderbirdFactory.create(surrogate.thunderbird),
        )
    }
}

// The downloaded catalog also has overrides for apps that don't exist here, e.g. K-9 Mail.
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonIgnoreUnknownKeys
private data class FlagRegistryOverrideSurrogate(
    val thunderbird: AppVariantOverridesRawType,
)
