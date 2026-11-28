package com.chesspattern.backend.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Попытка решения задачи: что ответил игрок и сколько думал. */
@Entity
@Table(name = "training_attempts")
class TrainingAttemptEntity(
    @Id
    var id: UUID = UUID.randomUUID(),

    @Column(name = "task_id", nullable = false)
    var taskId: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false)
    var userId: UUID = UUID.randomUUID(),

    @Column(name = "answered_move")
    var answeredMove: String? = null,

    @Column(nullable = false)
    var correct: Boolean = false,

    @Column(name = "duration_ms")
    var durationMs: Int? = null,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
)
