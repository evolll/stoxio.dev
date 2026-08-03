package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.board.mapping.BoardProviderCodeLookup
import org.springframework.stereotype.Component

/**
 * Access to provider board-code mappings.
 *
 * @author RollW
 */
@Component
class BoardMappingRepository(
    boardMappingDao: BoardMappingDao,
) : CommonRepository<BoardMappingEntity, Long>(boardMappingDao), BoardProviderCodeLookup {

    fun findByProviderAndCode(provider: String, code: String): BoardMappingEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardMappingEntity_.provider), provider),
                    cb.equal(root.get(BoardMappingEntity_.code), code),
                )
            },
        ).firstOrNull()

    fun findByProvidersAndCodes(providers: Collection<String>, codes: Collection<String>): List<BoardMappingEntity> {
        val providerValues = providers.distinct()
        val codeValues = codes.distinct()
        if (providerValues.isEmpty() || codeValues.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, cb ->
            cb.and(
                root.get<String>(BoardMappingEntity_.provider).`in`(providerValues),
                root.get<String>(BoardMappingEntity_.code).`in`(codeValues),
            )
        }
    }

    fun codesOf(boardResourceId: String, provider: String): List<String> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardMappingEntity_.boardResourceId), boardResourceId),
                    cb.equal(root.get(BoardMappingEntity_.provider), provider),
                )
            },
        ).map { mapping -> mapping.code }

    override fun findCode(boardId: String, provider: String): String? =
        codesOf(boardId, provider).firstOrNull()
}
