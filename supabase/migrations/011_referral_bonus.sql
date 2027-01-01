-- ============================================================================
-- StampMate Migration 011: Fraud-Proof Referral Bonus ("Bring a Friend")
-- (Note: 008_reverse_batch_stamps.sql, 009_cashier_staff_role.sql, and
-- 010_qr_stamping.sql already exist in this repo, so this migration is 011.)
--
-- Features:
--   1. Short unique readable referral_code on public.profiles (auto-assigned
--      for new signups + backfilled for existing accounts).
--   2. businesses.referral_bonus_enabled (default true) owner safety toggle.
--   3. public.referrals table with strict DB constraints:
--        - No self-referrals (referrer_id <> referred_user_id)
--        - One referral per referred customer (unique referred_user_id)
--        - Direct client insert/update/delete revoked (RPC-only mutations)
--   4. Allows entry_type = 'referral_bonus' in stamp_transactions so bonus
--      stamps count on cards without triggering visit cooldowns.
--   5. Client RPCs:
--        - public.get_my_referral_summary()
--        - public.apply_referral_code(p_code)
--   6. Server-only atomic helper _award_pending_referral_bonus() integrated
--      into BOTH approve_stamp_request() and grant_stamp_by_qr():
--        - Never awards stamps on signup or code entry.
--        - Awards +1 bonus stamp to BOTH referrer and referred customer ONLY
--          when the referred customer earns their first real approved stamp
--          at a shop with referral_bonus_enabled = true.
--
-- Safe to run on top of migrations 001–010. Does not delete existing data.
-- ============================================================================

-- 1) Add readable unique referral_code to public.profiles
alter table public.profiles
  add column if not exists referral_code text;

-- Helper to generate an 8-char uppercase alphanumeric code without ambiguous 0/O/1/I
create or replace function public.generate_unique_referral_code()
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  v_alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  v_alpha_len constant integer := 32;
  v_candidate text;
  v_attempt integer := 0;
  v_i integer;
  v_hex text;
begin
  loop
    v_attempt := v_attempt + 1;
    v_candidate := '';
    v_hex := replace(gen_random_uuid()::text, '-', '');
    for v_i in 0..7 loop
      v_candidate := v_candidate || substr(
        v_alphabet,
        (('x' || substr(v_hex, v_i * 2 + 1, 2))::bit(8)::int % v_alpha_len) + 1,
        1
      );
    end loop;

    if not exists (
      select 1 from public.profiles where upper(referral_code) = v_candidate
    ) then
      return v_candidate;
    end if;

    if v_attempt >= 25 then
      raise exception 'Could not generate a unique referral code. Please retry.';
    end if;
  end loop;
end;
$$;

revoke execute on function public.generate_unique_referral_code() from public, anon, authenticated;

-- Backfill existing profiles without a referral_code
do $$
declare
  v_row record;
begin
  for v_row in
    select id from public.profiles where referral_code is null or trim(referral_code) = ''
  loop
    update public.profiles
    set referral_code = public.generate_unique_referral_code()
    where id = v_row.id;
  end loop;
end $$;

create unique index if not exists uq_profiles_referral_code
  on public.profiles (upper(referral_code))
  where referral_code is not null;

-- Auto-assign referral_code on new profile creation
create or replace function public.assign_profile_referral_code()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if new.referral_code is null or trim(new.referral_code) = '' then
    new.referral_code := public.generate_unique_referral_code();
  else
    new.referral_code := upper(trim(new.referral_code));
  end if;
  return new;
end;
$$;

drop trigger if exists trg_profiles_assign_referral_code on public.profiles;
create trigger trg_profiles_assign_referral_code
  before insert on public.profiles
  for each row execute function public.assign_profile_referral_code();

-- 2) Shop-level toggle to enable/disable Referral Bonus (default: enabled)
alter table public.businesses
  add column if not exists referral_bonus_enabled boolean not null default true;

-- 3) Extend stamp_transactions.entry_type to allow 'referral_bonus'
do $$
declare
  v_con text;
begin
  for v_con in
    select conname
    from pg_constraint
    where conrelid = 'public.stamp_transactions'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%entry_type%'
  loop
    execute format('alter table public.stamp_transactions drop constraint %I', v_con);
  end loop;

  alter table public.stamp_transactions
    add constraint stamp_transactions_entry_type_check
    check (entry_type in ('stamp', 'reversal', 'referral_bonus'));
