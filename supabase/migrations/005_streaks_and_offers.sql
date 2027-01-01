-- ============================================================================
-- StampMate Phase 7 Migration (Supabase)
-- Daily Customer Streaks (24h expiry, owner approval, 3 free restorations)
-- and Shop Offers & Festival Specials.
-- Safe to run on top of 001–004. Does not delete any existing data.
-- ============================================================================

-- 1) Customer streaks per shop
create table if not exists public.customer_streaks (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  customer_id uuid not null references auth.users(id) on delete cascade,
  current_streak integer not null default 0 check (current_streak >= 0),
  longest_streak integer not null default 0 check (longest_streak >= 0),
  restorable_streak integer not null default 0 check (restorable_streak >= 0),
  free_restores_remaining integer not null default 3 check (free_restores_remaining between 0 and 3),
  last_approved_at timestamptz,
  updated_at timestamptz not null default now(),
  unique (business_id, customer_id)
);

create index if not exists idx_customer_streaks_customer
  on public.customer_streaks (customer_id, updated_at desc);

create index if not exists idx_customer_streaks_business
  on public.customer_streaks (business_id, current_streak desc);

alter table public.customer_streaks enable row level security;

drop policy if exists customer_streaks_select_own on public.customer_streaks;
create policy customer_streaks_select_own on public.customer_streaks
  for select
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

revoke insert, update, delete on public.customer_streaks from public, anon, authenticated;
grant select on public.customer_streaks to authenticated;

-- 2) Streak check-in requests (customer requests -> owner approves/rejects)
create table if not exists public.streak_requests (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  customer_id uuid not null references auth.users(id) on delete cascade,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  reviewed_by uuid references auth.users(id),
  reviewed_at timestamptz,
  created_at timestamptz not null default now()
);

create index if not exists idx_streak_requests_business_status
  on public.streak_requests (business_id, status, created_at desc);

create index if not exists idx_streak_requests_customer
  on public.streak_requests (customer_id, created_at desc);

alter table public.streak_requests enable row level security;

drop policy if exists streak_requests_select_own_or_staff on public.streak_requests;
create policy streak_requests_select_own_or_staff on public.streak_requests
  for select
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

revoke insert, update, delete on public.streak_requests from public, anon, authenticated;
grant select on public.streak_requests to authenticated;

-- 3) Shop offers & festival specials
create table if not exists public.shop_offers (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  offer_type text not null default 'offer' check (offer_type in ('offer', 'festival')),
  title text not null check (char_length(trim(title)) between 1 and 80),
  badge_text text,
  description text,
  valid_until text,
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

create index if not exists idx_shop_offers_business_active
  on public.shop_offers (business_id, is_active, created_at desc);

alter table public.shop_offers enable row level security;

drop policy if exists shop_offers_select_public on public.shop_offers;
create policy shop_offers_select_public on public.shop_offers
  for select
  using (is_active = true or public.is_business_staff(business_id));

drop policy if exists shop_offers_insert_staff on public.shop_offers;
create policy shop_offers_insert_staff on public.shop_offers
  for insert
  with check (public.is_business_staff(business_id));

drop policy if exists shop_offers_update_staff on public.shop_offers;
create policy shop_offers_update_staff on public.shop_offers
  for update
  using (public.is_business_staff(business_id))
  with check (public.is_business_staff(business_id));

drop policy if exists shop_offers_delete_staff on public.shop_offers;
create policy shop_offers_delete_staff on public.shop_offers
  for delete
  using (public.is_business_staff(business_id));

grant select on public.shop_offers to anon, authenticated;
grant insert, update, delete on public.shop_offers to authenticated;

-- 4) RPC: Customer requests a streak check-in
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
  v_business public.businesses;
  v_existing public.streak_requests;
  v_created public.streak_requests;
begin
  if v_customer is null then
    raise exception 'Authentication required.';
  end if;

  select * into v_business
  from public.businesses
  where id = p_business_id;

  if not found then
    raise exception 'Shop not found.';
  end if;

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
      'business_name', v_business.name
    );
  end if;

  insert into public.streak_requests (business_id, customer_id, status)
  values (p_business_id, v_customer, 'pending')
  returning * into v_created;

  return jsonb_build_object(
    'id', v_created.id,
    'status', v_created.status,
    'duplicate', false,
    'business_name', v_business.name
  );
end;
$$;

