package com.lamprism.stoxio.market.board.collector.sws

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Maps official SWS 2021 industry index components into Stoxio's reviewed sector taxonomy.
 *
 * @author RollW
 */
@Component
@Order(15)
class SwsGlobalSectorBoardMembershipCollector(
    private val membershipIndex: SwsBoardMembershipIndex,
    private val classificationCatalog: BoardClassificationCatalog,
) : BoardMembershipCollector {

    override val provider: String get() = BoardClassificationCatalog.SWS_PROVIDER

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        val sectors = LinkedHashMap<String, RawBoardMembership>()
        for (membership in membershipIndex.membershipsOf(id)) {
            val sector = classificationCatalog.boardByAlias(SWS_2021_LEVEL1_PROVIDER, membership.code)
                ?: continue
            for (board in classificationCatalog.lineageOf(sector)) {
                sectors.putIfAbsent(
                    board.code,
                    RawBoardMembership(
                        name = board.displayName,
                        code = board.code,
                        type = board.type,
                    ),
                )
            }
        }
        return sectors.values.toList()
    }

    companion object {
        private const val SWS_2021_LEVEL1_PROVIDER = "sws-2021-level1"
    }
}
