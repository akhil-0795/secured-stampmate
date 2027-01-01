-- ============================================================================
-- StampMate Security Hardening Migration (003)
-- Closes column-level update scope, restricts RPC execute grants to
-- authenticated users, adds idempotency ownership check, revokes direct
-- writes on ledger/audit tables, and adds anti-spam limits.
-- Safe to run on top of 001_stampmate_schema.sql and 002_phase5_*.sql.
-- Does NOT delete any existing data.
-- ============================================================================

-- 1. Defense in depth: explicitly revoke direct write privileges on immutable/RPC-managed tables
revoke insert, update, delete on table public.loyalty_cards from anon, authenticated;
revoke insert, update, delete on table public.stamp_requests from anon, authenticated;
revoke insert, update, delete on table public.stamp_transactions from anon, authenticated;
revoke insert, update, delete on table public.rewards from anon, authenticated;
revoke insert, update, delete on table public.reward_redemptions from anon, authenticated;
revoke insert, update, delete on table public.audit_log from anon, authenticated;

revoke insert, delete on table public.businesses from anon, authenticated;
revoke insert, update, delete on table public.business_members from anon, authenticated;
revoke update, delete on table public.loyalty_programs from anon, authenticated;
revoke insert, delete on table public.profiles from anon, authenticated;
revoke insert, delete on table public.notification_history from anon, authenticated;
revoke insert, update, delete on table public.customer_preferences from anon;

-- 2. Column-level UPDATE restrictions
-- Customers may ONLY mark read_at on their OWN notifications (cannot alter title/body/category)
revoke update on table public.notification_history from anon, authenticated;
grant update (read_at) on table public.notification_history to authenticated;

-- Users may ONLY update display full_name and updated_at on their OWN profile (cannot spoof email)
revoke update on table public.profiles from anon, authenticated;
grant update (full_name, updated_at) on table public.profiles to authenticated;

-- Ensure authenticated role keeps normal updates on businesses (RLS enforces owner-only)
grant update on table public.businesses to authenticated;
grant insert on table public.loyalty_programs to authenticated;
grant insert, update on table public.customer_preferences to authenticated;

-- 3. Harden register_business with max-per-owner spam guard & input validation
create or replace function public.register_business(
  p_name text,
  p_description text default null,
  p_address text default null,
  p_category text default 'Cafe',
  p_phone text default null,
  p_operating_hours text default null
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_business_id uuid;
  v_owned_count integer;
  v_category text;
begin
  if v_user_id is null then
    raise exception 'Authentication required';
  end if;

  if p_name is null or char_length(trim(p_name)) not between 1 and 80 then
    raise exception 'Business name must be between 1 and 80 characters.';
  end if;

  select count(*) into v_owned_count
  from public.business_members
  where user_id = v_user_id and role = 'owner';

  if v_owned_count >= 5 then
    raise exception 'Maximum of 5 businesses per owner account reached.';
  end if;

  v_category := coalesce(nullif(trim(p_category), ''), 'Cafe');
  if v_category not in (
    'Tea stall', 'Restaurant', 'Cafe', 'Hotel',
    'Bakery', 'Juice shop', 'Sweet shop', 'Retail store', 'Other'
  ) then
    v_category := 'Other';
  end if;

  insert into public.businesses (name, description, address, category, phone, operating_hours)
  values (
    trim(p_name),
    nullif(left(trim(coalesce(p_description, '')), 500), ''),
    nullif(left(trim(coalesce(p_address, '')), 300), ''),
    v_category,
    nullif(left(trim(coalesce(p_phone, '')), 30), ''),
    nullif(left(trim(coalesce(p_operating_hours, '')), 120), '')
  )
  returning id into v_business_id;

  insert into public.business_members (business_id, user_id, role)
  values (v_business_id, v_user_id, 'owner');

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id)
  values (v_business_id, v_user_id, 'register_business', 'businesses', v_business_id);

  return v_business_id;
end;
$$;

-- 4. Harden create_stamp_request: bind idempotency key to caller + add anti-spam limits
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
  v_daily_count integer;
begin
  if v_user_id is null then
    raise exception 'Please sign in to request a stamp.';
  end if;

  if char_length(v_key) not between 8 and 100 then
    raise exception 'Invalid request identifier.';
  end if;

  -- Check idempotent retry strictly scoped to the calling user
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
      'expires_at', v_existing.expires_at
    );
  end if;

  select name into v_business_name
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

  -- Expire stale pending requests for this customer & shop
  update public.stamp_requests
  set status = 'expired'
  where business_id = p_business_id
    and customer_id = v_user_id
    and status = 'pending'
    and expires_at <= now();

  -- Reject if an active pending request already exists
  if exists (
    select 1 from public.stamp_requests
    where business_id = p_business_id
      and customer_id = v_user_id
      and status = 'pending'
  ) then
    raise exception 'You already have a pending stamp request at %. Please wait for owner approval.', v_business_name;
  end if;

  -- Anti-spam: 30-second cooldown between consecutive requests at the same shop
  if exists (
    select 1 from public.stamp_requests
    where business_id = p_business_id
      and customer_id = v_user_id
      and created_at >= now() - interval '30 seconds'
  ) then
    raise exception 'Please wait a moment before scanning again at %.', v_business_name;
  end if;

  -- Anti-spam: max 10 requests per customer per shop in 24 hours
  select count(*) into v_daily_count
  from public.stamp_requests
  where business_id = p_business_id
    and customer_id = v_user_id
    and created_at >= now() - interval '24 hours';

  if v_daily_count >= 10 then
    raise exception 'Daily stamp request limit reached for %. Please try again tomorrow.', v_business_name;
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

  -- Get or create the customer's active loyalty card cycle for this program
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
    p_business_id, v_card.id, v_user_id, v_key, 'pending', now() + interval '10 minutes'
  )
  returning * into v_request;

  return jsonb_build_object(
    'id', v_request.id,
    'status', v_request.status,
    'duplicate', false,
    'business_name', v_business_name,
    'expires_at', v_request.expires_at
  );
end;
$$;

-- 5. Restrict SECURITY DEFINER RPC execution strictly to signed-in users
revoke execute on function public.register_business(text, text, text, text, text, text) from public, anon;
revoke execute on function public.create_stamp_request(uuid, text) from public, anon;
revoke execute on function public.approve_stamp_request(uuid, numeric) from public, anon;
revoke execute on function public.reject_stamp_request(uuid, text) from public, anon;
revoke execute on function public.redeem_reward(uuid) from public, anon;
revoke execute on function public.reverse_stamp_transaction(uuid, text) from public, anon;
revoke execute on function public.send_inactive_customer_reminders(uuid, integer) from public, anon;

grant execute on function public.register_business(text, text, text, text, text, text) to authenticated;
grant execute on function public.create_stamp_request(uuid, text) to authenticated;
grant execute on function public.approve_stamp_request(uuid, numeric) to authenticated;
grant execute on function public.reject_stamp_request(uuid, text) to authenticated;
grant execute on function public.redeem_reward(uuid) to authenticated;
grant execute on function public.reverse_stamp_transaction(uuid, text) to authenticated;
grant execute on function public.send_inactive_customer_reminders(uuid, integer) to authenticated;

-- Keep is_business_staff executable for anon/authenticated because public catalog RLS reads loyalty_programs
grant execute on function public.is_business_staff(uuid) to anon, authenticated;
