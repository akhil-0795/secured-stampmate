-- ============================================================================
-- StampMate Migration 010: Owner/Cashier QR Stamping & Atomic Streak Update
-- (Note: 008_reverse_batch_stamps.sql and 009_cashier_staff_role.sql already
-- exist in this repo, so this migration is numbered 010.)
--
-- Adds two SECURITY DEFINER RPCs:
--   1. public.lookup_customer_qr(p_business_id, p_customer_id)
--   2. public.grant_stamp_by_qr(p_business_id, p_customer_id, p_stamp_count,
--        p_confirmed_spend, p_idempotency_key, p_override_cooldown)
--
-- Security guarantees:
--   - ONLY an authenticated active owner or active cashier of p_business_id
--     can call either RPC (enforced server-side via is_business_staff()).
--   - Customers cannot scan their own QR or grant themselves stamps.
--   - Cooldowns are enforced strictly using Postgres now().
--   - Only owners (is_business_owner()) may override an active cooldown.
--   - Stamps, reward unlock, daily streak, notification, and audit log commit
--     atomically in a single transaction with idempotency protection.
--
-- Safe to run on top of migrations 001–009. Does not delete existing data.
-- ============================================================================

-- Fast cooldown lookup index
create index if not exists idx_stamp_transactions_biz_cust_created
  on public.stamp_transactions (business_id, customer_id, created_at desc)
  where entry_type = 'stamp';

