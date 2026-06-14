package com.lamprism.stoxio.server.web.controller

import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Composed annotation for admin API controllers. Binds the controller to the /api/v1/admin base
 * path and marks it as a REST controller.
 *
 * @author RollW
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@RestController
@RequestMapping("/api/v1/admin")
annotation class AdminApi
