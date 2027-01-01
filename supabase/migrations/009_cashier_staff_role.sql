-- ============================================================================
-- StampMate Migration 009: Cashier / Staff Role & Least-Privilege RLS
-- (Note: 007_security_advisor_fixes.sql and 008_reverse_batch_stamps.sql
-- already exist in this repo, so this migration is numbered 009.)
--
-- Extends public.business_members with role = 'cashier', is_active, and
-- display_name so shop owners can delegate counter stamp & streak approvals
-- without granting access to offers, cooldowns, loyalty rules, rewards
-- redemption, stamp reversals, audit logs, customer lists, or staff settings.
--
-- Safe to run on top of migrations 001–008. Does not delete existing data.
-- ============================================================================

-- 1) Extend public.business_members with cashier role, active flag, display name
alter table public.business_members
  add column if not exists is_active boolean not null default true,
  add column if not exists display_name text;

do $$
declare
  v_con text;
begin
  for v_con in
    select conname
    from pg_constraint
    where conrelid = 'public.business_members'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%role%'
  loop
    execute format('alter table public.business_members drop constraint %I', v_con);
  end loop;

  alter table public.business_members
    add constraint business_members_role_check
    check (role in ('owner', 'cashier', 'staff'));
end $$;

create index if not exists idx_business_members_business_role_active
  on public.business_members (business_id, role, is_active);

-- Ensure direct table mutations on memberships remain blocked for clients;
-- all cashier additions, toggles, and removals go through audited owner RPCs.
revoke insert, update, delete on public.business_members from public, anon, authenticated;
grant select on public.business_members to authenticated;

-- 2) Authoritative role helper functions (require is_active = true)
create or replace function public.is_business_owner(p_business_id uuid)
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
      and bm.role = 'owner'
      and bm.is_active = true
  );
$$;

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
      and bm.role in ('owner', 'cashier', 'staff')
      and bm.is_active = true
  );
$$;

revoke execute on function public.is_business_owner(uuid) from public, anon;
grant execute on function public.is_business_owner(uuid) to authenticated;

revoke execute on function public.is_business_staff(uuid) from public, anon;
grant execute on function public.is_business_staff(uuid) to authenticated;

-- Helper for minimal pending-request profile & program reads by active cashiers
create or replace function public.can_staff_view_pending_card(p_card_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.stamp_requests sr
    where sr.loyalty_card_id = p_card_id
      and sr.status = 'pending'
      and public.is_business_staff(sr.business_id)
  );
$$;

revoke execute on function public.can_staff_view_pending_card(uuid) from public, anon;
grant execute on function public.can_staff_view_pending_card(uuid) to authenticated;

-- 3) Tighten RLS policies across all shop tables

-- Profiles: self; owners see customers in their shop; active cashiers see ONLY
-- customers who currently have a pending stamp or streak request at their shop.
drop policy if exists profiles_select_self on public.profiles;
create policy profiles_select_self on public.profiles
  for select to authenticated
  using (
    id = auth.uid()
    or exists (
      select 1 from public.loyalty_cards lc
      where lc.customer_id = profiles.id
        and public.is_business_owner(lc.business_id)
    )
    or exists (
      select 1 from public.stamp_requests sr
      where sr.customer_id = profiles.id
        and sr.status = 'pending'
        and public.is_business_staff(sr.business_id)
    )
    or exists (
      select 1 from public.streak_requests stkr
      where stkr.customer_id = profiles.id
        and stkr.status = 'pending'
        and public.is_business_staff(stkr.business_id)
    )
  );

-- Businesses: catalog read stays public; updates (profile, cooldown, settings) OWNER ONLY.
drop policy if exists businesses_update_owner on public.businesses;
create policy businesses_update_owner on public.businesses
  for update to authenticated
  using (public.is_business_owner(id))
  with check (public.is_business_owner(id));

-- Business members: users see their own rows; owners see their shop's roster.
drop policy if exists business_members_select_own on public.business_members;
create policy business_members_select_own on public.business_members
  for select to authenticated
  using (user_id = auth.uid() or public.is_business_owner(business_id));

