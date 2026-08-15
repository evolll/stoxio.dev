package com.lamprism.stoxio.agent.credit

import com.lamprism.stoxio.agent.config.AiCreditPolicyConfigKeys
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigSource
import java.time.Instant
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Stores the bounded commercial strategy in the standard configuration store.
 *
 * @author RollW
 */
@Service
class AiCreditStrategyCatalogImpl(
    private val configProvider: ConfigProvider,
    private val objectMapper: ObjectMapper,
    private val validator: AiCreditStrategyValidator,
) : AiCreditStrategyCatalog {

    override fun current(): AiCreditStrategy = parse(
        configProvider[AiCreditPolicyConfigKeys.STRATEGY_JSON, DEFAULT_STRATEGY_JSON],
    )

    override fun enabledOffers(at: Instant): List<AiCreditOffer> {
        val strategy = current()
        if (!strategy.enabled) {
            return emptyList()
        }
        return strategy.offers
            .filter { it.enabled }
            .sortedWith(compareBy<AiCreditOffer> { it.displayOrder }.thenBy { it.resourceId })
    }

    override fun replace(strategy: AiCreditStrategy): AiCreditStrategy {
        validator.validate(strategy)
        val payload = objectMapper.writeValueAsString(strategy)
        check(configProvider.set(AiCreditPolicyConfigKeys.STRATEGY_JSON, payload) != ConfigSource.NONE) {
            "AI credit strategy cannot be stored by the configured provider."
        }
        return current()
    }

    private fun parse(payload: String): AiCreditStrategy = try {
        objectMapper.readValue(payload, AiCreditStrategy::class.java).also(validator::validate)
    } catch (cause: RuntimeException) {
        throw IllegalStateException("AI credit strategy configuration is invalid.", cause)
    }

    companion object {
        private const val DEFAULT_STRATEGY_JSON =
            "{\"schemaVersion\":1,\"enabled\":false,\"offers\":[],\"promotions\":[]}"
    }
}
