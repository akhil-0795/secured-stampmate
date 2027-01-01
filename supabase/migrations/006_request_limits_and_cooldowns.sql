-- ============================================================================
-- StampMate Migration 006 (Supabase)
-- Practical anti-fraud limits, configurable shop cooldowns, batch stamps (+1/+2/+3),
-- and server-authoritative 24-hour streak expiration using Postgres now().
-- Safe to run on top of migrations 001–005. Does NOT delete user data or cap
-- total lifetime stamps / completed cards.
-- ============================================================================

-- 1) Deduplicate any stray duplicate pending requests before adding unique indexes
with ranked_stamps as (
  select id,
         row_number() over (partition by business_id, customer_id order by created_at desc, id desc) as rn
  from public.stamp_requests
  where status = 'pending'
)
update public.stamp_requests sr
set status = 'expired'
from ranked_stamps r
where sr.id = r.id and r.rn > 1;

with ranked_streaks as (
  select id,
         row_number() over (partition by business_id, customer_id order by created_at desc, id desc) as rn
  from public.streak_requests
  where status = 'pending'
)
update public.streak_requests sr
set status = 'rejected'
from ranked_streaks r
where sr.id = r.id and r.rn > 1;

-- Enforce at most ONE pending request per customer + shop at the database level
create unique index if not exists uq_stamp_requests_one_pending
  on public.stamp_requests (business_id, customer_id)
  where (status = 'pending');

create unique index if not exists uq_streak_requests_one_pending
  on public.streak_requests (business_id, customer_id)
  where (status = 'pending');

-- 2) Shop-level configurable cooldown between approved requests
--    0 = No cooldown | 15 = 15 minutes (default) | 1440 = Max 1 per day
alter table public.businesses
  add column if not exists request_cooldown_minutes integer not null default 15;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'businesses_request_cooldown_minutes_check'
      and conrelid = 'public.businesses'::regclass
  ) then
    alter table public.businesses
      add constraint businesses_request_cooldown_minutes_check
      check (request_cooldown_minutes between 0 and 1440);
  end if;
end $$;

-- 2b) Allow batch stamp deltas (+1 to +10 and reversals -1 to -10) in stamp_transactions
--     (001_stampmate_schema.sql originally restricted delta to (1, -1))
do $$
declare
  v_con text;
begin
  for v_con in
    select conname
    from pg_constraint
    where conrelid = 'public.stamp_transactions'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%delta%'
  loop
    execute format('alter table public.stamp_transactions drop constraint %I', v_con);
  end loop;

  alter table public.stamp_transactions
    add constraint stamp_transactions_delta_check
    check (delta <> 0 and delta between -10 and 10);
end $$;

