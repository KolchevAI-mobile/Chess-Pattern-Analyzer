from __future__ import annotations

from typing import Sequence

import chess
from fastapi.testclient import TestClient

from chess_analyzer.analysis.game import analyze_game
from chess_analyzer.config import Settings
from chess_analyzer.domain.models import Side
from chess_analyzer.engine.base import EvalScore, Evaluator
from chess_analyzer.ingest.pgn import parse_pgn
from chess_analyzer.main import create_app
from chess_analyzer.service import AnalysisService
from chess_analyzer.training.generator import build_tasks

SCHOLARS_MATE = """
[Event "Scholar"]
[Site "https://lichess.org/scholar"]
[White "Alice"]
[Black "Bob"]
[Result "1-0"]

1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6 4. Qxf7# 1-0
"""


class ScriptedEvaluator(Evaluator):
    """Оценки по сценарию + лучший ход = первый легальный (детерминированно)."""

    name = "scripted"

    def __init__(self, scores: Sequence[int]) -> None:
        self._scores = list(scores)
        self._index = 0

    def evaluate(self, board: chess.Board) -> EvalScore:
        position = min(self._index, len(self._scores) - 1)
        self._index += 1
        return EvalScore(cp=self._scores[position])

    def best_move(self, board: chess.Board) -> str | None:
        return next(iter(board.legal_moves)).uci()


class NoBestMoveEvaluator(ScriptedEvaluator):
    def best_move(self, board: chess.Board) -> str | None:
        return None


def _settings() -> Settings:
    return Settings(_env_file=None, stockfish_path=None)


def test_builds_task_from_blunder() -> None:
    game = parse_pgn(SCHOLARS_MATE)[0]
    evaluator = ScriptedEvaluator([0, 0, 0, 0, 0, 100, 2500, 3000])

    analysis = analyze_game(game, Side.BLACK, evaluator, _settings())
    tasks = build_tasks(game, Side.BLACK, analysis, evaluator, 5)

    assert tasks, "у чёрных был зевок — задача должна собраться"
    task = tasks[0]
    assert task.ply == 6  # 3...Nf6
    assert task.prompt_ply == 5  # позиция перед промахом
    assert task.cp_loss >= 200

    board = chess.Board(task.fen)
    assert board.is_valid()
    assert chess.Move.from_uci(task.best_move_uci) in board.legal_moves
    assert task.best_move_san


def test_no_tasks_when_engine_cannot_suggest_move() -> None:
    game = parse_pgn(SCHOLARS_MATE)[0]
    evaluator = NoBestMoveEvaluator([0, 0, 0, 0, 0, 100, 2500, 3000])

    analysis = analyze_game(game, Side.BLACK, evaluator, _settings())
    tasks = build_tasks(game, Side.BLACK, analysis, evaluator, 5)

    assert tasks == []


def test_tasks_endpoint_returns_note_in_degraded_mode() -> None:
    app = create_app()
    app.state.service = AnalysisService(_settings())
    client = TestClient(app)

    response = client.post(
        "/api/v1/tasks",
        json={"pgn": SCHOLARS_MATE, "player": "Bob", "count": 5},
    )

    assert response.status_code == 200
    body = response.json()
    assert body["tasks"] == []
    assert body["meta"]["note"]


def test_tasks_count_is_validated() -> None:
    app = create_app()
    app.state.service = AnalysisService(_settings())
    client = TestClient(app)

    response = client.post(
        "/api/v1/tasks",
        json={"pgn": SCHOLARS_MATE, "player": "Bob", "count": 31},
    )

    assert response.status_code == 422
