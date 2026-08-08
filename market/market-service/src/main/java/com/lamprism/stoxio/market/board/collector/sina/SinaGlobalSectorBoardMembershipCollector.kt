package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Maps reviewed Sina industry nodes into Stoxio's cross-market sector taxonomy.
 *
 * @author RollW
 */
@Component
@Order(35)
class SinaGlobalSectorBoardMembershipCollector(
    private val membershipIndex: SinaBoardMembershipIndex,
    private val classificationCatalog: BoardClassificationCatalog,
) : BoardMembershipCollector {

    override val provider: String get() = BoardClassificationCatalog.SINA_PROVIDER

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        val sectors = LinkedHashMap<String, RawBoardMembership>()
        for (membership in membershipIndex.membershipsOf(id)) {
            val sector = classificationCatalog.boardByAlias(SINA_BOARD_CODE_PROVIDER, membership.code)
                ?: classificationCatalog.boardByAlias(
                    BoardClassificationCatalog.CN_INDUSTRY_NAME_PROVIDER,
                    membership.name
                )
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
        private const val SINA_BOARD_CODE_PROVIDER = "sina-board-code"
    }
}
