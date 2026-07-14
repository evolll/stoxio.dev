package com.lamprism.stoxio.recommendation.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;
import com.lamprism.stoxio.market.InstrumentType;
import java.time.LocalDate;
import java.util.Optional;

/**
 * @author RollW
 */
@Dao
public interface RecommendationEditionDao extends CommonDao<RecommendationEditionEntity, Long> {

    Optional<RecommendationEditionEntity> findByResourceId(String resourceId);

    Optional<RecommendationEditionEntity> findByInstrumentTypeAndDataDateAndModelVersion(
            InstrumentType instrumentType,
            LocalDate dataDate,
            String modelVersion
    );
}
