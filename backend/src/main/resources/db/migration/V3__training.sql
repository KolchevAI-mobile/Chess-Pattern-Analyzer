-- M3: тренировочные задачи из собственных ошибок и попытки их решения.
-- due_at/interval/ease — минимальный SRS: задача возвращается по расписанию.

create table training_tasks (
    id uuid primary key,
    user_id uuid not null references users (id) on delete cascade,
    game_id uuid not null references games (id) on delete cascade,
    ply integer not null,
    fen text not null,
    best_move_uci text not null,
    best_move_san text not null,
    phase text not null,
    severity text not null,
    cp_loss integer not null,
    due_at timestamptz not null default now(),
    interval_days integer not null default 0,
    ease double precision not null default 2.5,
    reps integer not null default 0,
    lapses integer not null default 0,
    created_at timestamptz not null default now(),
    constraint ux_training_user_game_ply unique (user_id, game_id, ply)
);

create index ix_training_due on training_tasks (user_id, due_at);

create table training_attempts (
    id uuid primary key,
    task_id uuid not null references training_tasks (id) on delete cascade,
    user_id uuid not null references users (id) on delete cascade,
    answered_move text,
    correct boolean not null,
    duration_ms integer,
    created_at timestamptz not null default now()
);

create index ix_training_attempts_user on training_attempts (user_id, created_at desc);
