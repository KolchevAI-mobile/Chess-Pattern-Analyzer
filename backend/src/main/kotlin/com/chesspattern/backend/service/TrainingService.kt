package com.chesspattern.backend.service

import com.chesspattern.backend.domain.TrainingAttemptEntity
import com.chesspattern.backend.domain.TrainingTaskEntity
import com.chesspattern.backend.ml.MlAnalyzerClient
import com.chesspattern.backend.repository.GameRepository
import com.chesspattern.backend.repository.TrainingAttemptRepository
import com.chesspattern.backend.repository.TrainingTaskRepository
import com.chesspattern.backend.repository.UserRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt

data class TaskView(
    val id: UUID,
    val fen: String,
    val phase: String,
    val severity: String,
    val cpLoss: Int,
    val ply: Int,
    val promptPly: Int,
)

data class GeneratedTasks(
    val created: Int,
    val skippedExisting: Int,
    val totalTasks: Long,
    val note: String?,
)

data class AnswerOutcome(
    val correct: Boolean,
    val correctMoveSan: String,
    val correctMoveUci: String,
    val dueAt: Instant,
    val intervalDays: Int,
    val reps: Int,
)

data class TrainingStats(
    val totalTasks: Long,
    val dueNow: Long,
    val attempts: Long,
    val correctAnswers: Long,
    val accuracy: Double,
)

/**
 * Тренировки: задачи из собственных ошибок + минимальный SRS.
 *
 * Правильный ответ отодвигает задачу по интервалам (1 → 3 → 7 … дней), ошибка
 * возвращает её через 10 минут и снижает ease. Этого достаточно, чтобы цикл
 * «диагноз → тренировка → проверка» работал без внешней библиотеки SRS.
 */
@Service
class TrainingService(
    private val users: UserRepository,
    private val games: GameRepository,
    private val tasks: TrainingTaskRepository,
    private val attempts: TrainingAttemptRepository,
    private val ml: MlAnalyzerClient,
) {

    @Transactional
    fun generate(player: String, count: Int): GeneratedTasks {
        val user = users.findByLichessNick(player.trim())
            ?: throw ImportException("Игрок «$player» не найден — сначала импортируйте партии")

        val userGames = games.findAllByUserIdOrderByPlayedAtDesc(user.id, PageRequest.of(0, 50))
        if (userGames.isEmpty()) {
            throw ImportException("Нет сохранённых партий: сначала импортируйте их из Lichess")
        }

        val pgn = userGames.joinToString("\n\n") { it.pgn }
        val generated = ml.generateTasks(pgn, player.trim(), count)
        val byExternalId = userGames.associateBy { it.externalId }

        var created = 0
        var skipped = 0
        for (task in generated.tasks) {
            val game = byExternalId[task.gameId] ?: continue
            if (tasks.findByUserIdAndGameIdAndPly(user.id, game.id, task.ply) != null) {
                skipped++
                continue
            }
            tasks.save(
                TrainingTaskEntity(
                    userId = user.id,
                    gameId = game.id,
                    ply = task.ply,
                    fen = task.fen,
                    bestMoveUci = task.bestMoveUci,
                    bestMoveSan = task.bestMoveSan,
                    phase = task.phase,
                    severity = task.severity,
                    cpLoss = task.cpLoss,
                ),
            )
            created++
        }

        return GeneratedTasks(
            created = created,
            skippedExisting = skipped,
            totalTasks = tasks.countByUserId(user.id),
            note = generated.note,
        )
    }

    @Transactional(readOnly = true)
    fun next(player: String): TaskView? {
        val user = users.findByLichessNick(player.trim()) ?: return null
        val due = tasks.findByUserIdAndDueAtLessThanEqualOrderByDueAtAsc(
            userId = user.id,
            now = Instant.now(),
            pageable = PageRequest.of(0, 1),
        ).firstOrNull() ?: return null

        return TaskView(
            id = due.id,
            fen = due.fen,
            phase = due.phase,
            severity = due.severity,
            cpLoss = due.cpLoss,
            ply = due.ply,
            promptPly = due.ply - 1,
        )
    }

    @Transactional
    fun answer(player: String, taskId: UUID, move: String, durationMs: Int?): AnswerOutcome {
        val user = users.findByLichessNick(player.trim())
            ?: throw ImportException("Игрок «$player» не найден")
        val task = tasks.findById(taskId).orElse(null)
            ?: throw ImportException("Задача не найдена")
        if (task.userId != user.id) {
            throw ImportException("Задача принадлежит другому игроку")
        }

        val answer = normalize(move)
        val correct = answer == normalize(task.bestMoveSan) || answer == normalize(task.bestMoveUci)
        val now = Instant.now()

        if (correct) {
            task.reps += 1
            task.intervalDays = when (task.reps) {
                1 -> 1
                2 -> 3
                else -> (task.intervalDays * task.ease).roundToInt().coerceIn(1, 180)
            }
            task.ease = (task.ease + 0.1).coerceAtMost(2.8)
            task.dueAt = now.plus(task.intervalDays.toLong(), ChronoUnit.DAYS)
        } else {
            task.lapses += 1
            task.reps = 0
            task.intervalDays = 0
            task.ease = (task.ease - 0.2).coerceAtLeast(1.3)
            task.dueAt = now.plus(10, ChronoUnit.MINUTES)
        }
        tasks.save(task)

        attempts.save(
            TrainingAttemptEntity(
                taskId = task.id,
                userId = user.id,
                answeredMove = move.trim().ifEmpty { null },
                correct = correct,
                durationMs = durationMs,
            ),
        )

        return AnswerOutcome(
            correct = correct,
            correctMoveSan = task.bestMoveSan,
            correctMoveUci = task.bestMoveUci,
            dueAt = task.dueAt,
            intervalDays = task.intervalDays,
            reps = task.reps,
        )
    }

    @Transactional(readOnly = true)
    fun stats(player: String): TrainingStats {
        val user = users.findByLichessNick(player.trim())
            ?: return TrainingStats(0, 0, 0, 0, 0.0)
        val total = tasks.countByUserId(user.id)
        val attemptsCount = attempts.countByUserId(user.id)
        val correct = attempts.countByUserIdAndCorrect(user.id, true)

        return TrainingStats(
            totalTasks = total,
            dueNow = tasks.countByUserIdAndDueAtLessThanEqual(user.id, Instant.now()),
            attempts = attemptsCount,
            correctAnswers = correct,
            accuracy = if (attemptsCount == 0L) 0.0 else correct.toDouble() / attemptsCount,
        )
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().removeSuffix("+").removeSuffix("#").removeSuffix("!")
}
