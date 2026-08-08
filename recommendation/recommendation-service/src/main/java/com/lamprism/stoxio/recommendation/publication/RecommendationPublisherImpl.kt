package com.lamprism.stoxio.recommendation.publication

import com.lamprism.stoxio.common.data.ResourceIdGenerator
import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityGuard
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityStatus
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionEntity
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionRepository
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionResourceKind
import com.lamprism.stoxio.recommendation.persistence.RecommendationStateEntity
import com.lamprism.stoxio.recommendation.persistence.RecommendationStateRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Publishes current state and immutable edition evidence in one database transaction.
 *
 * @author RollW
 */
@Component
class RecommendationPublisherImpl(
    private val stateRepository: RecommendationStateRepository,
    private val editionRepository: RecommendationEditionRepository,
    private val publicationLock: RecommendationPublicationLock,
    private val snapshotHasher: RecommendationSnapshotHasher,
    private val resourceIdGenerator: ResourceIdGenerator,
    private val capacityGuard: RecommendationCapacityGuard,
) : RecommendationPublisher {

    private val publicationPolicy = RecommendationPublicationPolicy()

    @Transactional
    override fun publish(request: RecommendationPublicationRequest): RecommendationPublicationResult {
        if (capacityGuard.snapshot().status == RecommendationCapacityStatus.CRITICAL) {
            return RecommendationPublicationResult(
                status = RecommendationPublicationStatus.CAPACITY_BLOCKED,
                generation = request.generation,
            )
        }
        publicationLock.acquire(request.instrumentType)
        val snapshot = snapshotHasher.seal(request.editionSnapshot)
        val existingEdition = editionRepository.findExact(
            request.instrumentType,
            request.dataDate,
            request.modelVersion,
        )
        val currentState = stateRepository.findByInstrumentType(request.instrumentType)
        val status = publicationPolicy.decide(
            existingEdition?.snapshotPayload?.contentHash,
            currentState?.generation,
            request.generation,
            snapshot.contentHash,
        )
        if (status == RecommendationPublicationStatus.REPLAYED && currentState == null) {
            error("A published recommendation edition must have a current or newer state.")
        }
        if (status == RecommendationPublicationStatus.REPLAYED &&
            currentState != null &&
            currentState.dataDate.isBefore(requireNotNull(existingEdition).dataDate)
        ) {
            error("Current recommendation state cannot predate an existing edition.")
        }
        if (status != RecommendationPublicationStatus.PUBLISHED) {
            return RecommendationPublicationResult(
                status = status,
                generation = request.generation,
                editionResourceId = existingEdition?.resourceId,
            )
        }

        val edition = createEdition(request, snapshot)
        updateState(currentState, request)
        editionRepository.save(edition)
        return RecommendationPublicationResult(
            status = RecommendationPublicationStatus.PUBLISHED,
            generation = request.generation,
            editionResourceId = edition.resourceId,
        )
    }

    private fun createEdition(
        request: RecommendationPublicationRequest,
        snapshot: RecommendationEditionSnapshotPayload,
    ): RecommendationEditionEntity = RecommendationEditionEntity().apply {
        resourceId = resourceIdGenerator.nextId(RecommendationEditionResourceKind)
        instrumentType = request.instrumentType
        dataDate = request.dataDate
        modelVersion = request.modelVersion
        snapshotPayload = snapshot
        evaluationPayload = RecommendationEvaluationPayload()
    }

    private fun updateState(
        currentState: RecommendationStateEntity?,
        request: RecommendationPublicationRequest,
    ) {
        val state = currentState ?: RecommendationStateEntity()
        state.instrumentType = request.instrumentType
        state.generation = request.generation
        state.dataDate = request.dataDate
        state.modelVersion = request.modelVersion
        state.payload = request.statePayload
        stateRepository.save(state)
    }
}
