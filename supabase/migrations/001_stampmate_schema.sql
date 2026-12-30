-- ============================================================================
-- StampMate Phase 2 & Phase 3 PostgreSQL Schema (Supabase)
-- Complete normalized tables, Row Level Security (RLS), indexes, triggers,
-- and atomic SECURITY DEFINER RPC functions.
-- Run this script once in Supabase Dashboard -> SQL Editor.
-- ============================================================================

create extension if not exists pgcrypto;

-- ----------------------------------------------------------------------------
-- 1. Core Tables
-- ----------------------------------------------------------------------------

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  full_name text not null default '',
  email text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.businesses (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(trim(name)) between 1 and 80),
  description text,
  address text,
  category text not null default 'Cafe'
    check (category in (
      'Tea stall', 'Restaurant', 'Cafe', 'Hotel',
      'Bakery', 'Juice shop', 'Sweet shop', 'Retail store', 'Other'
    )),
  phone text,
  operating_hours text,
  inactive_reminder_days integer not null default 15
    check (inactive_reminder_days between 1 and 180),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.business_members (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  role text not null check (role in ('owner', 'staff')),
  created_at timestamptz not null default now(),
  unique (business_id, user_id)
);

create table if not exists public.loyalty_programs (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  version integer not null check (version >= 1),
  title text not null check (char_length(trim(title)) between 1 and 120),
  rule_type text not null default 'stamps' check (rule_type in ('stamps', 'spend')),
  threshold integer not null check (threshold between 1 and 30),
  min_spend_amount numeric(10, 2) check (min_spend_amount is null or min_spend_amount > 0),
  reward_title text not null check (char_length(trim(reward_title)) between 1 and 60),
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  unique (business_id, version)
);

create table if not exists public.loyalty_cards (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  loyalty_program_id uuid not null references public.loyalty_programs(id) on delete restrict,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  cycle_number integer not null default 1 check (cycle_number >= 1),
  stamp_count integer not null default 0 check (stamp_count >= 0),
  threshold_snapshot integer not null check (threshold_snapshot between 1 and 30),
  reward_title_snapshot text not null,
  status text not null default 'active' check (status in ('active', 'reward_unlocked', 'completed')),
  created_at timestamptz not null default now(),
  completed_at timestamptz,
  unique (customer_id, loyalty_program_id, cycle_number)
);

create table if not exists public.stamp_requests (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  loyalty_card_id uuid not null references public.loyalty_cards(id) on delete cascade,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  idempotency_key text not null unique check (char_length(idempotency_key) between 8 and 100),
  status text not null default 'pending'
    check (status in ('pending', 'approved', 'rejected', 'expired')),
  confirmed_spend numeric(10, 2) check (confirmed_spend is null or confirmed_spend >= 0),
  rejection_reason text,
  reviewed_by uuid references public.profiles(id) on delete set null,
  reviewed_at timestamptz,
  expires_at timestamptz not null default (now() + interval '10 minutes'),
  created_at timestamptz not null default now()
);

-- At most ONE pending request per customer per business at any time.
create unique index if not exists idx_one_pending_request_per_customer_shop
  on public.stamp_requests (customer_id, business_id)
  where status = 'pending';

-- Append-only ledger of approved stamps and reversals (never deleted/overwritten).
create table if not exists public.stamp_transactions (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  loyalty_card_id uuid not null references public.loyalty_cards(id) on delete cascade,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  stamp_request_id uuid unique references public.stamp_requests(id) on delete set null,
  entry_type text not null check (entry_type in ('stamp', 'reversal')),
  delta integer not null check (delta in (1, -1)),
  reversal_of uuid references public.stamp_transactions(id) on delete restrict,
  reason text,
  actor_id uuid not null references public.profiles(id) on delete restrict,
  created_at timestamptz not null default now()
);

