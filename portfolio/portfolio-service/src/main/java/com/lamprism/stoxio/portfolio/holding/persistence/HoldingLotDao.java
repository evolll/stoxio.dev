package com.lamprism.stoxio.portfolio.holding.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * @author RollW
 */
@Dao
public interface HoldingLotDao extends CommonDao<HoldingLotEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<HoldingLotEntity> findByUserIdAndInstrumentIdOrderByAcquiredDateAscIdAsc(
            long userId,
            String instrumentId
    );

    @Query(
            value = """
                    SELECT COUNT(*)
                    FROM (
                        SELECT user_id, instrument_id
                        FROM holding_lot
                        WHERE quantity > 0
                        GROUP BY user_id, instrument_id
                    ) active_positions
                    """,
            nativeQuery = true
    )
    long countActivePositions();

    @Query(
            value = """
                    SELECT DISTINCT user_id
                    FROM holding_lot
                    WHERE quantity > 0
                      AND (:afterUserId IS NULL OR user_id > :afterUserId)
                    ORDER BY user_id
                    """,
            nativeQuery = true
    )
    List<Long> findActiveUserIdsAfter(
            @Param("afterUserId") @Nullable Long afterUserId,
            Pageable pageable
    );
}
