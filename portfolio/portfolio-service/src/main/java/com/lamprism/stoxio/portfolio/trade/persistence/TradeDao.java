package com.lamprism.stoxio.portfolio.trade.persistence;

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
public interface TradeDao extends CommonDao<TradeEntity, Long> {

    @Query(
            value = """
                    SELECT DISTINCT instrument_id
                    FROM trade
                    WHERE user_id = :userId
                      AND status = :status
                      AND (:afterInstrumentId IS NULL OR instrument_id > :afterInstrumentId)
                    ORDER BY instrument_id
                    """,
            nativeQuery = true
    )
    List<String> findSettledInstrumentIdsByUserAfter(
            @Param("userId") long userId,
            @Param("status") String status,
            @Param("afterInstrumentId") @Nullable String afterInstrumentId,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT DISTINCT user_id
                    FROM trade
                    WHERE instrument_id = :instrumentId
                      AND status = :status
                      AND (:afterUserId IS NULL OR user_id > :afterUserId)
                    ORDER BY user_id
                    """,
            nativeQuery = true
    )
    List<Long> findSettledUserIdsByInstrumentAfter(
            @Param("instrumentId") String instrumentId,
            @Param("status") String status,
            @Param("afterUserId") @Nullable Long afterUserId,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT DISTINCT instrument_id
                    FROM trade
                    WHERE status = :status
                      AND (:afterInstrumentId IS NULL OR instrument_id > :afterInstrumentId)
                    ORDER BY instrument_id
                    """,
            nativeQuery = true
    )
    List<String> findSettledInstrumentIdsAfter(
            @Param("status") String status,
            @Param("afterInstrumentId") @Nullable String afterInstrumentId,
            Pageable pageable
    );
}
