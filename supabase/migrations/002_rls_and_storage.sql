-- =====================================================================
-- 002_rls_and_storage.sql
-- Амнияти сатрӣ (RLS): ҳар корбар танҳо маълумоти худашро мебинад.
-- Сабадаи хусусии `trade-media` барои скриншотҳо (≤ 5MB, PNG/JPEG/WEBP).
-- =====================================================================
alter table public.instrument_catalog enable row level security;
alter table public.profiles           enable row level security;
alter table public.trades             enable row level security;
alter table public.candles_cache      enable row level security;
alter table public.user_taxonomies    enable row level security;
alter table public.user_activity_logs enable row level security;
alter table public.ai_conversations   enable row level security;
alter table public.ai_messages        enable row level security;

-- Каталог: хондан барои ҳама корбарони воридшуда; навиштан танҳо service_role
drop policy if exists catalog_read on public.instrument_catalog;
create policy catalog_read on public.instrument_catalog for select to authenticated using (true);

-- Кэши шамъҳо: хондан барои корбарон (навиштан танҳо сервер)
drop policy if exists candles_read on public.candles_cache;
create policy candles_read on public.candles_cache for select to authenticated using (true);

-- Профил
drop policy if exists profiles_own on public.profiles;
create policy profiles_own on public.profiles for all to authenticated
  using (auth.uid() = id) with check (auth.uid() = id);

-- Ҷадвалҳои корбар: auth.uid() = user_id
do $$
declare t text;
begin
  foreach t in array array['trades','user_taxonomies','user_activity_logs','ai_conversations','ai_messages'] loop
    execute format('drop policy if exists %I on public.%I', t || '_own', t);
    execute format('create policy %I on public.%I for all to authenticated using (auth.uid() = user_id) with check (auth.uid() = user_id)', t || '_own', t);
  end loop;
end $$;

-- ---------- Storage ----------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('trade-media', 'trade-media', false, 5242880, array['image/png','image/jpeg','image/webp'])
on conflict (id) do update set public = false, file_size_limit = 5242880,
  allowed_mime_types = array['image/png','image/jpeg','image/webp'];

-- Роҳи файл: <user_id>/<trade_id>/<file>
drop policy if exists trade_media_select on storage.objects;
create policy trade_media_select on storage.objects for select to authenticated
  using (bucket_id = 'trade-media' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists trade_media_insert on storage.objects;
create policy trade_media_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'trade-media' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists trade_media_delete on storage.objects;
create policy trade_media_delete on storage.objects for delete to authenticated
  using (bucket_id = 'trade-media' and (storage.foldername(name))[1] = auth.uid()::text);
