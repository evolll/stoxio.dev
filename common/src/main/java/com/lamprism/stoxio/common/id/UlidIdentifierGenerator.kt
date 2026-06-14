package com.lamprism.stoxio.common.id

import com.github.f4b6a3.ulid.UlidCreator
import org.springframework.stereotype.Component

/**
 * ULID-based identifier generator. ULIDs are time-sortable, 26-character Crockford Base32 strings
 * that serve as globally unique primary keys.
 *
 * @author RollW
 */
@Component
class UlidIdentifierGenerator : IdentifierGenerator {

    override fun nextId(): String = UlidCreator.getUlid().toString()
}