-- Loyalty programs: public active rules; owners see all versions & insert new ones.
-- Active cashiers can read a program referenced by a pending stamp request card
-- so spend-based minimum purchase prompts render properly.
drop policy if exists programs_select on public.loyalty_programs;
drop policy if exists programs_select_anon on public.loyalty_programs;
drop policy if exists programs_select_authenticated on public.loyalty_programs;
create policy programs_select_anon on public.loyalty_programs
  for select to anon
  using (is_active = true);
create policy programs_select_authenticated on public.loyalty_programs
  for select to authenticated
  using (
    is_active = true
    or public.is_business_owner(business_id)
    or exists (
      select 1
      from public.loyalty_cards lc
      join public.stamp_requests sr on sr.loyalty_card_id = lc.id
      where lc.loyalty_program_id = loyalty_programs.id
        and sr.status = 'pending'
        and public.is_business_staff(sr.business_id)
    )
  );

drop policy if exists programs_insert_owner on public.loyalty_programs;
create policy programs_insert_owner on public.loyalty_programs
  for insert to authenticated
  with check (public.is_business_owner(business_id));

-- Shop offers & festival specials: ONLY owners can read drafts or create/edit/delete.
drop policy if exists shop_offers_select_public on public.shop_offers;
drop policy if exists shop_offers_select_anon on public.shop_offers;
drop policy if exists shop_offers_select_authenticated on public.shop_offers;
create policy shop_offers_select_anon on public.shop_offers
  for select to anon
  using (is_active = true);
create policy shop_offers_select_authenticated on public.shop_offers
  for select to authenticated
  using (is_active = true or public.is_business_owner(business_id));

drop policy if exists shop_offers_insert_staff on public.shop_offers;
drop policy if exists shop_offers_insert_owner on public.shop_offers;
create policy shop_offers_insert_owner on public.shop_offers
  for insert to authenticated
  with check (public.is_business_owner(business_id));

drop policy if exists shop_offers_update_staff on public.shop_offers;
drop policy if exists shop_offers_update_owner on public.shop_offers;
create policy shop_offers_update_owner on public.shop_offers
  for update to authenticated
  using (public.is_business_owner(business_id))
  with check (public.is_business_owner(business_id));

drop policy if exists shop_offers_delete_staff on public.shop_offers;
drop policy if exists shop_offers_delete_owner on public.shop_offers;
create policy shop_offers_delete_owner on public.shop_offers
  for delete to authenticated
  using (public.is_business_owner(business_id));

-- Stamp requests: customers see own; owners see all for shop; active cashiers see PENDING ONLY.
drop policy if exists requests_select on public.stamp_requests;
create policy requests_select on public.stamp_requests
  for select to authenticated
  using (
    customer_id = auth.uid()
    or public.is_business_owner(business_id)
    or (status = 'pending' and public.is_business_staff(business_id))
  );

-- Streak requests: customers see own; owners see all for shop; active cashiers see PENDING ONLY.
drop policy if exists streak_requests_select_own_or_staff on public.streak_requests;
create policy streak_requests_select_own_or_staff on public.streak_requests
  for select to authenticated
  using (
    customer_id = auth.uid()
    or public.is_business_owner(business_id)
    or (status = 'pending' and public.is_business_staff(business_id))
  );

-- Loyalty cards: customers see own; owners see shop roster; active cashiers see ONLY cards
-- attached to a pending stamp request (needed for spend-rule lookup in the request queue).
drop policy if exists cards_select on public.loyalty_cards;
create policy cards_select on public.loyalty_cards
  for select to authenticated
  using (
    customer_id = auth.uid()
    or public.is_business_owner(business_id)
    or public.can_staff_view_pending_card(id)
  );

-- Stamp transactions, rewards, redemptions, streaks, audit log: OWNER ONLY (+ customer self).
-- Cashiers are strictly blocked from viewing full ledgers, customer streaks, or audit trails.
drop policy if exists transactions_select on public.stamp_transactions;
create policy transactions_select on public.stamp_transactions
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_owner(business_id));

drop policy if exists rewards_select on public.rewards;
create policy rewards_select on public.rewards
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_owner(business_id));

drop policy if exists redemptions_select on public.reward_redemptions;
create policy redemptions_select on public.reward_redemptions
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_owner(business_id));

drop policy if exists customer_streaks_select_own on public.customer_streaks;
create policy customer_streaks_select_own on public.customer_streaks
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_owner(business_id));

