-- ============================================================================
-- StampMate Migration 012: Profitable Referrer-Only Referral Bonus (Max 4/Month)
-- (Note: 008–011 already exist in this repo, so this migration is numbered 012.
-- Safely upgrades 011_referral_bonus.sql without deleting existing data.)
--
-- Key rules enforced STRICTLY server-side:
--   1. Referrer-ONLY reward: +1 bonus stamp to referrer_id ONLY.
--      The invited friend starts their normal loyalty card (no bonus stamp).
--   2. Strict monthly cap: maximum 4 rewarded referrals per referrer per
--      calendar month using Postgres server time date_trunc('month', now()).
--      Advising lock prevents concurrent scans from bypassing the 4/month cap.
--      Referrals beyond 4/month are marked status = 'capped' (no stamp awarded).
--   3. Shop-scoped uniqueness: one referral per (business_id, referred_user_id).
--   4. Self-referral strictly blocked via DB CHECK constraint + RPC guard.
--   5. Owner ON/OFF toggle: reuses businesses.referral_bonus_enabled (default true).
--
-- Safe to run on top of migrations 001–011. Does not delete existing data.
-- ============================================================================

-- 1) Ensure profile referral_code & businesses.referral_bonus_enabled exist
alter table public.profiles
  add column if not exists referral_code text;

alter table public.businesses
  add column if not exists referral_bonus_enabled boolean not null default true;

-- 2) Ensure referrals table supports 'capped' status and per-shop uniqueness
do $$
declare
  v_con text;
begin
  -- Drop old status check constraint so we can include 'capped'
  for v_con in
    select conname
    from pg_constraint
    where conrelid = 'public.referrals'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%status%'
  loop
    execute format('alter table public.referrals drop constraint %I', v_con);
  end loop;

  alter table public.referrals
    add constraint referrals_status_check
    check (status in ('pending', 'rewarded', 'capped', 'rejected'));

  -- Replace global unique(referred_user_id) with per-shop unique index
  if exists (
    select 1 from pg_constraint
    where conrelid = 'public.referrals'::regclass
      and conname = 'referrals_referred_user_unique'
  ) then
    alter table public.referrals drop constraint referrals_referred_user_unique;
  end if;
end $$;

create unique index if not exists uq_referrals_business_referred_user
  on public.referrals (business_id, referred_user_id)
  where business_id is not null;

create unique index if not exists uq_referrals_global_pending_referred_user
  on public.referrals (referred_user_id)
  where business_id is null;

create index if not exists idx_referrals_referrer_rewarded_month
  on public.referrals (referrer_id, status, rewarded_at desc);

-- Keep direct client writes strictly revoked; RLS allows read of own or shop owner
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

-- 3) Internal server-only helper: award +1 referral bonus stamp to REFERRER ONLY,
--    enforcing 4 rewarded referrals per calendar month using server now().
--    Returns: 'rewarded' | 'capped' | 'none'
create or replace function public._award_pending_referral_bonus_v2(
  p_business_id uuid,
  p_referred_user_id uuid,
  p_actor_id uuid
)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
  v_ref public.referrals;
  v_business public.businesses;
  v_program public.loyalty_programs;
  v_shop_active_stamps integer;
  v_month_rewarded integer;
  v_cap constant integer := 4;
