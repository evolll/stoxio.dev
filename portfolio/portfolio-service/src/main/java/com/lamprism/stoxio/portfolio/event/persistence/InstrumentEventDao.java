package com.lamprism.stoxio.portfolio.event.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

/**
 * @author RollW
 */
@Dao
public interface InstrumentEventDao extends CommonDao<InstrumentEventEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<InstrumentEventEntity> findFirstByResourceId(String resourceId);
}
