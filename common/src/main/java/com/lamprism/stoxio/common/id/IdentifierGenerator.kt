package com.lamprism.stoxio.common.id

/**
 * Produces globally unique identifiers for primary keys. The default implementation uses ULID so
 * ids are time-sortable and collision-resistant.
 *
 * @author RollW
 */
interface IdentifierGenerator {
    fun nextId(): String
}
