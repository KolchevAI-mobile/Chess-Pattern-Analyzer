package com.chesspattern.backend

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Точка входа backend-сервиса Chess Pattern Analyzer.
 *
 * M1: импорт партий Lichess, хранение в Postgres, вызов ML-ядра, витрина для Android.
 * M2: очередь заданий на Postgres (`SKIP LOCKED`), прогресс импорта, до 50 партий.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class ChessPatternBackendApplication

fun main(args: Array<String>) {
    runApplication<ChessPatternBackendApplication>(*args)
}
