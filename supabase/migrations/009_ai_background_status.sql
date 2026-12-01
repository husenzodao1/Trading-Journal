-- =====================================================================
-- 009_ai_background_status.sql
-- AI дар фон: ҷавоб ҳатто пас аз баромадани корбар идома меёбад ва сабт мешавад.
--   ai_conversations.status: idle | generating | stopping
--   last_message_at / last_read_at → нуқтаи сабзи «хонданашуда»
--   ai_messages.status: streaming | done | stopped | error
-- =====================================================================
alter table public.ai_conversations add column if not exists status text not null default 'idle';
alter table public.ai_conversations add column if not exists last_message_at timestamptz not null default now();
alter table public.ai_conversations add column if not exists last_read_at timestamptz not null default now();
alter table public.ai_messages add column if not exists status text not null default 'done';
create index if not exists ai_conv_status_idx on public.ai_conversations (user_id, status);