create table if not exists public.rewards (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  loyalty_card_id uuid not null unique references public.loyalty_cards(id) on delete cascade,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  reward_title text not null,
  status text not null default 'unlocked' check (status in ('unlocked', 'redeemed')),
  unlocked_at timestamptz not null default now(),
  redeemed_at timestamptz
);

-- Unique constraint on reward_id mathematically prevents double redemption.
create table if not exists public.reward_redemptions (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  reward_id uuid not null unique references public.rewards(id) on delete restrict,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  confirmed_by uuid not null references public.profiles(id) on delete restrict,
  redeemed_at timestamptz not null default now()
);

create table if not exists public.customer_preferences (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  push_enabled boolean not null default true,
  nearby_reminders_enabled boolean not null default false,
  inactive_reminders_enabled boolean not null default true,
  updated_at timestamptz not null default now()
);

create table if not exists public.notification_history (
  id uuid primary key default gen_random_uuid(),
  business_id uuid references public.businesses(id) on delete set null,
  user_id uuid not null references public.profiles(id) on delete cascade,
  category text not null,
  title text not null,
  body text not null,
  created_at timestamptz not null default now()
);

create table if not exists public.audit_log (
  id uuid primary key default gen_random_uuid(),
  business_id uuid references public.businesses(id) on delete set null,
  actor_id uuid references public.profiles(id) on delete set null,
  action text not null,
  target_table text not null,
  target_id uuid,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

-- Upgrade guards for existing Phase 2 tables (preserves existing data)
do $$
begin
  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'business_members' and column_name = 'profile_id'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'business_members' and column_name = 'user_id'
  ) then
    alter table public.business_members rename column profile_id to user_id;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'customer_preferences' and column_name = 'profile_id'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'customer_preferences' and column_name = 'user_id'
  ) then
    alter table public.customer_preferences rename column profile_id to user_id;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'notification_history' and column_name = 'profile_id'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'notification_history' and column_name = 'user_id'
  ) then
    alter table public.notification_history rename column profile_id to user_id;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'businesses' and column_name = 'created_by'
  ) then
    alter table public.businesses alter column created_by drop not null;
    alter table public.businesses alter column created_by set default auth.uid();
  end if;
  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'program_id'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'loyalty_program_id'
  ) then
    alter table public.loyalty_cards rename column program_id to loyalty_program_id;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'profile_id'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'customer_id'
  ) then
    alter table public.loyalty_cards rename column profile_id to customer_id;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'stamps_count'
  ) and not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'loyalty_cards' and column_name = 'stamp_count'
  ) then
    alter table public.loyalty_cards rename column stamps_count to stamp_count;
  end if;

  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'audit_log' and column_name = 'details'
  ) then
    alter table public.audit_log alter column details set default '{}'::jsonb;
  end if;
end $$;

alter table public.profiles add column if not exists updated_at timestamptz not null default now();
alter table public.businesses add column if not exists category text not null default 'Cafe';
alter table public.businesses add column if not exists phone text;
alter table public.businesses add column if not exists operating_hours text;
alter table public.businesses add column if not exists inactive_reminder_days integer not null default 15;
alter table public.businesses add column if not exists updated_at timestamptz not null default now();
alter table public.loyalty_programs add column if not exists min_spend_amount numeric(10, 2);
alter table public.loyalty_cards add column if not exists threshold_snapshot integer not null default 10;
alter table public.loyalty_cards add column if not exists reward_title_snapshot text not null default 'Reward';
alter table public.loyalty_cards add column if not exists completed_at timestamptz;
alter table public.customer_preferences add column if not exists push_enabled boolean not null default true;
alter table public.customer_preferences add column if not exists nearby_reminders_enabled boolean not null default false;
alter table public.customer_preferences add column if not exists inactive_reminders_enabled boolean not null default true;
alter table public.notification_history add column if not exists business_id uuid references public.businesses(id) on delete set null;
alter table public.notification_history add column if not exists category text not null default 'general';
alter table public.audit_log add column if not exists target_table text not null default 'legacy';
alter table public.audit_log add column if not exists target_id uuid;