drop policy if exists audit_select_staff on public.audit_log;
drop policy if exists audit_select_owner on public.audit_log;
create policy audit_select_owner on public.audit_log
  for select to authenticated
  using (business_id is not null and public.is_business_owner(business_id));

-- 4) Lock owner-only RPCs to active owners (cashiers can approve/reject requests only)

-- 4a. Inactive-customer reminders: owner only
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

  if not public.is_business_owner(p_business_id) then
    raise exception 'Only the business owner can send inactive-customer reminders.';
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
    if exists (
      select 1 from public.customer_preferences cp
      where cp.user_id = v_rec.customer_id
        and cp.inactive_reminders_enabled = false
    ) then
      v_skipped := v_skipped + 1;
      continue;
    end if;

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

-- 4b. Reward redemption: owner only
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

  if not public.is_business_owner(v_reward.business_id) then
    raise exception 'Only the business owner can redeem rewards.';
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

-- 4c. Stamp reversal: preserve batch-safe 008 logic and require active owner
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
  v_card public.loyalty_cards;
  v_reward public.rewards;
  v_rev_id uuid;
  v_new_count integer;
begin
  if v_actor is null then
    raise exception 'Authentication required';
  end if;

  if p_reason is null or char_length(trim(p_reason)) < 3 then
    raise exception 'Please provide a reason for the correction (at least 3 characters).';
  end if;

  select * into v_orig
  from public.stamp_transactions
  where id = p_transaction_id
  for update;

  if not found or v_orig.entry_type <> 'stamp' then
    raise exception 'Stamp transaction not found.';
  end if;

  if not public.is_business_owner(v_orig.business_id) then
    raise exception 'Only the business owner can reverse a stamp.';
  end if;

  if exists (
    select 1 from public.stamp_transactions
    where reversal_of = p_transaction_id
  ) then
    raise exception 'This stamp approval has already been reversed.';
  end if;

  select * into v_card
  from public.loyalty_cards
  where id = v_orig.loyalty_card_id
  for update;

  if not found then
    raise exception 'Associated loyalty card not found.';
  end if;

  if v_card.status = 'completed' then
    raise exception 'Cannot undo: the reward for this card has already been redeemed.';
  end if;

  select * into v_reward
  from public.rewards
  where loyalty_card_id = v_card.id
  for update;

  if found and v_reward.status = 'redeemed' then
    raise exception 'Cannot undo: the reward for this card has already been redeemed.';
  end if;

  insert into public.stamp_transactions (
    business_id, loyalty_card_id, customer_id, entry_type,
    delta, reversal_of, reason, actor_id
  )
  values (
    v_orig.business_id,
    v_orig.loyalty_card_id,
    v_orig.customer_id,
    'reversal',
    -v_orig.delta,
    v_orig.id,
    left(trim(p_reason), 200),
    v_actor
  )
  returning id into v_rev_id;

  select greatest(0, coalesce(sum(delta), 0)) into v_new_count
  from public.stamp_transactions
  where loyalty_card_id = v_card.id;

  if v_card.status = 'reward_unlocked' and v_new_count < v_card.threshold_snapshot then
    delete from public.rewards
    where loyalty_card_id = v_card.id
      and status = 'unlocked';

    update public.loyalty_cards
    set stamp_count = v_new_count,
        status = 'active'
    where id = v_card.id;
  else
    update public.loyalty_cards
    set stamp_count = least(v_new_count, v_card.threshold_snapshot)
    where id = v_card.id;
  end if;

  insert into public.notification_history (business_id, user_id, category, title, body)
  values (
    v_orig.business_id,
    v_orig.customer_id,
    'stamp_reversed',
    format('Stamp adjustment (-%s)', v_orig.delta),
    format(
      'An approval of %s stamp(s) was reversed. Reason: %s. Current balance: %s/%s.',
      v_orig.delta,
      left(trim(p_reason), 120),
      least(v_new_count, v_card.threshold_snapshot),
      v_card.threshold_snapshot
    )
  );

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    v_orig.business_id,
    v_actor,
    'reverse_stamp_transaction',
    'stamp_transactions',
    v_orig.id,
    jsonb_build_object(
      'reversal_id', v_rev_id,
      'stamps_reversed', v_orig.delta,
      'new_stamp_count', least(v_new_count, v_card.threshold_snapshot),
      'reason', left(trim(p_reason), 200)
    )
  );

  return v_rev_id;