end $$;

-- 4) Create public.referrals table
create table if not exists public.referrals (
  id uuid primary key default gen_random_uuid(),
  business_id uuid references public.businesses(id) on delete set null,
  referrer_id uuid not null references public.profiles(id) on delete cascade,
  referred_user_id uuid not null references public.profiles(id) on delete cascade,
  referral_code_used text not null,
  status text not null default 'pending' check (status in ('pending', 'rewarded', 'rejected')),
  created_at timestamptz not null default now(),
  rewarded_at timestamptz,
  constraint referrals_no_self_referral check (referrer_id <> referred_user_id),
  constraint referrals_referred_user_unique unique (referred_user_id)
);

create index if not exists idx_referrals_referrer_status
  on public.referrals (referrer_id, status);

create index if not exists idx_referrals_referred_status
  on public.referrals (referred_user_id, status);

alter table public.referrals enable row level security;

revoke insert, update, delete on public.referrals from public, anon, authenticated;
grant select on public.referrals to authenticated;

drop policy if exists referrals_select_own_or_owner on public.referrals;
create policy referrals_select_own_or_owner on public.referrals
  for select to authenticated
  using (
    referrer_id = auth.uid()
    or referred_user_id = auth.uid()
    or (business_id is not null and public.is_business_owner(business_id))
  );

-- 5) Internal helper: award +1 bonus stamp to a user's active card at p_business_id
--    Creates next cycle if their current card already has reward_unlocked.
create or replace function public._grant_single_referral_bonus_stamp(
  p_business_id uuid,
  p_program public.loyalty_programs,
  p_user_id uuid,
  p_actor_id uuid,
  p_notification_title text,
  p_notification_body text
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_card public.loyalty_cards;
  v_new_count integer;
begin
  select * into v_card
  from public.loyalty_cards
  where customer_id = p_user_id
    and loyalty_program_id = p_program.id
    and status = 'active'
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
      p_program.id,
      p_user_id,
      coalesce((
        select max(cycle_number) + 1
        from public.loyalty_cards
        where customer_id = p_user_id and loyalty_program_id = p_program.id
      ), 1),
      0,
      p_program.threshold,
      p_program.reward_title,
      'active'
    )
    returning * into v_card;
  end if;

  insert into public.stamp_transactions (
    business_id, loyalty_card_id, customer_id, entry_type,
    delta, reason, actor_id
  )
  values (
    p_business_id, v_card.id, p_user_id, 'referral_bonus',
    1, 'Referral bonus (+1 stamp)', p_actor_id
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
    values (p_business_id, v_card.id, p_user_id, v_card.reward_title_snapshot, 'unlocked')
    on conflict (loyalty_card_id) do nothing;
  else
    update public.loyalty_cards
    set stamp_count = v_new_count
    where id = v_card.id;
  end if;

  begin
    insert into public.notification_history (business_id, user_id, category, title, body)
    values (
      p_business_id,
      p_user_id,
      'referral_bonus',
      p_notification_title,
      p_notification_body
    );
  exception when others then
    null;
  end;
end;
$$;

revoke execute on function public._grant_single_referral_bonus_stamp(uuid, public.loyalty_programs, uuid, uuid, text, text) from public, anon, authenticated;

-- 6) Internal helper: called inside approve_stamp_request() and grant_stamp_by_qr()
--    Returns true iff a pending referral was atomically rewarded right now.
create or replace function public._award_pending_referral_bonus(
  p_business_id uuid,
  p_referred_user_id uuid,
  p_actor_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_ref public.referrals;
  v_business public.businesses;
  v_program public.loyalty_programs;
  v_active_stamps integer;
begin
  select * into v_ref
  from public.referrals
  where referred_user_id = p_referred_user_id
    and status = 'pending'
  for update;

  if not found then
    return false;
  end if;

  -- Safety check: block self-referral even if somehow inserted
  if v_ref.referrer_id = v_ref.referred_user_id then
    update public.referrals set status = 'rejected' where id = v_ref.id;
    return false;
  end if;

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found or not coalesce(v_business.referral_bonus_enabled, true) then
    return false;
  end if;

  -- Only reward on the referred user's FIRST non-reversed real visit stamp
  select count(*) into v_active_stamps
  from public.stamp_transactions st
  where st.customer_id = p_referred_user_id
    and st.entry_type = 'stamp'
    and not exists (
      select 1 from public.stamp_transactions rev
      where rev.reversal_of = st.id
    );

  if v_active_stamps <> 1 then
    return false;
  end if;

  select * into v_program
  from public.loyalty_programs
  where business_id = p_business_id
    and is_active = true
  order by version desc
  limit 1;

  if not found then
    return false;
  end if;

  update public.referrals
  set status = 'rewarded',
      business_id = p_business_id,
      rewarded_at = now()
  where id = v_ref.id;

  -- Grant +1 bonus stamp to the referred friend
  perform public._grant_single_referral_bonus_stamp(
    p_business_id,
    v_program,
    v_ref.referred_user_id,
    p_actor_id,
    'Referral bonus unlocked! +1 stamp',
    format('Welcome to %s! You earned +1 referral bonus stamp after your first visit.', v_business.name)
  );

  -- Grant +1 bonus stamp to the referrer
  perform public._grant_single_referral_bonus_stamp(
    p_business_id,
    v_program,
    v_ref.referrer_id,
    p_actor_id,
    'Friend visited! +1 bonus stamp',
    format('Your invited friend completed their first visit at %s. You both earned +1 bonus stamp!', v_business.name)
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    p_actor_id,
    'referral_bonus_awarded',
    'referrals',
    v_ref.id,
    jsonb_build_object(
      'referrer_id', v_ref.referrer_id,
      'referred_user_id', v_ref.referred_user_id,
      'referral_code_used', v_ref.referral_code_used,
      'bonus_stamps_each', 1
    )
  );

  return true;
end;
$$;

revoke execute on function public._award_pending_referral_bonus(uuid, uuid, uuid) from public, anon, authenticated;

-- 7) Client RPC: get caller's referral code, applied status, and invite stats
create or replace function public.get_my_referral_summary()
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_code text;
  v_pending_count integer := 0;
  v_rewarded_count integer := 0;
  v_applied public.referrals;
  v_has_first_stamp boolean := false;
