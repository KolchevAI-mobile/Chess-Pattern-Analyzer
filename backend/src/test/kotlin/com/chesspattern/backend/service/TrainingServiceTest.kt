package com.chesspattern.backend.service

import com.chesspattern.backend.domain.GameEntity
import com.chesspattern.backend.domain.UserEntity
import com.chesspattern.backend.ml.MlAnalyzerClient
import com.chesspattern.backend.ml.MlTask
import com.chesspattern.backend.ml.MlTasks
import com.chesspattern.backend.repository.GameRepository
import com.chesspattern.backend.repository.TrainingAttemptRepository
import com.chesspattern.backend.repository.TrainingTaskRepository
import com.chesspattern.backend.repository.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.bean.override.mockito.MockitoBean
import java.util.UUID

/**
 * Тренировочный цикл: генерация задач, SRS-планирование, ответы и статистика.
 * ML — мок, БД настоящая. Требует `DB_TESTS=true`.
 */
@SpringBootTest(properties = ["app.jobs-enabled=false"])
@EnabledIfEnvironmentVariable(named = "DB_TESTS", matches = "true")
class TrainingServiceTest {

    @Autowired
    private lateinit var training: TrainingService

    @Autowired
    private lateinit var users: UserRepository

    @Autowired
    private lateinit var games: GameRepository

    @Autowired
    private lateinit var tasks: TrainingTaskRepository

    @Autowired
    private lateinit var attempts: TrainingAttemptRepository

    @MockitoBean
    private lateinit var ml: MlAnalyzerClient

    private fun seedGame(nick: String): GameEntity {
        val user = users.findByLichessNick(nick) ?: users.save(UserEntity(lichessNick = nick))
        return games.save(
            GameEntity(
                userId = user.id,
                source = "lichess",
                externalId = "https://lichess.org/training-${UUID.randomUUID()}",
                pgn = "1. e4 e5 2. Nf3 Nc6 1-0",
                sha256 = UUID.randomUUID().toString(),
                white = nick,
                black = "opponent",
                result = "1-0",
            ),
        )
    }

    @Test
    fun `generates tasks, deduplicates and schedules answers`() {
        val nick = "trainer-${UUID.randomUUID()}"
        val game = seedGame(nick)
        Mockito.`when`(ml.generateTasks(anyString(), anyString(), anyInt())).thenReturn(
            MlTasks(
                tasks = listOf(
                    MlTask(
                        gameId = game.externalId,
                        ply = 6,
                        promptPly = 5,
                        fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2",
                        bestMoveUci = "b8c6",
                        bestMoveSan = "Nc6",
                        phase = "opening",
                        severity = "blunder",
                        cpLoss = 250,
                    ),
                ),
                note = null,
            ),
        )

        val first = training.generate(nick, 5)
        assertEquals(1, first.created)
        assertEquals(1, first.totalTasks)

        val second = training.generate(nick, 5)
        assertEquals(0, second.created)
        assertEquals(1, second.skippedExisting)

        val next = training.next(nick)
        assertTrue(next != null)
        assertEquals("opening", next?.phase)
        assertEquals(5, next?.promptPly)

        val correct = training.answer(nick, next!!.id, "Nc6", 1200)
        assertTrue(correct.correct)
        assertEquals(1, correct.reps)
        assertTrue(correct.intervalDays >= 1, "правильный ответ отодвигает задачу хотя бы на день")

        val wrong = training.answer(nick, next.id, "a2a3", 500)
        assertFalse(wrong.correct)
        assertEquals(0, wrong.reps)
        assertTrue(wrong.intervalDays == 0, "ошибка возвращает задачу почти сразу")

        val stats = training.stats(nick)
        assertEquals(1, stats.totalTasks)
        assertEquals(2, stats.attempts)
        assertEquals(1, stats.correctAnswers)
        assertEquals(0.5, stats.accuracy)

        assertEquals(1, tasks.countByUserId(users.findByLichessNick(nick)!!.id))
        assertEquals(1, attempts.countByUserIdAndCorrect(users.findByLichessNick(nick)!!.id, false))
    }
}