-- Backfill snapshot fields on any pre-existing loyalty_cards rows from their loyalty_programs
update public.loyalty_cards lc
set threshold_snapshot = lp.threshold,
    reward_title_snapshot = lp.reward_title
from public.loyalty_programs lp
where lc.loyalty_program_id = lp.id
  and lc.reward_title_snapshot = 'Reward';

-- ----------------------------------------------------------------------------
-- 2. Performance Indexes
-- ----------------------------------------------------------------------------

create index if not exists idx_business_members_user on public.business_members (user_id);
create index if not exists idx_programs_business_active on public.loyalty_programs (business_id, is_active, version desc);
create index if not exists idx_cards_customer on public.loyalty_cards (customer_id, created_at desc);
create index if not exists idx_cards_business on public.loyalty_cards (business_id, customer_id);
create index if not exists idx_requests_business_status on public.stamp_requests (business_id, status, created_at desc);
create index if not exists idx_requests_customer on public.stamp_requests (customer_id, created_at desc);
create index if not exists idx_transactions_customer on public.stamp_transactions (customer_id, created_at desc);
create index if not exists idx_transactions_business on public.stamp_transactions (business_id, created_at desc);
create index if not exists idx_rewards_business_status on public.rewards (business_id, status);
create index if not exists idx_rewards_customer on public.rewards (customer_id, status);