-- 3) Update create_stamp_request: enforces 1 pending request + configurable cooldown
--    No hard cap on total lifetime stamps or completed cycles.
create or replace function public.create_stamp_request(
  p_business_id uuid,
  p_idempotency_key text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_key text := trim(coalesce(p_idempotency_key, ''));
  v_existing public.stamp_requests;
  v_program public.loyalty_programs;
  v_card public.loyalty_cards;
  v_request public.stamp_requests;
  v_business_name text;
  v_cooldown_minutes integer;
  v_last_approved_at timestamptz;
  v_wait_minutes integer;
begin
  if v_user_id is null then
    raise exception 'Please sign in to request a stamp.';
  end if;

  if char_length(v_key) not between 8 and 100 then
    raise exception 'Invalid request identifier.';
  end if;

  -- Idempotent retry scoped strictly to the calling user
  select * into v_existing
  from public.stamp_requests
  where idempotency_key = v_key;

  if found then
    if v_existing.customer_id <> v_user_id then
      raise exception 'Invalid request identifier.';
    end if;
    return jsonb_build_object(
      'id', v_existing.id,
      'status', v_existing.status,
      'duplicate', true,
      'business_name', (select name from public.businesses where id = v_existing.business_id),
      'expires_at', v_existing.expires_at
    );
  end if;

  select name, coalesce(request_cooldown_minutes, 15)
  into v_business_name, v_cooldown_minutes
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'This shop was not found.';
  end if;

  -- Prevent staff from stamping themselves
  if exists (
    select 1 from public.business_members
    where business_id = p_business_id and user_id = v_user_id
  ) then
    raise exception 'Owners and staff cannot request stamps at their own shop.';
  end if;

  -- Expire stale pending requests for this customer & shop using server now()
  update public.stamp_requests
  set status = 'expired'
  where business_id = p_business_id
    and customer_id = v_user_id
    and status = 'pending'
    and expires_at <= now();

  -- Strictly allow only 1 active pending request per customer + shop
  if exists (
    select 1 from public.stamp_requests
    where business_id = p_business_id
      and customer_id = v_user_id
      and status = 'pending'
  ) then
    raise exception 'You already have a request pending approval at %.', v_business_name;
  end if;

  -- Enforce shop-configured cooldown between approved stamp requests
  if v_cooldown_minutes > 0 then
    select max(reviewed_at) into v_last_approved_at
    from public.stamp_requests
    where business_id = p_business_id
      and customer_id = v_user_id
      and status = 'approved'
      and reviewed_at is not null;

    if v_last_approved_at is not null and now() < v_last_approved_at + make_interval(mins => v_cooldown_minutes) then
      v_wait_minutes := greatest(1, ceil(extract(epoch from ((v_last_approved_at + make_interval(mins => v_cooldown_minutes)) - now())) / 60.0)::int);
      if v_cooldown_minutes >= 1440 then
        raise exception 'Max 1 stamp request per day at %. Please try again in % min.', v_business_name, v_wait_minutes;
      else
        raise exception 'Cooldown active at %. Please wait % min before requesting another stamp.', v_business_name, v_wait_minutes;
      end if;
    end if;
  end if;

  -- Find latest active loyalty program for this shop
  select * into v_program
  from public.loyalty_programs
  where business_id = p_business_id and is_active = true
  order by version desc
  limit 1;

  if not found then
    raise exception '% has not set up an active loyalty offer yet.', v_business_name;
  end if;

  -- Get or create the customer's active loyalty card cycle (unlimited cycles allowed)
  select * into v_card
  from public.loyalty_cards
  where customer_id = v_user_id
    and loyalty_program_id = v_program.id
    and status in ('active', 'reward_unlocked')
  order by cycle_number desc
  limit 1;

  if not found then
    insert into public.loyalty_cards (
      business_id, loyalty_program_id, customer_id,
      cycle_number, stamp_count, threshold_snapshot, reward_title_snapshot, status
    )
    values (
      p_business_id,
      v_program.id,
      v_user_id,
      coalesce((
        select max(cycle_number) + 1
        from public.loyalty_cards
        where customer_id = v_user_id and loyalty_program_id = v_program.id
      ), 1),
      0,
      v_program.threshold,
      v_program.reward_title,
      'active'
    )
    returning * into v_card;
  end if;

  if v_card.status = 'reward_unlocked' then
    raise exception 'Your reward at % is unlocked! Please ask the owner to redeem it before starting the next cycle.', v_business_name;
  end if;

  insert into public.stamp_requests (
    business_id, loyalty_card_id, customer_id, idempotency_key, status, expires_at
  )
  values (
    p_business_id, v_card.id, v_user_id, v_key, 'pending', now() + interval '15 minutes'
  )
  returning * into v_request;

  return jsonb_build_object(
    'id', v_request.id,
    'status', v_request.status,
    'duplicate', false,
    'business_name', v_business_name,
    'expires_at', v_request.expires_at
  );
exception when unique_violation then
  raise exception 'You already have a request pending approval at %.', coalesce(v_business_name, 'this shop');
end;
$$;

-- 4) Update approve_stamp_request to support optional batch stamps (+1, +2, +3, ...)
drop function if exists public.approve_stamp_request(uuid, numeric);

