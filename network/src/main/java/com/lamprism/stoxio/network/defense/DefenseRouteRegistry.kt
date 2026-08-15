package com.lamprism.stoxio.network.defense

import org.springframework.stereotype.Component

/**
 * Selects the defense route for one target host.
 *
 * Routes are matched by the most specific host pattern. When no route matches, the universal route
 * built from every registered default [DefenseStep] bean is used.
 *
 * @author RollW
 */
@Component
class DefenseRouteRegistry(
    routes: List<DefenseRoute>,
    defaultSteps: List<DefenseStep>,
) {

    private val orderedRoutes = routes.sortedByDescending { route -> route.specificity() }
    private val universalRoute = DefenseRoute.universal(defaultSteps)

    fun find(host: String): DefenseRoute =
        orderedRoutes.firstOrNull { route -> route.matches(host) } ?: universalRoute
}
