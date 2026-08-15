package com.lamprism.stoxio.network.defense

/**
 * One strategy step inside [SourceDefenseChain].
 *
 * @author RollW
 */
interface DefenseStep {

    fun execute(context: DefenseContext): DefenseStepResult
}
