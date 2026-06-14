package com.lamprism.stoxio.server.web.controller.system

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.web.controller.CommonApi
import com.lamprism.stoxio.server.web.controller.system.model.HealthView
import org.springframework.web.bind.annotation.GetMapping

/**
 * Liveness endpoint open to all callers. Part of the common surface so load balancers and probes
 * can reach it without authentication.
 *
 * @author RollW
 */
@CommonApi
class HealthController {

    /**
     * Reports that the application is up.
     */
    @GetMapping("/health")
    fun health(): HttpResponse<HealthView> =
        HttpResponse.success(HealthView(status = "UP", app = "stoxio"))
}
