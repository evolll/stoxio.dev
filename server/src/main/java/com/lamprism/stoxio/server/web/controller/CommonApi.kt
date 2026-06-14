package com.lamprism.stoxio.server.web.controller

import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Composed annotation for common, unauthenticated controllers such as health. Binds the controller
 * to the /api/v1/common base path and marks it as a REST controller.
 *
 * @author RollW
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@RestController
@RequestMapping("/api/v1/common")
annotation class CommonApi
