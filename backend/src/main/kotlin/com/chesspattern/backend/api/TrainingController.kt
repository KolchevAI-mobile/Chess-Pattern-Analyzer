package com.chesspattern.backend.api

import com.chesspattern.backend.service.AnswerOutcome
import com.chesspattern.backend.service.GeneratedTasks
import com.chesspattern.backend.service.TaskView
import com.chesspattern.backend.service.TrainingService
import com.chesspattern.backend.service.TrainingStats
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

class TrainingGenerateRequest {
    var player: String? = null
    var count: Int? = null
}

class TrainingAnswerRequest {
    var player: String? = null
    var taskId: String? = null
    var move: String? = null
    var durationMs: Int? = null
}

data class TrainingTaskResponse(
    val id: UUID,
    val fen: String,
    val phase: String,
    val severity: String,
    val cpLoss: Int,
    val ply: Int,
    val promptPly: Int,
) {
    companion object {
        fun of(view: TaskView) = TrainingTaskResponse(
            id = view.id,
            fen = view.fen,
            phase = view.phase,
            severity = view.severity,
            cpLoss = view.cpLoss,
            ply = view.ply,
            promptPly = view.promptPly,
        )
    }
}

data class TrainingAnswerResponse(
    val correct: Boolean,
    val correctMoveSan: String,
    val correctMoveUci: String,
    val dueAt: Instant,
    val intervalDays: Int,
    val reps: Int,
) {
    companion object {
        fun of(outcome: AnswerOutcome) = TrainingAnswerResponse(
            correct = outcome.correct,
            correctMoveSan = outcome.correctMoveSan,
            correctMoveUci = outcome.correctMoveUci,
            dueAt = outcome.dueAt,
            intervalDays = outcome.intervalDays,
            reps = outcome.reps,
        )
    }
}

data class TrainingStatsResponse(
    val totalTasks: Long,
    val dueNow: Long,
    val attempts: Long,
    val correctAnswers: Long,
    val accuracy: Double,
) {
    companion object {
        fun of(stats: TrainingStats) = TrainingStatsResponse(
            totalTasks = stats.totalTasks,
            dueNow = stats.dueNow,
            attempts = stats.attempts,
            correctAnswers = stats.correctAnswers,
            accuracy = stats.accuracy,
        )
    }
}

data class GeneratedTasksResponse(
    val created: Int,
    val skippedExisting: Int,
    val totalTasks: Long,
    val note: String?,
) {
    companion object {
        fun of(result: GeneratedTasks) = GeneratedTasksResponse(
            created = result.created,
            skippedExisting = result.skippedExisting,
            totalTasks = result.totalTasks,
            note = result.note,
        )
    }
}

@RestController
@RequestMapping("/api/v1/training")
class TrainingController(private val training: TrainingService) {

    /** Собирает задачи из собственных ошибок игрока (нужны импортированные и разобранные партии). */
    @PostMapping("/generate")
    fun generate(@RequestBody request: TrainingGenerateRequest): GeneratedTasksResponse =
        GeneratedTasksResponse.of(
            training.generate(
                player = request.player.orEmpty(),
                count = (request.count ?: 10).coerceIn(1, 30),
            ),
        )

    /** Ближайшая задача, которую пора повторить; 204 — если таких нет. */
    @GetMapping("/next")
    fun next(@RequestParam player: String): ResponseEntity<TrainingTaskResponse> {
        val task = training.next(player) ?: return ResponseEntity.noContent().build()
        return ResponseEntity.ok(TrainingTaskResponse.of(task))
    }

    @PostMapping("/answer")
    fun answer(@RequestBody request: TrainingAnswerRequest): TrainingAnswerResponse {
        val taskId = request.taskId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: throw com.chesspattern.backend.service.ImportException("Некорректный id задачи")
        return TrainingAnswerResponse.of(
            training.answer(
                player = request.player.orEmpty(),
                taskId = taskId,
                move = request.move.orEmpty(),
                durationMs = request.durationMs,
            ),
        )
    }

    @GetMapping("/stats")
    fun stats(@RequestParam player: String): TrainingStatsResponse =
        TrainingStatsResponse.of(training.stats(player))
}
