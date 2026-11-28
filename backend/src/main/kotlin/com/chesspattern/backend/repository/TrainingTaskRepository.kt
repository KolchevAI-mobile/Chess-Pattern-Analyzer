package com.chesspattern.backend.repository

import com.chesspattern.backend.domain.TrainingTaskEntity
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

interface TrainingTaskRepository : JpaRepository<TrainingTaskEntity, UUID> {
    fun findByUserIdAndGameIdAndPly(userId: UUID, gameId: UUID, ply: Int): TrainingTaskEntity?

    fun findByUserIdAndDueAtLessThanEqualOrderByDueAtAsc(
        userId: UUID,
        now: Instant,
        pageable: Pageable,
    ): List<TrainingTaskEntity>

    fun findAllByUserIdOrderByDueAtAsc(userId: UUID): List<TrainingTaskEntity>

    fun countByUserId(userId: UUID): Long

    fun countByUserIdAndDueAtLessThanEqual(userId: UUID, now: Instant): Long
}
