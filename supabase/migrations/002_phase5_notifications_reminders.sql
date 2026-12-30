-- ============================================================================
-- StampMate Phase 5 Upgrade Migration (Supabase)
-- Notifications read state, customer preference permissions, optional shop
-- coordinates, and cooldown-protected inactive customer reminders.
-- Safe to run on top of 001_stampmate_schema.sql. Does not delete data.
-- ============================================================================

-- Ensure read_at exists on notification_history and optional location columns exist on businesses
alter table public.notification_history
  add column if not exists read_at timestamptz;

alter table public.businesses
  add column if not exists latitude double precision,
  add column if not exists longitude double precision;

-- Allow signed-in customers to mark only their OWN notifications as read
drop policy if exists notifications_update_self on public.notification_history;
create policy notifications_update_self on public.notification_history
  for update
  using (user_id = auth.uid())
  with check (user_id = auth.uid());

-- Enforce sensible bounds on inactive reminder days when updating
do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'businesses_inactive_reminder_days_check'
      and conrelid = 'public.businesses'::regclass
  ) then
    alter table public.businesses
      add constraint businesses_inactive_reminder_days_check
      check (inactive_reminder_days between 1 and 180);
  end if;
end $$;

-- Helpful index for unread notifications and reminder cooldown checks
create index if not exists idx_notifications_user_created
  on public.notification_history (user_id, created_at desc);

create index if not exists idx_notifications_business_category_created
  on public.notification_history (business_id, category, created_at desc);

-- Atomic, cooldown-protected RPC to send inactive-customer reminders.
-- Respects customer opt-out (inactive_reminders_enabled = false) and prevents
-- spamming the same customer more than once every 7 days per shop.
create or replace function public.send_inactive_customer_reminders(
  p_business_id uuid,
  p_inactive_days integer default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_business public.businesses;
  v_days integer;
  v_sent integer := 0;
  v_skipped integer := 0;
  v_rec record;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;

  if not public.is_business_staff(p_business_id) then
    raise exception 'Only authorized staff of this shop can send reminders.';
  end if;

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'Business not found.';
  end if;

  v_days := coalesce(p_inactive_days, v_business.inactive_reminder_days, 15);
  if v_days < 1 or v_days > 180 then
    raise exception 'Inactive reminder days must be between 1 and 180.';
  end if;

  for v_rec in
    select
      lc.customer_id,
      max(coalesce(st.created_at, lc.created_at)) as last_seen
    from public.loyalty_cards lc
    left join public.stamp_transactions st
      on st.business_id = lc.business_id
     and st.customer_id = lc.customer_id
    where lc.business_id = p_business_id
      and lc.customer_id <> v_actor
    group by lc.customer_id
    having max(coalesce(st.created_at, lc.created_at)) <= now() - make_interval(days => v_days)
  loop
    -- Respect customer preference (default is enabled if no prefs row exists yet)
    if exists (
      select 1 from public.customer_preferences cp
      where cp.user_id = v_rec.customer_id
        and cp.inactive_reminders_enabled = false
    ) then
      v_skipped := v_skipped + 1;
      continue;
    end if;

    -- 7-day cooldown per customer per business
    if exists (
      select 1 from public.notification_history nh
      where nh.business_id = p_business_id
        and nh.user_id = v_rec.customer_id
        and nh.category = 'inactive_reminder'
        and nh.created_at >= now() - interval '7 days'
    ) then
      v_skipped := v_skipped + 1;
      continue;
    end if;

    insert into public.notification_history (business_id, user_id, category, title, body)
    values (
      p_business_id,
      v_rec.customer_id,
      'inactive_reminder',
      format('We miss you at %s!', v_business.name),
      format('It has been over %s days since your last stamp. Visit soon to continue earning your reward.', v_days)
    );
    v_sent := v_sent + 1;
  end loop;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    v_actor,
    'send_inactive_customer_reminders',
    'notification_history',
    p_business_id,
    jsonb_build_object('inactive_days', v_days, 'sent', v_sent, 'skipped', v_skipped)
  );

  return jsonb_build_object(
    'sent', v_sent,
    'skipped', v_skipped,
    'inactive_days', v_days
  );
end;
$$;