begin
  if v_user_id is null then
    raise exception 'Authentication required.';
  end if;

  select referral_code into v_code
  from public.profiles
  where id = v_user_id;

  if v_code is null or trim(v_code) = '' then
    v_code := public.generate_unique_referral_code();
    update public.profiles
    set referral_code = v_code
    where id = v_user_id;
  end if;

  select
    count(*) filter (where status = 'pending'),
    count(*) filter (where status = 'rewarded')
  into v_pending_count, v_rewarded_count
  from public.referrals
  where referrer_id = v_user_id;

  select * into v_applied
  from public.referrals
  where referred_user_id = v_user_id
  limit 1;

  select exists (
    select 1
    from public.stamp_transactions st
    where st.customer_id = v_user_id
      and st.entry_type = 'stamp'
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
  ) into v_has_first_stamp;

  return jsonb_build_object(
    'referral_code', upper(v_code),
    'pending_count', coalesce(v_pending_count, 0),
    'rewarded_count', coalesce(v_rewarded_count, 0),
    'bonus_stamps_earned', coalesce(v_rewarded_count, 0),
    'has_applied_code', (v_applied.id is not null),
    'applied_code', v_applied.referral_code_used,
    'applied_status', v_applied.status,
    'applied_rewarded_at', v_applied.rewarded_at,
    'has_completed_first_stamp', coalesce(v_has_first_stamp, false),
    'can_apply_code', (v_applied.id is null and not coalesce(v_has_first_stamp, false))
  );
end;
$$;