end;
$$;

-- 4d. Block self-rejection on streak requests too for consistency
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

  if v_req.customer_id = v_actor then
    raise exception 'You cannot reject your own streak request.';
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

-- 5) Staff & Cashier Management RPCs

-- 5a. Fetch caller's active business memberships (owner takes precedence)
create or replace function public.get_my_business_memberships()
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_user_id uuid := auth.uid();
  v_result jsonb;
begin
  if v_user_id is null then
    raise exception 'Authentication required.';
  end if;

  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'business_id', bm.business_id,
        'business_name', b.name,
        'role', bm.role,
        'is_active', bm.is_active,
        'display_name', bm.display_name,
        'created_at', bm.created_at
      )
      order by case when bm.role = 'owner' then 0 else 1 end, bm.created_at desc
    ),
    '[]'::jsonb
  )
  into v_result
  from public.business_members bm
  join public.businesses b on b.id = bm.business_id
  where bm.user_id = v_user_id
    and bm.is_active = true;

  return v_result;
end;
$$;

-- 5b. Owner-only: list cashiers/staff for a shop
create or replace function public.get_shop_staff(
  p_business_id uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_result jsonb;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_owner(p_business_id) then
    raise exception 'Only the business owner can view shop staff.';
  end if;

  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id', bm.id,
        'business_id', bm.business_id,
        'user_id', bm.user_id,
        'email', coalesce(p.email, ''),
        'full_name', coalesce(nullif(trim(p.full_name), ''), split_part(coalesce(p.email, ''), '@', 1)),
        'display_name', bm.display_name,
        'role', bm.role,
        'is_active', bm.is_active,
        'created_at', bm.created_at
      )
      order by bm.is_active desc, bm.created_at desc
    ),
    '[]'::jsonb
  )
  into v_result
  from public.business_members bm
  left join public.profiles p on p.id = bm.user_id
  where bm.business_id = p_business_id
    and bm.role in ('cashier', 'staff');

  return v_result;
end;
$$;

-- 5c. Owner-only: add (or re-activate) a cashier by registered email address
create or replace function public.add_shop_cashier(
  p_business_id uuid,
  p_email text,
  p_display_name text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_email text := lower(trim(coalesce(p_email, '')));
  v_display text := nullif(left(trim(coalesce(p_display_name, '')), 60), '');
  v_target_id uuid;
  v_target_email text;
  v_target_name text;
  v_existing public.business_members;
  v_member public.business_members;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_owner(p_business_id) then
    raise exception 'Only the business owner can add cashiers.';
  end if;

  if char_length(v_email) < 5 or position('@' in v_email) <= 1 then
    raise exception 'Enter a valid email address for the cashier.';
  end if;

  select p.id, coalesce(p.email, v_email), coalesce(nullif(trim(p.full_name), ''), split_part(coalesce(p.email, v_email), '@', 1))
  into v_target_id, v_target_email, v_target_name
  from public.profiles p
  where lower(coalesce(p.email, '')) = v_email
  limit 1;

  if v_target_id is null then
    select u.id, coalesce(u.email, v_email), coalesce(nullif(trim(u.raw_user_meta_data->>'full_name'), ''), split_part(coalesce(u.email, v_email), '@', 1))
    into v_target_id, v_target_email, v_target_name
    from auth.users u
    where lower(coalesce(u.email, '')) = v_email
    limit 1;
  end if;

  if v_target_id is null then
    raise exception 'No StampMate account found for %. Ask the cashier to sign up in StampMate first, then add their email here.', v_email;
  end if;

  if v_target_id = v_actor then
    raise exception 'You are already the owner of this shop.';
  end if;

  select * into v_existing
  from public.business_members
  where business_id = p_business_id
    and user_id = v_target_id
  for update;

  if found and v_existing.role = 'owner' then
    raise exception 'That user is already an owner of this shop.';
  end if;

  insert into public.business_members (business_id, user_id, role, is_active, display_name)
  values (p_business_id, v_target_id, 'cashier', true, v_display)
  on conflict (business_id, user_id) do update
    set role = 'cashier',
        is_active = true,
        display_name = coalesce(excluded.display_name, public.business_members.display_name)
  returning * into v_member;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    v_actor,
    'add_shop_cashier',
    'business_members',
    v_member.id,
    jsonb_build_object('cashier_user_id', v_target_id, 'display_name', v_member.display_name)
  );

  return jsonb_build_object(
    'id', v_member.id,
    'business_id', v_member.business_id,
    'user_id', v_member.user_id,
    'email', v_target_email,
    'full_name', v_target_name,
    'display_name', v_member.display_name,
    'role', v_member.role,
    'is_active', v_member.is_active,
    'created_at', v_member.created_at
  );
