package com.chesspattern.backend.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * Задача «найди лучший ход» из позиции перед собственным промахом.
 * Поля `dueAt/intervalDays/ease/reps/lapses` — состояние интервального повторения.
 */
@Entity
@Table(name = "training_tasks")
class TrainingTaskEntity(
    @Id
    var id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false)
    var userId: UUID = UUID.randomUUID(),

    @Column(name = "game_id", nullable = false)
    var gameId: UUID = UUID.randomUUID(),

    @Column(nullable = false)
    var ply: Int = 0,

    @Column(nullable = false)
    var fen: String = "",

    @Column(name = "best_move_uci", nullable = false)
    var bestMoveUci: String = "",

    @Column(name = "best_move_san", nullable = false)
    var bestMoveSan: String = "",

    @Column(nullable = false)
    var phase: String = "",

    @Column(nullable = false)
    var severity: String = "",

    @Column(name = "cp_loss", nullable = false)
    var cpLoss: Int = 0,

    @Column(name = "due_at", nullable = false)
    var dueAt: Instant = Instant.now(),

    @Column(name = "interval_days", nullable = false)
    var intervalDays: Int = 0,

    @Column(nullable = false)
    var ease: Double = 2.5,

    @Column(nullable = false)
    var reps: Int = 0,

    @Column(nullable = false)
    var lapses: Int = 0,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),
)
