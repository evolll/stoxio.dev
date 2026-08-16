package com.lamprism.stoxio.network.defense

/**
 * One strategy step inside [SourceDefenseChain].
 *
 * @author RollW
 */
interface DefenseStep {

    /**
     * Runs this step against the current [DefenseContext] and reports how the chain should proceed.
     */
    fun execute(context: DefenseContext): DefenseStepResult

    /**
     * Relative position inside a route; lower values run earlier.
     */
    fun order(): Int = DEFAULT_ORDER

    companion object {
        const val DEFAULT_ORDER = 100
    }
}