-- 8) Client RPC: apply a friend's referral code (never awards stamps directly)
create or replace function public.apply_referral_code(
  p_code text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_clean_code text := upper(trim(coalesce(p_code, '')));
  v_referrer_id uuid;
  v_existing public.referrals;
  v_has_first_stamp boolean := false;
begin
  if v_user_id is null then
    raise exception 'Please sign in to apply a referral code.';
  end if;

  if v_clean_code !~ '^[A-Z0-9]{6,8}$' then
    raise exception 'Enter a valid 6 to 8 character referral code.';
  end if;

  select * into v_existing
  from public.referrals
  where referred_user_id = v_user_id
  limit 1;

  if found then
    raise exception 'You have already applied a referral code (%).', v_existing.referral_code_used;
  end if;

  select exists (
    select 1
    from public.stamp_transactions st
    where st.customer_id = v_user_id
      and st.entry_type = 'stamp'
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
  ) into v_has_first_stamp;

  if v_has_first_stamp then
    raise exception 'Referral codes can only be applied before your first approved stamp.';
  end if;

  select id into v_referrer_id
  from public.profiles
  where upper(referral_code) = v_clean_code
  limit 1;

  if not found then
    raise exception 'Referral code not found. Double-check the code and try again.';
  end if;

  if v_referrer_id = v_user_id then
    raise exception 'You cannot use your own referral code.';
  end if;

  insert into public.referrals (
    referrer_id, referred_user_id, referral_code_used, status
  )
  values (
    v_referrer_id, v_user_id, v_clean_code, 'pending'
  );

  return jsonb_build_object(
    'applied_code', v_clean_code,
    'status', 'pending'
  );
exception when unique_violation then
  raise exception 'You have already applied a referral code.';
end;
$$;

-- 9) Integrate atomic referral bonus trigger inside approve_stamp_request()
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
  v_referral_awarded boolean := false;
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

  -- Atomically award pending referral bonus (+1 each) on first approved stamp
  v_referral_awarded := public._award_pending_referral_bonus(
    v_req.business_id,
    v_req.customer_id,
    v_actor
  );

  -- Refresh card state in case referral bonus bumped stamp_count or unlocked reward
  if v_referral_awarded then
    select * into v_card from public.loyalty_cards where id = v_card.id;
    v_new_count := v_card.stamp_count;
    v_reward_unlocked := (v_card.status = 'reward_unlocked');
  end if;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_req.business_id, v_actor, 'approve_stamp_request', 'stamp_requests', v_req.id,
    jsonb_build_object(
      'stamps_granted', v_stamps,
      'stamp_count', v_new_count,
      'reward_unlocked', v_reward_unlocked,
      'referral_bonus_awarded', v_referral_awarded
    )
  );

  return jsonb_build_object(
    'request_id', v_req.id,
    'stamps_granted', v_stamps,
    'stamp_count', least(v_new_count, v_card.threshold_snapshot),
    'threshold', v_card.threshold_snapshot,
    'reward_unlocked', v_reward_unlocked,
    'referral_bonus_awarded', v_referral_awarded
  );
end;
$$;

-- 10) Integrate atomic referral bonus trigger inside grant_stamp_by_qr()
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
  v_referral_awarded boolean := false;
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
        'cooldown_overridden', false,
        'referral_bonus_awarded', false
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

  -- Atomically award pending referral bonus (+1 each) on first approved stamp
  v_referral_awarded := public._award_pending_referral_bonus(
    p_business_id,
    p_customer_id,
    v_actor
  );

  if v_referral_awarded then
    select * into v_card from public.loyalty_cards where id = v_card.id;
    v_new_count := v_card.stamp_count;
    v_reward_unlocked := (v_card.status = 'reward_unlocked');
    v_one_away := (not v_reward_unlocked and (v_card.threshold_snapshot - v_new_count = 1));
  end if;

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
      'cooldown_overridden', v_override_used,
      'referral_bonus_awarded', v_referral_awarded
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
    'referral_bonus_awarded', v_referral_awarded,
    'duplicate', false
  );
end;
$$;

-- Lock down EXECUTE permissions on all public RPCs updated/added in this migration
revoke execute on function public.get_my_referral_summary() from public, anon;
grant execute on function public.get_my_referral_summary() to authenticated;

revoke execute on function public.apply_referral_code(text) from public, anon;
grant execute on function public.apply_referral_code(text) to authenticated;

revoke execute on function public.approve_stamp_request(uuid, numeric, integer) from public, anon;
grant execute on function public.approve_stamp_request(uuid, numeric, integer) to authenticated;

revoke execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) from public, anon;
grant execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) to authenticated;
