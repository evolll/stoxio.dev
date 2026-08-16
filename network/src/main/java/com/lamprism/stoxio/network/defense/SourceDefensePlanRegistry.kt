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
class SourceDefensePlanRegistry(
    routes: List<SourceDefensePlan>,
    defaultSteps: List<DefenseStep>,
) {

    private val orderedRoutes = routes.sortedByDescending { route -> route.specificity() }
    private val universalRoute = SourceDefensePlan.universal(
        defaultSteps.sortedBy { step -> step.order() },
    )

    fun find(host: String): SourceDefensePlan =
        orderedRoutes.firstOrNull { route -> route.matches(host) } ?: universalRoute
}
