package com.lamprism.stoxio.portfolio.event.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * @author RollW
 */
@Dao
public interface PortfolioEventDao extends CommonDao<PortfolioEventEntity, Long> {

    @Query(
            value = """
                    SELECT DISTINCT instrument_id
                    FROM portfolio_event
                    WHERE user_id = :userId
                      AND (:afterInstrumentId IS NULL OR instrument_id > :afterInstrumentId)
                    ORDER BY instrument_id
                    """,
            nativeQuery = true
    )
    List<String> findInstrumentIdsByUserAfter(
            @Param("userId") long userId,
            @Param("afterInstrumentId") @Nullable String afterInstrumentId,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT DISTINCT instrument_id
                    FROM portfolio_event
                    WHERE :afterInstrumentId IS NULL OR instrument_id > :afterInstrumentId
                    ORDER BY instrument_id
                    """,
            nativeQuery = true
    )
    List<String> findInstrumentIdsAfter(
            @Param("afterInstrumentId") @Nullable String afterInstrumentId,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT DISTINCT user_id
                    FROM portfolio_event
                    WHERE source_instrument_event_id = :sourceInstrumentEventId
                      AND (:afterUserId IS NULL OR user_id > :afterUserId)
                    ORDER BY user_id
                    """,
            nativeQuery = true
    )
    List<Long> findUserIdsBySourceInstrumentEventAfter(
            @Param("sourceInstrumentEventId") String sourceInstrumentEventId,
            @Param("afterUserId") @Nullable Long afterUserId,
            Pageable pageable
    );
}