begin
  select * into v_ref
  from public.referrals
  where referred_user_id = p_referred_user_id
    and status = 'pending'
    and (business_id = p_business_id or business_id is null)
  order by case when business_id = p_business_id then 0 else 1 end, created_at asc
  limit 1
  for update;

  if not found then
    return 'none';
  end if;

  -- Block self-referral defensively
  if v_ref.referrer_id = v_ref.referred_user_id then
    update public.referrals set status = 'rejected' where id = v_ref.id;
    return 'none';
  end if;

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found or not coalesce(v_business.referral_bonus_enabled, true) then
    return 'none';
  end if;

  -- Only trigger on the invited friend's FIRST real non-reversed paid stamp at this shop
  select count(*) into v_shop_active_stamps
  from public.stamp_transactions st
  where st.business_id = p_business_id
    and st.customer_id = p_referred_user_id
    and st.entry_type = 'stamp'
    and not exists (
      select 1 from public.stamp_transactions rev
      where rev.reversal_of = st.id
    );

  if v_shop_active_stamps <> 1 then
    return 'none';
  end if;

  -- Serialize cap checks per referrer so concurrent scans cannot bypass 4/month
  perform pg_advisory_xact_lock(hashtext('stampmate_ref_cap_' || v_ref.referrer_id::text));

  select count(*) into v_month_rewarded
  from public.referrals
  where referrer_id = v_ref.referrer_id
    and status = 'rewarded'
    and rewarded_at >= date_trunc('month', now());

  if v_month_rewarded >= v_cap then
    update public.referrals
    set status = 'capped',
        business_id = p_business_id
    where id = v_ref.id;

    begin
      insert into public.notification_history (business_id, user_id, category, title, body)
      values (
        p_business_id,
        v_ref.referrer_id,
        'referral_bonus',
        'Monthly referral limit reached',
        format('A friend visited %s, and you already earned the max %s/4 referral bonus stamps this month.', v_business.name, v_cap)
      );
    exception when others then
      null;
    end;

    insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
    values (
      p_business_id,
      p_actor_id,
      'referral_bonus_capped',
      'referrals',
      v_ref.id,
      jsonb_build_object(
        'referrer_id', v_ref.referrer_id,
        'referred_user_id', v_ref.referred_user_id,
        'monthly_rewarded', v_month_rewarded,
        'monthly_cap', v_cap
      )
    );

    return 'capped';
  end if;

  select * into v_program
  from public.loyalty_programs
  where business_id = p_business_id
    and is_active = true
  order by version desc
  limit 1;

  if not found then
    return 'none';
  end if;

  update public.referrals
  set status = 'rewarded',
      business_id = p_business_id,
      rewarded_at = now()
  where id = v_ref.id;

  -- Referrer-ONLY bonus stamp (+1). The invited friend keeps only their normal stamp.
  perform public._grant_single_referral_bonus_stamp(
    p_business_id,
    v_program,
    v_ref.referrer_id,
    p_actor_id,
    'Friend visited! +1 bonus stamp',
    format(
      'Your invited friend completed their first visit at %s! You earned +1 referral bonus stamp (%s/%s this month).',
      v_business.name,
      v_month_rewarded + 1,
      v_cap
    )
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
      'reward_mode', 'referrer_only',
      'bonus_stamps_referrer', 1,
      'monthly_rewarded', v_month_rewarded + 1,
      'monthly_cap', v_cap
    )
  );

  return 'rewarded';
end;
$$;

revoke execute on function public._award_pending_referral_bonus_v2(uuid, uuid, uuid) from public, anon, authenticated;

-- Keep legacy 011 helper pointing to v2 logic defensively
create or replace function public._award_pending_referral_bonus(
  p_business_id uuid,
  p_referred_user_id uuid,
  p_actor_id uuid
)
returns boolean
language sql
security definer
set search_path = public
as $$
  select public._award_pending_referral_bonus_v2(p_business_id, p_referred_user_id, p_actor_id) = 'rewarded';
$$;

revoke execute on function public._award_pending_referral_bonus(uuid, uuid, uuid) from public, anon, authenticated;

-- 4) Client RPC: get caller's referral code, monthly cap progress (x/4), and shop status
drop function if exists public.get_my_referral_summary();
drop function if exists public.get_my_referral_summary(uuid);

create or replace function public.get_my_referral_summary(
  p_business_id uuid default null
)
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
  v_capped_count integer := 0;
  v_month_rewarded integer := 0;
  v_cap constant integer := 4;
  v_applied public.referrals;
  v_has_first_stamp boolean := false;
  v_shop_enabled boolean := true;
  v_shop_name text := '';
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

  if p_business_id is not null then
    select name, coalesce(referral_bonus_enabled, true)
    into v_shop_name, v_shop_enabled
    from public.businesses
    where id = p_business_id;
  end if;

  select
    count(*) filter (where status = 'pending'),
    count(*) filter (where status = 'rewarded'),
    count(*) filter (where status = 'capped'),
    count(*) filter (where status = 'rewarded' and rewarded_at >= date_trunc('month', now()))
  into v_pending_count, v_rewarded_count, v_capped_count, v_month_rewarded
  from public.referrals
  where referrer_id = v_user_id;

  select * into v_applied
  from public.referrals
  where referred_user_id = v_user_id
    and (
      p_business_id is null
      or business_id = p_business_id
      or business_id is null
    )
  order by case when p_business_id is not null and business_id = p_business_id then 0 else 1 end, created_at desc
  limit 1;

  select exists (
    select 1
    from public.stamp_transactions st
    where st.customer_id = v_user_id
      and st.entry_type = 'stamp'
      and (p_business_id is null or st.business_id = p_business_id)
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
  ) into v_has_first_stamp;

  return jsonb_build_object(
    'referral_code', upper(v_code),
    'business_id', p_business_id,
    'business_name', coalesce(v_shop_name, ''),
    'shop_referrals_enabled', coalesce(v_shop_enabled, true),
    'monthly_cap', v_cap,
    'monthly_rewarded_count', coalesce(v_month_rewarded, 0),
    'pending_count', coalesce(v_pending_count, 0),
    'rewarded_count', coalesce(v_rewarded_count, 0),
    'capped_count', coalesce(v_capped_count, 0),
    'bonus_stamps_earned', coalesce(v_rewarded_count, 0),
    'has_applied_code', (v_applied.id is not null),
    'applied_code', v_applied.referral_code_used,
    'applied_status', v_applied.status,
    'applied_rewarded_at', v_applied.rewarded_at,
    'has_completed_first_stamp', coalesce(v_has_first_stamp, false),
    'can_apply_code', (
      coalesce(v_shop_enabled, true)
      and v_applied.id is null
      and not coalesce(v_has_first_stamp, false)
    )
  );