-- ----------------------------------------------------------------------------
-- 3. Auth Profile Sync Trigger
-- ----------------------------------------------------------------------------

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (id, full_name, email)
  values (
    new.id,
    coalesce(nullif(trim(new.raw_user_meta_data->>'full_name'), ''), split_part(coalesce(new.email, ''), '@', 1)),
    new.email
  )
  on conflict (id) do nothing;

  insert into public.customer_preferences (user_id)
  values (new.id)
  on conflict (user_id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Helper: check if caller is owner/staff of a business
create or replace function public.is_business_staff(p_business_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.business_members bm
    where bm.business_id = p_business_id
      and bm.user_id = auth.uid()
      and bm.role in ('owner', 'staff')
  );
$$;

-- ----------------------------------------------------------------------------
-- 4. Row Level Security (RLS)
-- ----------------------------------------------------------------------------

alter table public.profiles enable row level security;
alter table public.businesses enable row level security;
alter table public.business_members enable row level security;
alter table public.loyalty_programs enable row level security;
alter table public.loyalty_cards enable row level security;
alter table public.stamp_requests enable row level security;
alter table public.stamp_transactions enable row level security;
alter table public.rewards enable row level security;
alter table public.reward_redemptions enable row level security;
alter table public.customer_preferences enable row level security;
alter table public.notification_history enable row level security;
alter table public.audit_log enable row level security;

-- Profiles: users read/update their own; staff can read profiles of customers in their business
drop policy if exists profiles_select_self on public.profiles;
create policy profiles_select_self on public.profiles
  for select using (
    id = auth.uid()
    or exists (
      select 1 from public.loyalty_cards lc
      join public.business_members bm on bm.business_id = lc.business_id
      where lc.customer_id = profiles.id and bm.user_id = auth.uid()
    )
  );
drop policy if exists profiles_update_self on public.profiles;
create policy profiles_update_self on public.profiles
  for update using (id = auth.uid()) with check (id = auth.uid());

-- Businesses: public catalog read; updates only via owner RPC / policy
drop policy if exists businesses_select_all on public.businesses;
create policy businesses_select_all on public.businesses
  for select using (true);
drop policy if exists businesses_update_owner on public.businesses;
create policy businesses_update_owner on public.businesses
  for update using (
    exists (
      select 1 from public.business_members bm
      where bm.business_id = businesses.id and bm.user_id = auth.uid() and bm.role = 'owner'
    )
  );

-- Business members: users see only their own memberships
drop policy if exists business_members_select_own on public.business_members;
create policy business_members_select_own on public.business_members
  for select using (user_id = auth.uid() or public.is_business_staff(business_id));

-- Loyalty programs: anyone can read active offers; staff can read all versions and insert new versions
drop policy if exists programs_select on public.loyalty_programs;
create policy programs_select on public.loyalty_programs
  for select using (is_active = true or public.is_business_staff(business_id));
drop policy if exists programs_insert_owner on public.loyalty_programs;
create policy programs_insert_owner on public.loyalty_programs
  for insert with check (
    exists (
      select 1 from public.business_members bm
      where bm.business_id = loyalty_programs.business_id
        and bm.user_id = auth.uid()
        and bm.role = 'owner'
    )
  );

-- Loyalty cards: read-only to customer or shop staff (mutations ONLY inside RPCs)
drop policy if exists cards_select on public.loyalty_cards;
create policy cards_select on public.loyalty_cards
  for select using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- Stamp requests: read-only to customer or shop staff (mutations ONLY inside RPCs)
drop policy if exists requests_select on public.stamp_requests;
create policy requests_select on public.stamp_requests
  for select using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- Stamp transactions: append-only, read-only to customer or shop staff
drop policy if exists transactions_select on public.stamp_transactions;
create policy transactions_select on public.stamp_transactions
  for select using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- Rewards: read-only to customer or shop staff
drop policy if exists rewards_select on public.rewards;
create policy rewards_select on public.rewards
  for select using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- Reward redemptions: read-only to customer or shop staff
drop policy if exists redemptions_select on public.reward_redemptions;
create policy redemptions_select on public.reward_redemptions
  for select using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- Customer preferences: self only
drop policy if exists prefs_self on public.customer_preferences;
create policy prefs_self on public.customer_preferences
  for all using (user_id = auth.uid()) with check (user_id = auth.uid());

-- Notifications: self only
drop policy if exists notifications_select_self on public.notification_history;
create policy notifications_select_self on public.notification_history
  for select using (user_id = auth.uid());

-- Audit log: business staff only
drop policy if exists audit_select_staff on public.audit_log;
create policy audit_select_staff on public.audit_log
  for select using (business_id is not null and public.is_business_staff(business_id));

-- ----------------------------------------------------------------------------
-- 5. Atomic SECURITY DEFINER RPC Functions
-- ----------------------------------------------------------------------------

-- 5a. Register a new business & assign caller as owner atomically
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
begin
  if v_user_id is null then
    raise exception 'Authentication required';
  end if;
  if p_name is null or char_length(trim(p_name)) = 0 then
    raise exception 'Business name is required';
  end if;

  insert into public.businesses (name, description, address, category, phone, operating_hours)
  values (
    trim(p_name),
    nullif(trim(coalesce(p_description, '')), ''),
    nullif(trim(coalesce(p_address, '')), ''),
    coalesce(nullif(trim(p_category), ''), 'Cafe'),
    nullif(trim(coalesce(p_phone, '')), ''),
    nullif(trim(coalesce(p_operating_hours, '')), '')
  )
  returning id into v_business_id;

  insert into public.business_members (business_id, user_id, role)
  values (v_business_id, v_user_id, 'owner');

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id)
  values (v_business_id, v_user_id, 'register_business', 'businesses', v_business_id);

  return v_business_id;
end;
$$;

-- 5b. Create a short-lived, idempotent stamp request from a scanned shop QR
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
  v_existing public.stamp_requests;
  v_program public.loyalty_programs;
  v_card public.loyalty_cards;
  v_request public.stamp_requests;
  v_business_name text;