-- 1) Look up a scanned customer's active loyalty card and cooldown state
create or replace function public.lookup_customer_qr(
  p_business_id uuid,
  p_customer_id uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_is_owner boolean;
  v_business public.businesses;
  v_profile public.profiles;
  v_program public.loyalty_programs;
  v_card public.loyalty_cards;
  v_cooldown_minutes integer;
  v_last_approved_at timestamptz;
  v_remaining_secs integer := 0;
  v_masked_email text := '';
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_staff(p_business_id) then
    raise exception 'Only authorized staff of this shop can scan customer QR codes.';
  end if;

  if p_customer_id = v_actor then
    raise exception 'You cannot scan your own QR code to grant stamps.';
  end if;

  v_is_owner := public.is_business_owner(p_business_id);

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'Shop not found.';
  end if;

  select * into v_profile
  from public.profiles
  where id = p_customer_id;

  if not found then
    raise exception 'Customer account not found for this QR code.';
  end if;

  -- Mask email so counter staff can distinguish duplicate names without exposing full PII
  if v_profile.email is not null and position('@' in v_profile.email) > 1 then
    v_masked_email := left(split_part(v_profile.email, '@', 1), 2)
      || '***@'
      || split_part(v_profile.email, '@', 2);
  end if;

  select * into v_program
  from public.loyalty_programs
  where business_id = p_business_id
    and is_active = true
  order by version desc
  limit 1;

  if found then
    select * into v_card
    from public.loyalty_cards
    where customer_id = p_customer_id
      and loyalty_program_id = v_program.id
      and status in ('active', 'reward_unlocked')
    order by cycle_number desc
    limit 1;
  end if;

  v_cooldown_minutes := coalesce(v_business.request_cooldown_minutes, 15);
  if v_cooldown_minutes > 0 then
    select greatest(
      (select max(reviewed_at) from public.stamp_requests
        where business_id = p_business_id
          and customer_id = p_customer_id
          and status = 'approved'
          and reviewed_at is not null),
      (select max(created_at) from public.stamp_transactions
        where business_id = p_business_id
          and customer_id = p_customer_id
          and entry_type = 'stamp')
    ) into v_last_approved_at;

    if v_last_approved_at is not null
       and now() < v_last_approved_at + make_interval(mins => v_cooldown_minutes) then
      v_remaining_secs := greatest(
        1,
        ceil(extract(epoch from ((v_last_approved_at + make_interval(mins => v_cooldown_minutes)) - now())))::int
      );
    end if;
  end if;

  return jsonb_build_object(
    'customer_id', p_customer_id,
    'customer_name', coalesce(nullif(trim(v_profile.full_name), ''), 'Customer'),
    'masked_email', v_masked_email,
    'business_id', v_business.id,
    'business_name', v_business.name,
    'has_active_program', (v_program.id is not null),
    'rule_type', coalesce(v_program.rule_type, 'stamps'),
    'min_spend_amount', v_program.min_spend_amount,
    'stamp_count', coalesce(v_card.stamp_count, 0),
    'threshold', coalesce(v_card.threshold_snapshot, v_program.threshold, 1),
    'reward_title', coalesce(v_card.reward_title_snapshot, v_program.reward_title, ''),
    'card_status', coalesce(v_card.status, 'new'),
    'reward_unlocked', (coalesce(v_card.status, 'new') = 'reward_unlocked'),
    'cooldown_minutes', v_cooldown_minutes,
    'cooldown_remaining_seconds', v_remaining_secs,
    'in_cooldown', (v_remaining_secs > 0),
    'caller_is_owner', v_is_owner
  );
end;
$$;

-- 2) Atomically grant +1..+10 stamps & bump daily streak by scanning customer QR
create or replace function public.grant_stamp_by_qr(
  p_business_id uuid,
  p_customer_id uuid,
  p_stamp_count integer default 1,
  p_confirmed_spend numeric default null,
  p_idempotency_key text default null,
  p_override_cooldown boolean default false
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_is_owner boolean;
  v_stamps integer := coalesce(p_stamp_count, 1);
  v_key text := nullif(trim(coalesce(p_idempotency_key, '')), '');
  v_existing_req public.stamp_requests;
  v_business public.businesses;
  v_profile public.profiles;
  v_program public.loyalty_programs;
  v_card public.loyalty_cards;
  v_streak public.customer_streaks;
  v_cooldown_minutes integer;
  v_last_approved_at timestamptz;
  v_wait_minutes integer;
  v_override_used boolean := false;
  v_request_id uuid;
  v_tx_id uuid;
  v_new_count integer;
  v_reward_unlocked boolean := false;
  v_new_streak integer := 1;
  v_restorable integer := 0;
  v_longest integer := 1;
  v_one_away boolean := false;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_staff(p_business_id) then
    raise exception 'Only authorized staff of this shop can grant stamps by QR.';
  end if;

  if p_customer_id = v_actor then
    raise exception 'You cannot grant stamps to yourself.';
  end if;

  if v_stamps < 1 or v_stamps > 10 then
    raise exception 'Stamp count must be between 1 and 10.';
  end if;

  v_is_owner := public.is_business_owner(p_business_id);

  -- Idempotency check (protects against double-tap on Grant Stamp)
  if v_key is not null then
    if char_length(v_key) < 8 or char_length(v_key) > 100 then
      raise exception 'Invalid request identifier.';
    end if;

    select * into v_existing_req
    from public.stamp_requests
    where idempotency_key = v_key;

    if found then
      select * into v_card
      from public.loyalty_cards
      where id = v_existing_req.loyalty_card_id;

      return jsonb_build_object(
        'request_id', v_existing_req.id,
        'stamps_granted', v_stamps,
        'stamp_count', coalesce(v_card.stamp_count, 0),
        'threshold', coalesce(v_card.threshold_snapshot, 1),
        'reward_unlocked', (coalesce(v_card.status, '') = 'reward_unlocked'),
        'reward_title', coalesce(v_card.reward_title_snapshot, ''),
        'duplicate', true,
        'cooldown_overridden', false
      );
    end if;
  else
    v_key := 'qr_' || replace(gen_random_uuid()::text, '-', '');
  end if;

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'Shop not found.';
  end if;

  select * into v_profile
  from public.profiles
  where id = p_customer_id;

  if not found then
    raise exception 'Customer account not found.';
  end if;

  -- Enforce shop cooldown using authoritative server time (now())
  v_cooldown_minutes := coalesce(v_business.request_cooldown_minutes, 15);
  if v_cooldown_minutes > 0 then
    select greatest(
      (select max(reviewed_at) from public.stamp_requests
        where business_id = p_business_id
          and customer_id = p_customer_id
          and status = 'approved'
          and reviewed_at is not null),
      (select max(created_at) from public.stamp_transactions
        where business_id = p_business_id
          and customer_id = p_customer_id
          and entry_type = 'stamp')
    ) into v_last_approved_at;

    if v_last_approved_at is not null
       and now() < v_last_approved_at + make_interval(mins => v_cooldown_minutes) then
      if coalesce(p_override_cooldown, false) and v_is_owner then
        v_override_used := true;
      else
        v_wait_minutes := greatest(
          1,
          ceil(extract(epoch from ((v_last_approved_at + make_interval(mins => v_cooldown_minutes)) - now())) / 60.0)::int
        );
        if v_cooldown_minutes >= 1440 then
          raise exception 'Max 1 stamp per day at %. Try again in % min.', v_business.name, v_wait_minutes;
        else
          raise exception 'Cooldown active at %. Please wait % min before granting another stamp.', v_business.name, v_wait_minutes;
        end if;
      end if;
    end if;
  end if;

  -- Fetch latest active loyalty program for this shop
  select * into v_program
  from public.loyalty_programs
  where business_id = p_business_id
    and is_active = true
  order by version desc
  limit 1;

  if not found then
    raise exception '% has not set up an active loyalty offer yet.', v_business.name;
  end if;

  if v_program.rule_type = 'spend' and v_program.min_spend_amount is not null then
    if p_confirmed_spend is null or p_confirmed_spend < v_program.min_spend_amount then
      raise exception 'Minimum spend of % required to grant a stamp.', v_program.min_spend_amount;
    end if;
  end if;

  -- Lock or create active loyalty card cycle for this customer + program
  select * into v_card
  from public.loyalty_cards
  where customer_id = p_customer_id
    and loyalty_program_id = v_program.id
    and status in ('active', 'reward_unlocked')
  order by cycle_number desc
  limit 1
  for update;

  if not found then
    insert into public.loyalty_cards (
      business_id, loyalty_program_id, customer_id,
      cycle_number, stamp_count, threshold_snapshot, reward_title_snapshot, status
    )
    values (
      p_business_id,
      v_program.id,
      p_customer_id,
      coalesce((
        select max(cycle_number) + 1
        from public.loyalty_cards
        where customer_id = p_customer_id and loyalty_program_id = v_program.id
      ), 1),
      0,
      v_program.threshold,
      v_program.reward_title,
      'active'
    )
    returning * into v_card;
  end if;

  if v_card.status = 'reward_unlocked' then
    raise exception 'This customer already has an unlocked reward (%). Redeem it before granting new stamps.', v_card.reward_title_snapshot;
  end if;

  -- Record auto-approved stamp request for full auditability & idempotency
  insert into public.stamp_requests (
    business_id, loyalty_card_id, customer_id, idempotency_key,
    status, confirmed_spend, reviewed_by, reviewed_at, expires_at
  )
  values (
    p_business_id, v_card.id, p_customer_id, v_key,
    'approved', p_confirmed_spend, v_actor, now(), now() + interval '1 minute'
  )
  returning id into v_request_id;

  -- Append stamp transaction (compatible with reverse_stamp_transaction / Undo)
  insert into public.stamp_transactions (
    business_id, loyalty_card_id, customer_id, stamp_request_id,
    entry_type, delta, reason, actor_id
  )
  values (
    p_business_id, v_card.id, p_customer_id, v_request_id,
    'stamp', v_stamps,
    case
      when v_override_used then format('QR scan (+%s, cooldown override)', v_stamps)
      when v_stamps > 1 then format('QR scan (+%s stamps)', v_stamps)
      else 'QR scan'
    end,
    v_actor
  )
  returning id into v_tx_id;

  -- Recalculate authoritative stamp total from ledger
  select greatest(0, coalesce(sum(delta), 0)) into v_new_count
  from public.stamp_transactions
  where loyalty_card_id = v_card.id;

  if v_new_count >= v_card.threshold_snapshot then
    update public.loyalty_cards
    set stamp_count = v_card.threshold_snapshot,
        status = 'reward_unlocked'
    where id = v_card.id;

    insert into public.rewards (business_id, loyalty_card_id, customer_id, reward_title, status)
    values (p_business_id, v_card.id, p_customer_id, v_card.reward_title_snapshot, 'unlocked')
    on conflict (loyalty_card_id) do nothing;

    v_reward_unlocked := true;
    v_one_away := false;
  else
    update public.loyalty_cards
    set stamp_count = v_new_count
    where id = v_card.id;

    v_one_away := (v_card.threshold_snapshot - v_new_count = 1);
  end if;

  -- Atomically bump the customer's daily streak for this shop using server now()
  insert into public.customer_streaks (
    business_id, customer_id, current_streak, longest_streak,
    restorable_streak, free_restores_remaining
  )
  values (p_business_id, p_customer_id, 0, 0, 0, 3)
  on conflict (business_id, customer_id) do nothing;

  select * into v_streak
  from public.customer_streaks
  where business_id = p_business_id
    and customer_id = p_customer_id
  for update;

  if v_streak.last_approved_at is not null
     and (now() - v_streak.last_approved_at) <= interval '24 hours' then
    v_new_streak := v_streak.current_streak + 1;
    v_restorable := v_streak.restorable_streak;
  else
    v_restorable := case
      when v_streak.current_streak > 0 then v_streak.current_streak
      else v_streak.restorable_streak
    end;
    v_new_streak := 1;
  end if;

  v_longest := greatest(v_streak.longest_streak, v_new_streak);

  update public.customer_streaks
  set current_streak = v_new_streak,
      longest_streak = v_longest,
      restorable_streak = v_restorable,
      last_approved_at = now(),
      updated_at = now()
  where id = v_streak.id;

  -- Notify customer (highlighting "1 stamp away" when applicable)
  begin
    insert into public.notification_history (business_id, user_id, category, title, body)
    values (
      p_business_id,
      p_customer_id,
      case when v_reward_unlocked then 'reward_unlocked' else 'stamp_approved' end,
      case
        when v_reward_unlocked then 'Reward unlocked!'
        when v_one_away then 'Just 1 stamp away!'
        else format('+%s stamp(s) added!', v_stamps)
      end,
      case
        when v_reward_unlocked then format('You unlocked: %s at %s!', v_card.reward_title_snapshot, v_business.name)
        when v_one_away then format('Your next visit to %s unlocks %s!', v_business.name, v_card.reward_title_snapshot)
        else format('You now have %s of %s stamps at %s.', v_new_count, v_card.threshold_snapshot, v_business.name)
      end
    );
  exception when others then
    null;
  end;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    v_actor,
    'grant_stamp_by_qr',
    'stamp_transactions',
    v_tx_id,
    jsonb_build_object(
      'customer_id', p_customer_id,
      'stamps_granted', v_stamps,
      'stamp_count', least(v_new_count, v_card.threshold_snapshot),
      'threshold', v_card.threshold_snapshot,
      'reward_unlocked', v_reward_unlocked,
      'current_streak', v_new_streak,
      'cooldown_overridden', v_override_used
    )
  );

  return jsonb_build_object(
    'request_id', v_request_id,
    'transaction_id', v_tx_id,
    'stamps_granted', v_stamps,
    'stamp_count', least(v_new_count, v_card.threshold_snapshot),
    'threshold', v_card.threshold_snapshot,
    'reward_unlocked', v_reward_unlocked,
    'reward_title', v_card.reward_title_snapshot,
    'current_streak', v_new_streak,
    'one_stamp_away', v_one_away,
    'cooldown_overridden', v_override_used,
    'duplicate', false
  );
end;
$$;

revoke execute on function public.lookup_customer_qr(uuid, uuid) from public, anon;
grant execute on function public.lookup_customer_qr(uuid, uuid) to authenticated;

revoke execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) from public, anon;
grant execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) to authenticated;
