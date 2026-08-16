package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.profile.ChromeHeaderOrder
import org.springframework.stereotype.Component

/**
 * Applies the strict Chrome header sequence before the transport executes the request.
 *
 * @author RollW
 */
@Component
class HeaderOrderStep(
    private val chromeHeaderOrder: ChromeHeaderOrder,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        val request = context.request ?: return DefenseStepResult.CONTINUE
        context.updateRequest(request.withHeaders(chromeHeaderOrder.order(request.headers)))
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    companion object {
        private const val ORDER = 5
    }
}
