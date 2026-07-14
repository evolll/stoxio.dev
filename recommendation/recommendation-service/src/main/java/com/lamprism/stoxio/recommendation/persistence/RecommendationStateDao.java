package com.lamprism.stoxio.recommendation.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import com.lamprism.stoxio.market.InstrumentType;
import java.util.Optional;

/**
 * @author RollW
 */
@Dao
public interface RecommendationStateDao extends CommonDao<RecommendationStateEntity, Long> {

    Optional<RecommendationStateEntity> findByInstrumentType(InstrumentType instrumentType);
}
