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
}