-- 5) RPC: Owner approves a streak request (enforces 24h expiry atomically)
create or replace function public.approve_streak_request(
  p_request_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_req public.streak_requests;
  v_business public.businesses;
  v_streak public.customer_streaks;
  v_new_streak integer;
  v_restorable integer;
  v_longest integer;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  select * into v_req
  from public.streak_requests
  where id = p_request_id
  for update;

  if not found then
    raise exception 'Streak request not found.';
  end if;

  if not public.is_business_staff(v_req.business_id) then
    raise exception 'Only authorized staff of this shop can approve streak requests.';
  end if;

  if v_req.status <> 'pending' then
    raise exception 'This streak request has already been processed.';
  end if;

  select * into v_business from public.businesses where id = v_req.business_id;

  insert into public.customer_streaks (business_id, customer_id, current_streak, longest_streak, restorable_streak, free_restores_remaining)
  values (v_req.business_id, v_req.customer_id, 0, 0, 0, 3)
  on conflict (business_id, customer_id) do nothing;

  select * into v_streak
  from public.customer_streaks
  where business_id = v_req.business_id
    and customer_id = v_req.customer_id
  for update;

  if v_streak.last_approved_at is not null and (now() - v_streak.last_approved_at) <= interval '24 hours' then
    v_new_streak := v_streak.current_streak + 1;
    v_restorable := v_streak.restorable_streak;
  else
    -- Expired (>24h) or first-ever streak: save prior count for possible restore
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

  update public.streak_requests
  set status = 'approved',
      reviewed_by = v_actor,
      reviewed_at = now()
  where id = v_req.id;

  begin
    insert into public.notification_history (user_id, business_id, category, title, body)
    values (
      v_req.customer_id,
      v_req.business_id,
      'streak',
      'Streak kept alive!',
      format('Your streak at %s is now %s! Visit within 24 hours to keep the fire burning.', coalesce(v_business.name, 'your shop'), v_new_streak)
    );
  exception when others then
    null;
  end;

  return jsonb_build_object(
    'request_id', v_req.id,
    'current_streak', v_new_streak,
    'longest_streak', v_longest
  );
end;
$$;

-- 6) RPC: Owner rejects a streak request
create or replace function public.reject_streak_request(
  p_request_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_req public.streak_requests;
  v_business public.businesses;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  select * into v_req
  from public.streak_requests
  where id = p_request_id
  for update;

  if not found then
    raise exception 'Streak request not found.';
  end if;

  if not public.is_business_staff(v_req.business_id) then
    raise exception 'Only authorized staff of this shop can reject streak requests.';
  end if;

  if v_req.status <> 'pending' then
    raise exception 'This streak request has already been processed.';
  end if;

  select * into v_business from public.businesses where id = v_req.business_id;

  update public.streak_requests
  set status = 'rejected',
      reviewed_by = v_actor,
      reviewed_at = now()
  where id = v_req.id;

  begin
    insert into public.notification_history (user_id, business_id, category, title, body)
    values (
      v_req.customer_id,
      v_req.business_id,
      'streak',
      'Streak request declined',
      format('Your streak request at %s was not approved this time.', coalesce(v_business.name, 'your shop'))
    );
  exception when others then
    null;
  end;

  return jsonb_build_object('request_id', v_req.id, 'status', 'rejected');
end;
$$;

-- 7) RPC: Customer restores an expired streak using one of 3 free restores
create or replace function public.restore_streak(
  p_business_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_customer uuid := auth.uid();
  v_streak public.customer_streaks;
  v_is_expired boolean;
  v_restore_value integer;
begin
  if v_customer is null then
    raise exception 'Authentication required.';
  end if;

  select * into v_streak
  from public.customer_streaks
  where business_id = p_business_id
    and customer_id = v_customer
  for update;

  if not found then
    raise exception 'No streak found for this shop yet.';
  end if;

  v_is_expired := v_streak.current_streak = 0
    or v_streak.last_approved_at is null
    or (now() - v_streak.last_approved_at) > interval '24 hours';

  if not v_is_expired then
    raise exception 'Your streak is still active right now.';
  end if;

  v_restore_value := case
    when v_streak.current_streak > 0 and v_streak.last_approved_at < now() - interval '24 hours'
      then v_streak.current_streak
    else v_streak.restorable_streak
  end;

  if v_restore_value <= 0 then
    raise exception 'There is no broken streak to restore yet.';
  end if;

  if v_streak.free_restores_remaining <= 0 then
    raise exception 'NO_FREE_RESTORES_LEFT';
  end if;

  update public.customer_streaks
  set current_streak = v_restore_value,
      restorable_streak = 0,
      free_restores_remaining = v_streak.free_restores_remaining - 1,
      last_approved_at = now(),
      updated_at = now()
  where id = v_streak.id;

  return jsonb_build_object(
    'restored', true,
    'current_streak', v_restore_value,
    'free_restores_remaining', v_streak.free_restores_remaining - 1
  );
end;
$$;

revoke execute on function public.request_streak_checkin(uuid) from public, anon;
revoke execute on function public.approve_streak_request(uuid) from public, anon;
revoke execute on function public.reject_streak_request(uuid) from public, anon;
revoke execute on function public.restore_streak(uuid) from public, anon;

grant execute on function public.request_streak_checkin(uuid) to authenticated;
grant execute on function public.approve_streak_request(uuid) to authenticated;
grant execute on function public.reject_streak_request(uuid) to authenticated;
grant execute on function public.restore_streak(uuid) to authenticated;
