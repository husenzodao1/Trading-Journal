-- =====================================================================
-- 011_default_labels_ru.sql
-- Interface languages are now Russian + English: default taxonomy labels that were
-- seeded in Tajik are renamed to Russian everywhere (taxonomies, trades, archive, notes).
-- Display in English is handled by the apps' dictionaries.
-- =====================================================================
create temporary table _lbl(old text primary key, new text) on commit drop;
insert into _lbl values
  ('Ором','Спокойствие'), ('Боэътимод','Уверенность'), ('Шитобкор','Спешка'), ('Тарс','Страх'),
  ('Бо тренд','По тренду'), ('SL гузошта шуд','SL выставлен'), ('Бе хабарҳо','Без новостей');

update public.user_taxonomies u set label = l.new from _lbl l where u.label = l.old;

select set_config('app.trade_bypass', 'offload', true);
update public.trades t set mood = l.new from _lbl l where t.mood = l.old;
update public.trades t set discipline_rules = (
  select coalesce(jsonb_agg(case when l.new is null then e.r else jsonb_set(e.r, '{label}', to_jsonb(l.new)) end order by e.i), '[]'::jsonb)
    from jsonb_array_elements(t.discipline_rules) with ordinality as e(r, i) left join _lbl l on l.old = e.r->>'label')
 where exists (select 1 from jsonb_array_elements(t.discipline_rules) r join _lbl l on l.old = r->>'label');
select set_config('app.trade_bypass', '', true);

update public.offloaded_trades o set mood = l.new from _lbl l where o.mood = l.old;
update public.notes n set mood = l.new from _lbl l where n.mood = l.old;

-- New users get Russian defaults
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id) values (new.id) on conflict (id) do nothing;
  insert into public.user_taxonomies (user_id, type, label, sort_order)
  select new.id, t.type, t.label, t.ord from (values
    ('tag','#SMC',1),('tag','#FVG',2),('tag','#London',3),('tag','#Breakout',4),('tag','#Liquidity',5),('tag','#NY',6),
    ('mood','Спокойствие',1),('mood','Уверенность',2),('mood','Спешка',3),('mood','Страх',4),('mood','FOMO',5),
    ('rule','По тренду',1),('rule','SL выставлен',2),('rule','Риск ≤ 1%',3),('rule','Без новостей',4)
  ) as t(type,label,ord)
  on conflict do nothing;
  return new;
end $$;
