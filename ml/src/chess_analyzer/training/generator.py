"""Генерация тренировочных задач из собственных ошибок игрока.

Идея: берём позицию перед промахом (на 1 полуход раньше), просим движок лучший
ход — и получаем задачу «найди лучший ход» из своей же партии. Такие задачи
связаны с диагнозом, а не с абстрактным набором этюдов.
"""

from __future__ import annotations

from dataclasses import dataclass

import chess

from chess_analyzer.domain.models import GameAnalysis, ParsedGame, Phase, Severity, Side
from chess_analyzer.engine.base import Evaluator


@dataclass(frozen=True)
class TrainingTask:
    game_id: str
    ply: int
    prompt_ply: int
    fen: str
    best_move_uci: str
    best_move_san: str
    phase: Phase
    severity: Severity
    cp_loss: int
    eval_before: int


def build_tasks(
    game: ParsedGame,
    side: Side,
    analysis: GameAnalysis,
    evaluator: Evaluator,
    limit: int,
) -> list[TrainingTask]:
    """Собирает задачи по партии: приоритет — тяжёлые ошибки, но с разными фазами."""
    if not analysis.errors or limit <= 0:
        return []

    candidates = _pick_errors(analysis, limit)

    boards = _boards_by_ply(game)
    tasks: list[TrainingTask] = []
    for error in candidates:
        prompt_ply = error.ply - 1
        board = boards.get(prompt_ply)
        if board is None:
            continue
        best_uci = evaluator.best_move(board)
        if best_uci is None:
            continue
        try:
            best_san = board.san(chess.Move.from_uci(best_uci))
        except ValueError:
            continue

        tasks.append(
            TrainingTask(
                game_id=game.game_id,
                ply=error.ply,
                prompt_ply=prompt_ply,
                fen=board.fen(),
                best_move_uci=best_uci,
                best_move_san=best_san,
                phase=error.phase,
                severity=error.severity,
                cp_loss=error.cp_loss,
                eval_before=error.score_before,
            )
        )
    return tasks


def _pick_errors(analysis: GameAnalysis, limit: int) -> list:
    """Сначала по одной ошибке на фазу (чтобы задачи не были однотипными), потом — по весу."""
    ordered = sorted(analysis.errors, key=lambda error: error.cp_loss, reverse=True)
    picked: list = []
    seen_phases: set[Phase] = set()
    for error in ordered:
        if error.phase not in seen_phases:
            picked.append(error)
            seen_phases.add(error.phase)
        if len(picked) >= limit:
            return picked[:limit]

    for error in ordered:
        if error not in picked:
            picked.append(error)
        if len(picked) >= limit:
            break
    return picked[:limit]


def _boards_by_ply(game: ParsedGame) -> dict[int, chess.Board]:
    """Позиции после каждого полухода: нужны, чтобы вернуться на 1 полуход назад."""
    board = chess.Board(game.initial_fen) if game.initial_fen else chess.Board()
    boards: dict[int, chess.Board] = {0: board.copy()}
    for move in game.moves:
        try:
            board.push_san(move.san)
        except ValueError:
            break
        boards[move.ply] = board.copy()
    return boards