create or replace function public.approve_stamp_request(
  p_request_id uuid,
  p_confirmed_spend numeric default null,
  p_stamp_count integer default 1
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_req public.stamp_requests;
  v_card public.loyalty_cards;
  v_program public.loyalty_programs;
  v_stamps integer := greatest(1, least(coalesce(p_stamp_count, 1), 10));
  v_new_count integer;
  v_reward_unlocked boolean := false;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;

  if p_stamp_count is not null and (p_stamp_count < 1 or p_stamp_count > 10) then
    raise exception 'Batch stamp count must be between 1 and 10.';
  end if;

  select * into v_req
  from public.stamp_requests
  where id = p_request_id
  for update;

  if not found then
    raise exception 'Stamp request not found.';
  end if;

  if not public.is_business_staff(v_req.business_id) then
    raise exception 'Only authorized staff of this shop can approve requests.';
  end if;

  if v_req.customer_id = v_actor then
    raise exception 'You cannot approve your own stamp request.';
  end if;

  if v_req.status <> 'pending' then
    raise exception 'This request has already been processed (status: %).', v_req.status;
  end if;

  if v_req.expires_at <= now() then
    update public.stamp_requests set status = 'expired' where id = v_req.id;
    raise exception 'This stamp request has expired. Please ask the customer to scan again.';
  end if;

  select * into v_card
  from public.loyalty_cards
  where id = v_req.loyalty_card_id
  for update;

  select * into v_program
  from public.loyalty_programs
  where id = v_card.loyalty_program_id;

  if v_program.rule_type = 'spend' and v_program.min_spend_amount is not null then
    if p_confirmed_spend is null or p_confirmed_spend < v_program.min_spend_amount then
      raise exception 'Minimum spend of % required to earn a stamp.', v_program.min_spend_amount;
    end if;
  end if;

  update public.stamp_requests
  set status = 'approved',
      confirmed_spend = p_confirmed_spend,
      reviewed_by = v_actor,
      reviewed_at = now()
  where id = v_req.id;

  insert into public.stamp_transactions (
    business_id, loyalty_card_id, customer_id, stamp_request_id,
    entry_type, delta, reason, actor_id
  )
  values (
    v_req.business_id, v_card.id, v_req.customer_id, v_req.id,
    'stamp', v_stamps,
    case when v_stamps > 1 then format('Batch approval (+%s stamps)', v_stamps) else null end,
    v_actor
  );

  select greatest(0, coalesce(sum(delta), 0)) into v_new_count
  from public.stamp_transactions
  where loyalty_card_id = v_card.id;

  if v_new_count >= v_card.threshold_snapshot then
    update public.loyalty_cards
    set stamp_count = v_card.threshold_snapshot,
        status = 'reward_unlocked'
    where id = v_card.id;

    insert into public.rewards (business_id, loyalty_card_id, customer_id, reward_title, status)
    values (v_req.business_id, v_card.id, v_req.customer_id, v_card.reward_title_snapshot, 'unlocked')
    on conflict (loyalty_card_id) do nothing;

    v_reward_unlocked := true;
  else
    update public.loyalty_cards
    set stamp_count = v_new_count
    where id = v_card.id;
  end if;

  insert into public.notification_history (business_id, user_id, category, title, body)
  values (
    v_req.business_id,
    v_req.customer_id,
    case when v_reward_unlocked then 'reward_unlocked' else 'stamp_approved' end,
    case when v_reward_unlocked then 'Reward unlocked!' else format('+%s stamp(s) approved', v_stamps) end,
    case when v_reward_unlocked
      then format('You unlocked: %s', v_card.reward_title_snapshot)
      else format('You now have %s of %s stamps.', v_new_count, v_card.threshold_snapshot)
    end
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_req.business_id, v_actor, 'approve_stamp_request', 'stamp_requests', v_req.id,
    jsonb_build_object(
      'stamps_granted', v_stamps,
      'stamp_count', v_new_count,
      'reward_unlocked', v_reward_unlocked
    )
  );

  return jsonb_build_object(
    'request_id', v_req.id,
    'stamps_granted', v_stamps,
    'stamp_count', least(v_new_count, v_card.threshold_snapshot),
    'threshold', v_card.threshold_snapshot,
    'reward_unlocked', v_reward_unlocked
  );
end;
$$;

-- 5) Update request_streak_checkin: enforce 1 pending request + shop cooldown
--    Does NOT alter any active or expired streak on request or rejection.
create or replace function public.request_streak_checkin(
  p_business_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_customer uuid := auth.uid();
  v_business_name text;
  v_cooldown_minutes integer;
  v_existing public.streak_requests;
  v_last_approved_at timestamptz;
  v_wait_minutes integer;
  v_created public.streak_requests;
begin
  if v_customer is null then
    raise exception 'Authentication required.';
  end if;

  select name, coalesce(request_cooldown_minutes, 15)
  into v_business_name, v_cooldown_minutes
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'Shop not found.';
  end if;

  -- Check existing pending streak request first (1 pending per customer + shop)
  select * into v_existing
  from public.streak_requests
  where business_id = p_business_id
    and customer_id = v_customer
    and status = 'pending'
  order by created_at desc
  limit 1;

  if found then
    return jsonb_build_object(
      'id', v_existing.id,
      'status', v_existing.status,
      'duplicate', true,
      'business_name', v_business_name
    );
  end if;

  -- Enforce shop-configured cooldown between approved streak check-ins using server now()
  if v_cooldown_minutes > 0 then
    select last_approved_at into v_last_approved_at
    from public.customer_streaks
    where business_id = p_business_id
      and customer_id = v_customer;

    if v_last_approved_at is not null and now() < v_last_approved_at + make_interval(mins => v_cooldown_minutes) then
      v_wait_minutes := greatest(1, ceil(extract(epoch from ((v_last_approved_at + make_interval(mins => v_cooldown_minutes)) - now())) / 60.0)::int);
      if v_cooldown_minutes >= 1440 then
        raise exception 'Max 1 streak check-in per day at %. Please try again in % min.', v_business_name, v_wait_minutes;
      else
        raise exception 'Cooldown active at %. Please wait % min before requesting another streak.', v_business_name, v_wait_minutes;
      end if;
    end if;
  end if;

  insert into public.streak_requests (business_id, customer_id, status)
  values (p_business_id, v_customer, 'pending')
  returning * into v_created;

  return jsonb_build_object(
    'id', v_created.id,
    'status', v_created.status,
    'duplicate', false,
    'business_name', v_business_name
  );
exception when unique_violation then
  return jsonb_build_object(
    'status', 'pending',
    'duplicate', true,
    'business_name', coalesce(v_business_name, 'Shop')
  );
end;
$$;

-- 6) Server-authoritative streak reader using Postgres now() (immune to phone clock edits)
create or replace function public.get_customer_streaks()
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_customer uuid := auth.uid();
  v_now timestamptz := now();
  v_result jsonb;
