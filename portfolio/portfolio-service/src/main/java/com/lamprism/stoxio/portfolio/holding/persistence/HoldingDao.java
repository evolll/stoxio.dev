package com.lamprism.stoxio.portfolio.holding.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;

/**
 * @author RollW
 */
@Dao
public interface HoldingDao extends CommonDao<HoldingEntity, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<HoldingEntity> findByUserIdAndInstrumentId(
            long userId,
            String instrumentId
    );
}