end;
$$;

-- 5d. Owner-only: enable or immediately deactivate a cashier
create or replace function public.set_shop_cashier_active(
  p_business_id uuid,
  p_cashier_user_id uuid,
  p_is_active boolean
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_member public.business_members;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_owner(p_business_id) then
    raise exception 'Only the business owner can update cashier access.';
  end if;

  select * into v_member
  from public.business_members
  where business_id = p_business_id
    and user_id = p_cashier_user_id
  for update;

  if not found or v_member.role = 'owner' then
    raise exception 'Cashier member not found.';
  end if;

  update public.business_members
  set is_active = coalesce(p_is_active, false)
  where id = v_member.id;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    v_actor,
    'set_shop_cashier_active',
    'business_members',
    v_member.id,
    jsonb_build_object('cashier_user_id', p_cashier_user_id, 'is_active', coalesce(p_is_active, false))
  );

  return jsonb_build_object(
    'user_id', p_cashier_user_id,
    'is_active', coalesce(p_is_active, false)
  );
end;
$$;

-- 5e. Owner-only: remove a cashier from the shop immediately
create or replace function public.remove_shop_cashier(
  p_business_id uuid,
  p_cashier_user_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_member public.business_members;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_owner(p_business_id) then
    raise exception 'Only the business owner can remove cashiers.';
  end if;

  select * into v_member
  from public.business_members
  where business_id = p_business_id
    and user_id = p_cashier_user_id
  for update;

  if not found or v_member.role = 'owner' then
    raise exception 'Cashier member not found.';
  end if;

  delete from public.business_members
  where id = v_member.id;

  insert into public.audit_log (business_id, actor_id, action, target_table, target_id, details)
  values (
    p_business_id,
    v_actor,
    'remove_shop_cashier',
    'business_members',
    v_member.id,
    jsonb_build_object('cashier_user_id', p_cashier_user_id)
  );

  return jsonb_build_object('user_id', p_cashier_user_id, 'removed', true);
end;
$$;

-- Lock down EXECUTE grants on all RPCs updated/added in this migration
revoke execute on function public.send_inactive_customer_reminders(uuid, integer) from public, anon;
grant execute on function public.send_inactive_customer_reminders(uuid, integer) to authenticated;

revoke execute on function public.redeem_reward(uuid) from public, anon;
grant execute on function public.redeem_reward(uuid) to authenticated;

revoke execute on function public.reverse_stamp_transaction(uuid, text) from public, anon;
grant execute on function public.reverse_stamp_transaction(uuid, text) to authenticated;

revoke execute on function public.reject_streak_request(uuid) from public, anon;
grant execute on function public.reject_streak_request(uuid) to authenticated;

revoke execute on function public.get_my_business_memberships() from public, anon;
grant execute on function public.get_my_business_memberships() to authenticated;

revoke execute on function public.get_shop_staff(uuid) from public, anon;
grant execute on function public.get_shop_staff(uuid) to authenticated;

revoke execute on function public.add_shop_cashier(uuid, text, text) from public, anon;
grant execute on function public.add_shop_cashier(uuid, text, text) to authenticated;

revoke execute on function public.set_shop_cashier_active(uuid, uuid, boolean) from public, anon;
grant execute on function public.set_shop_cashier_active(uuid, uuid, boolean) to authenticated;

revoke execute on function public.remove_shop_cashier(uuid, uuid) from public, anon;
grant execute on function public.remove_shop_cashier(uuid, uuid) to authenticated;