begin
  if v_user_id is null then
    raise exception 'Please sign in to request a stamp.';
  end if;

  if p_idempotency_key is null or char_length(trim(p_idempotency_key)) < 8 then
    raise exception 'Invalid request identifier.';
  end if;

  -- Check idempotent retry first
  select * into v_existing
  from public.stamp_requests
  where idempotency_key = trim(p_idempotency_key);

  if found then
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
    p_business_id, v_card.id, v_user_id, trim(p_idempotency_key), 'pending', now() + interval '10 minutes'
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

-- 5c. Atomically approve a pending stamp request (locks row, prevents self-approval & double approval)
create or replace function public.approve_stamp_request(
  p_request_id uuid,
  p_confirmed_spend numeric default null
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
  v_new_count integer;
  v_reward_unlocked boolean := false;
begin
  if v_actor is null then
    raise exception 'Authentication required';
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
    entry_type, delta, actor_id
  )
  values (
    v_req.business_id, v_card.id, v_req.customer_id, v_req.id,
    'stamp', 1, v_actor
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
    case when v_reward_unlocked then 'Reward unlocked!' else 'Stamp approved' end,
    case when v_reward_unlocked
      then format('You unlocked: %s', v_card.reward_title_snapshot)
      else format('You now have %s of %s stamps.', v_new_count, v_card.threshold_snapshot)
    end
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_req.business_id, v_actor, 'approve_stamp_request', 'stamp_requests', v_req.id,
    jsonb_build_object('stamp_count', v_new_count, 'reward_unlocked', v_reward_unlocked)
  );

  return jsonb_build_object(
    'request_id', v_req.id,
    'stamp_count', least(v_new_count, v_card.threshold_snapshot),
    'threshold', v_card.threshold_snapshot,
    'reward_unlocked', v_reward_unlocked
  );
end;
$$;

