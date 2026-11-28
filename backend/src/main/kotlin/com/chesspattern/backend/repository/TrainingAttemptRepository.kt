package com.chesspattern.backend.repository

import com.chesspattern.backend.domain.TrainingAttemptEntity
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface TrainingAttemptRepository : JpaRepository<TrainingAttemptEntity, UUID> {
    fun findAllByUserIdOrderByCreatedAtDesc(userId: UUID, pageable: Pageable): List<TrainingAttemptEntity>

    fun countByUserId(userId: UUID): Long

    fun countByUserIdAndCorrect(userId: UUID, correct: Boolean): Long
}
