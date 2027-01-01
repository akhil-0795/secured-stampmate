-- ============================================================================
-- StampMate Migration 007 (Supabase Security Advisor Fixes)
-- Eliminates all anon_security_definer_function_executable warnings safely
-- without breaking public Discover / Offers preview, revokes direct RPC
-- execution on trigger functions, and blocks staff self-approval on streaks.
-- Safe to run on top of 001–006. Does not delete any data.
-- ============================================================================

-- 1) Trigger functions should NEVER be callable directly via REST/RPC by anyone
--    (Postgres triggers continue to fire automatically.)
do $$
begin
  if to_regprocedure('public.handle_new_user()') is not null then
    revoke execute on function public.handle_new_user() from public, anon, authenticated;
  end if;

  if to_regprocedure('public.rls_auto_enable()') is not null then
    revoke execute on function public.rls_auto_enable() from public, anon, authenticated;
  end if;
end $$;

-- 2) Scope staff-checking RLS policies to `authenticated` so `anon` never
--    needs EXECUTE permission on public.is_business_staff(uuid)
drop policy if exists programs_select on public.loyalty_programs;
drop policy if exists programs_select_anon on public.loyalty_programs;
drop policy if exists programs_select_authenticated on public.loyalty_programs;
create policy programs_select_anon on public.loyalty_programs
  for select to anon
  using (is_active = true);
create policy programs_select_authenticated on public.loyalty_programs
  for select to authenticated
  using (is_active = true or public.is_business_staff(business_id));

drop policy if exists shop_offers_select_public on public.shop_offers;
drop policy if exists shop_offers_select_anon on public.shop_offers;
drop policy if exists shop_offers_select_authenticated on public.shop_offers;
create policy shop_offers_select_anon on public.shop_offers
  for select to anon
  using (is_active = true);
create policy shop_offers_select_authenticated on public.shop_offers
  for select to authenticated
  using (is_active = true or public.is_business_staff(business_id));

drop policy if exists shop_offers_insert_staff on public.shop_offers;
create policy shop_offers_insert_staff on public.shop_offers
  for insert to authenticated
  with check (public.is_business_staff(business_id));

drop policy if exists shop_offers_update_staff on public.shop_offers;
create policy shop_offers_update_staff on public.shop_offers
  for update to authenticated
  using (public.is_business_staff(business_id))
  with check (public.is_business_staff(business_id));

drop policy if exists shop_offers_delete_staff on public.shop_offers;
create policy shop_offers_delete_staff on public.shop_offers
  for delete to authenticated
  using (public.is_business_staff(business_id));

drop policy if exists business_members_select_own on public.business_members;
create policy business_members_select_own on public.business_members
  for select to authenticated
  using (user_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists cards_select on public.loyalty_cards;
create policy cards_select on public.loyalty_cards
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists requests_select on public.stamp_requests;
create policy requests_select on public.stamp_requests
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists transactions_select on public.stamp_transactions;
create policy transactions_select on public.stamp_transactions
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists rewards_select on public.rewards;
create policy rewards_select on public.rewards
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists redemptions_select on public.reward_redemptions;
create policy redemptions_select on public.reward_redemptions
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists audit_select_staff on public.audit_log;
create policy audit_select_staff on public.audit_log
  for select to authenticated
  using (business_id is not null and public.is_business_staff(business_id));

drop policy if exists customer_streaks_select_own on public.customer_streaks;
create policy customer_streaks_select_own on public.customer_streaks
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

drop policy if exists streak_requests_select_own_or_staff on public.streak_requests;
create policy streak_requests_select_own_or_staff on public.streak_requests
  for select to authenticated
  using (customer_id = auth.uid() or public.is_business_staff(business_id));

-- 3) Revoke anon access on RLS helper functions (keep authenticated access)
do $$
begin
  if to_regprocedure('public.is_business_staff(uuid)') is not null then
    revoke execute on function public.is_business_staff(uuid) from public, anon;
    grant execute on function public.is_business_staff(uuid) to authenticated;
  end if;

  if to_regprocedure('public.is_business_member(uuid)') is not null then
    revoke execute on function public.is_business_member(uuid) from public, anon;
    grant execute on function public.is_business_member(uuid) to authenticated;
  end if;
end $$;

-- 4) Block owners/staff from approving their own streak check-in at their own shop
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

  if v_req.customer_id = v_actor then
    raise exception 'You cannot approve your own streak request.';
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

revoke execute on function public.approve_streak_request(uuid) from public, anon;
grant execute on function public.approve_streak_request(uuid) to authenticated;
