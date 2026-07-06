package com.lamprism.stoxio.portfolio.holding.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.Lock;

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
}