end;
$$;

-- 5) Client RPC: apply a friend's referral code for a shop (never awards stamps directly)
drop function if exists public.apply_referral_code(text);
drop function if exists public.apply_referral_code(text, uuid);

create or replace function public.apply_referral_code(
  p_code text,
  p_business_id uuid default null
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
  v_business public.businesses;
  v_existing public.referrals;
  v_has_first_stamp boolean := false;
begin
  if v_user_id is null then
    raise exception 'Please sign in to apply a referral code.';
  end if;

  if v_clean_code !~ '^[A-Z0-9]{6,8}$' then
    raise exception 'Enter a valid 6 to 8 character referral code.';
  end if;

  if p_business_id is not null then
    select * into v_business
    from public.businesses
    where id = p_business_id;

    if not found then
      raise exception 'Selected shop not found.';
    end if;

    if not coalesce(v_business.referral_bonus_enabled, true) then
      raise exception 'Referrals are currently paused for %.', v_business.name;
    end if;
  end if;

  select * into v_existing
  from public.referrals
  where referred_user_id = v_user_id
    and (
      (p_business_id is not null and business_id = p_business_id)
      or (p_business_id is null and business_id is null)
    )
  limit 1;

  if found then
    raise exception 'You have already applied a referral code (%).', v_existing.referral_code_used;
  end if;

  select exists (
    select 1
    from public.stamp_transactions st
    where st.customer_id = v_user_id
      and st.entry_type = 'stamp'
      and (p_business_id is null or st.business_id = p_business_id)
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
  ) into v_has_first_stamp;

  if v_has_first_stamp then
    raise exception 'Referral codes can only be applied before your first approved stamp at this shop.';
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
    business_id, referrer_id, referred_user_id, referral_code_used, status
  )
  values (
    p_business_id, v_referrer_id, v_user_id, v_clean_code, 'pending'
  );

  return jsonb_build_object(
    'applied_code', v_clean_code,
    'business_id', p_business_id,
    'status', 'pending'
  );
exception when unique_violation then
  raise exception 'You have already applied a referral code for this shop.';
end;
$$;

-- 6) Update approve_stamp_request() to return referral_status ('rewarded' | 'capped' | 'none')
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
  v_referral_status text := 'none';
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

  -- Referrer-only atomic bonus (+1 to referrer, max 4/month)
  v_referral_status := public._award_pending_referral_bonus_v2(
    v_req.business_id,
    v_req.customer_id,
    v_actor
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_req.business_id, v_actor, 'approve_stamp_request', 'stamp_requests', v_req.id,
    jsonb_build_object(
      'stamps_granted', v_stamps,
      'stamp_count', v_new_count,
      'reward_unlocked', v_reward_unlocked,
      'referral_status', v_referral_status,
      'referral_bonus_awarded', (v_referral_status = 'rewarded')
    )
  );

  return jsonb_build_object(
    'request_id', v_req.id,
    'stamps_granted', v_stamps,
    'stamp_count', least(v_new_count, v_card.threshold_snapshot),
    'threshold', v_card.threshold_snapshot,
    'reward_unlocked', v_reward_unlocked,
    'referral_status', v_referral_status,
    'referral_bonus_awarded', (v_referral_status = 'rewarded')
  );
end;
$$;

-- 7) Update grant_stamp_by_qr() to return referral_status ('rewarded' | 'capped' | 'none')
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
  v_referral_status text := 'none';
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
        'referral_status', 'none',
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

  insert into public.stamp_requests (
    business_id, loyalty_card_id, customer_id, idempotency_key,
    status, confirmed_spend, reviewed_by, reviewed_at, expires_at
  )
  values (
    p_business_id, v_card.id, p_customer_id, v_key,
    'approved', p_confirmed_spend, v_actor, now(), now() + interval '1 minute'
  )
  returning id into v_request_id;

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

  -- Referrer-only atomic bonus (+1 to referrer, max 4/month)
  v_referral_status := public._award_pending_referral_bonus_v2(
    p_business_id,
    p_customer_id,
    v_actor
  );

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
      'referral_status', v_referral_status,
      'referral_bonus_awarded', (v_referral_status = 'rewarded')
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
    'referral_status', v_referral_status,
    'referral_bonus_awarded', (v_referral_status = 'rewarded'),
    'duplicate', false
  );
end;
$$;

revoke execute on function public.get_my_referral_summary(uuid) from public, anon;
grant execute on function public.get_my_referral_summary(uuid) to authenticated;

revoke execute on function public.apply_referral_code(text, uuid) from public, anon;
grant execute on function public.apply_referral_code(text, uuid) to authenticated;

revoke execute on function public.approve_stamp_request(uuid, numeric, integer) from public, anon;
grant execute on function public.approve_stamp_request(uuid, numeric, integer) to authenticated;

revoke execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) from public, anon;
grant execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) to authenticated;
