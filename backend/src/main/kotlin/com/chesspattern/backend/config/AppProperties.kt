package com.chesspattern.backend.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Настройки приложения из секции `app` в application.yml.
 */
@ConfigurationProperties(prefix = "app")
data class AppProperties(
    val version: String = "0.1.0",
    val mlServiceUrl: String = "http://localhost:8000",
    /** Версия методики разбора: по ней решается, что пора пересчитать. */
    val analysisVersion: String = "1",
    /** Потолок импорта за один запрос. Очередь позволяет поднять до 50. */
    val importLimit: Int = 50,
    val analysisDepth: Int = 10,
    /** Воркер очереди можно выключить в тестах. */
    val jobsEnabled: Boolean = true,
    /**
     * Personal Access Token Lichess (этап M1/M2): Bearer для запросов к API.
     * Пусто — анонимный доступ только к публичным партиям.
     * OAuth с client_id появится в M6 для входа пользователей.
     */
    val lichessToken: String? = null,
)