begin
  if v_customer is null then
    raise exception 'Authentication required.';
  end if;

  select coalesce(jsonb_agg(item order by item->>'updated_at' desc), '[]'::jsonb)
  into v_result
  from (
    select jsonb_build_object(
      'id', cs.id,
      'business_id', cs.business_id,
      'business_name', coalesce(b.name, 'Shop'),
      'customer_id', cs.customer_id,
      'current_streak', cs.current_streak,
      'longest_streak', cs.longest_streak,
      'restorable_streak', cs.restorable_streak,
      'free_restores_remaining', cs.free_restores_remaining,
      'last_approved_at', cs.last_approved_at,
      'updated_at', cs.updated_at,
      'server_now', v_now,
      'is_expired', (
        cs.current_streak <= 0
        or cs.last_approved_at is null
        or (v_now - cs.last_approved_at) > interval '24 hours'
      ),
      'effective_streak', case
        when cs.current_streak <= 0
          or cs.last_approved_at is null
          or (v_now - cs.last_approved_at) > interval '24 hours'
        then 0
        else cs.current_streak
      end,
      'effective_restorable', case
        when cs.current_streak > 0
          and cs.last_approved_at is not null
          and (v_now - cs.last_approved_at) > interval '24 hours'
        then greatest(cs.current_streak, cs.restorable_streak)
        else cs.restorable_streak
      end,
      'remaining_seconds', case
        when cs.current_streak <= 0
          or cs.last_approved_at is null
          or (v_now - cs.last_approved_at) > interval '24 hours'
        then 0
        else greatest(0, floor(extract(epoch from ((cs.last_approved_at + interval '24 hours') - v_now)))::int)
      end,
      'has_pending_request', exists (
        select 1 from public.streak_requests sr
        where sr.business_id = cs.business_id
          and sr.customer_id = v_customer
          and sr.status = 'pending'
      )
    ) as item
    from public.customer_streaks cs
    left join public.businesses b on b.id = cs.business_id
    where cs.customer_id = v_customer
  ) sub;

  return v_result;
end;
$$;

revoke execute on function public.create_stamp_request(uuid, text) from public, anon;
revoke execute on function public.approve_stamp_request(uuid, numeric, integer) from public, anon;
revoke execute on function public.request_streak_checkin(uuid) from public, anon;
revoke execute on function public.get_customer_streaks() from public, anon;

grant execute on function public.create_stamp_request(uuid, text) to authenticated;
grant execute on function public.approve_stamp_request(uuid, numeric, integer) to authenticated;
grant execute on function public.request_streak_checkin(uuid) to authenticated;
grant execute on function public.get_customer_streaks() to authenticated;