-- 5d. Atomically reject a pending stamp request
create or replace function public.reject_stamp_request(
  p_request_id uuid,
  p_reason text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_req public.stamp_requests;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;

  select * into v_req
  from public.stamp_requests
  where id = p_request_id
  for update;

  if not found then
    raise exception 'Stamp request not found.';
  end if;

  if not public.is_business_staff(v_req.business_id) then
    raise exception 'Only authorized staff of this shop can reject requests.';
  end if;

  if v_req.customer_id = v_actor then
    raise exception 'You cannot reject your own stamp request.';
  end if;

  if v_req.status <> 'pending' then
    raise exception 'This request has already been processed (status: %).', v_req.status;
  end if;

  update public.stamp_requests
  set status = 'rejected',
      rejection_reason = nullif(trim(coalesce(p_reason, '')), ''),
      reviewed_by = v_actor,
      reviewed_at = now()
  where id = v_req.id;

  insert into public.notification_history (business_id, user_id, category, title, body)
  values (
    v_req.business_id,
    v_req.customer_id,
    'stamp_rejected',
    'Stamp request declined',
    coalesce(nullif(trim(coalesce(p_reason, '')), ''), 'The shop owner could not verify this purchase.')
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id)
  values (v_req.business_id, v_actor, 'reject_stamp_request', 'stamp_requests', v_req.id);

  return jsonb_build_object('request_id', v_req.id, 'status', 'rejected');
end;
$$;

-- 5e. Atomically redeem an unlocked reward and start a fresh cycle (free item never adds a stamp)
create or replace function public.redeem_reward(
  p_reward_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_reward public.rewards;
  v_old_card public.loyalty_cards;
  v_active_program public.loyalty_programs;
  v_next_card_id uuid;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;

  select * into v_reward
  from public.rewards
  where id = p_reward_id
  for update;

  if not found then
    raise exception 'Reward not found.';
  end if;

  if not public.is_business_staff(v_reward.business_id) then
    raise exception 'Only authorized staff of this shop can confirm redemptions.';
  end if;

  if v_reward.customer_id = v_actor then
    raise exception 'You cannot redeem your own reward.';
  end if;

  if v_reward.status <> 'unlocked' then
    raise exception 'This reward has already been redeemed.';
  end if;

  insert into public.reward_redemptions (business_id, reward_id, customer_id, confirmed_by)
  values (v_reward.business_id, v_reward.id, v_reward.customer_id, v_actor);

  update public.rewards
  set status = 'redeemed',
      redeemed_at = now()
  where id = v_reward.id;

  select * into v_old_card
  from public.loyalty_cards
  where id = v_reward.loyalty_card_id
  for update;

  update public.loyalty_cards
  set status = 'completed',
      completed_at = now()
  where id = v_old_card.id;

  -- Start a fresh cycle (0 stamps) using the latest active program for this shop
  select * into v_active_program
  from public.loyalty_programs
  where business_id = v_reward.business_id and is_active = true
  order by version desc
  limit 1;

  if found then
    insert into public.loyalty_cards (
      business_id, loyalty_program_id, customer_id,
      cycle_number, stamp_count, threshold_snapshot, reward_title_snapshot, status
    )
    values (
      v_reward.business_id,
      v_active_program.id,
      v_reward.customer_id,
      coalesce((
        select max(cycle_number) + 1
        from public.loyalty_cards
        where customer_id = v_reward.customer_id and loyalty_program_id = v_active_program.id
      ), 1),
      0,
      v_active_program.threshold,
      v_active_program.reward_title,
      'active'
    )
    returning id into v_next_card_id;
  end if;

  insert into public.notification_history (business_id, user_id, category, title, body)
  values (
    v_reward.business_id,
    v_reward.customer_id,
    'reward_redeemed',
    'Reward redeemed',
    format('Enjoy your %s! A new loyalty cycle has started.', v_reward.reward_title)
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_reward.business_id, v_actor, 'redeem_reward', 'rewards', v_reward.id,
    jsonb_build_object('next_card_id', v_next_card_id)
  );

  return jsonb_build_object(
    'reward_id', v_reward.id,
    'status', 'redeemed',
    'next_card_id', v_next_card_id
  );
end;
$$;

-- 5f. Append-only reversal (owner only, preserves full audit trail)
create or replace function public.reverse_stamp_transaction(
  p_transaction_id uuid,
  p_reason text
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_orig public.stamp_transactions;
  v_rev_id uuid;
  v_new_count integer;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;
  if p_reason is null or char_length(trim(p_reason)) < 3 then
    raise exception 'Please provide a reason for the correction.';
  end if;

  select * into v_orig
  from public.stamp_transactions
  where id = p_transaction_id;

  if not found or v_orig.entry_type <> 'stamp' then
    raise exception 'Stamp transaction not found.';
  end if;

  if not exists (
    select 1 from public.business_members
    where business_id = v_orig.business_id and user_id = v_actor and role = 'owner'
  ) then
    raise exception 'Only the business owner can reverse a stamp.';
  end if;

  if exists (
    select 1 from public.stamp_transactions where reversal_of = p_transaction_id
  ) then
    raise exception 'This transaction has already been reversed.';
  end if;

  insert into public.stamp_transactions (
    business_id, loyalty_card_id, customer_id, entry_type, delta, reversal_of, reason, actor_id
  )
  values (
    v_orig.business_id, v_orig.loyalty_card_id, v_orig.customer_id,
    'reversal', -1, v_orig.id, trim(p_reason), v_actor
  )
  returning id into v_rev_id;

  select greatest(0, coalesce(sum(delta), 0)) into v_new_count
  from public.stamp_transactions
  where loyalty_card_id = v_orig.loyalty_card_id;

  update public.loyalty_cards
  set stamp_count = v_new_count
  where id = v_orig.loyalty_card_id and status = 'active';

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_orig.business_id, v_actor, 'reverse_stamp_transaction', 'stamp_transactions', v_orig.id,
    jsonb_build_object('reversal_id', v_rev_id, 'reason', trim(p_reason))
  );

  return v_rev_id;
end;
$$;
