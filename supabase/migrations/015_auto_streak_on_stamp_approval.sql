-- =============================================================================
-- Migration 015: Automatic Daily Streak on Stamp Request Approval
-- =============================================================================
-- Fixes a regression where grant_stamp_by_qr() bumped customer_streaks, but
-- approve_stamp_request() (manual stamp approvals) stopped updating streaks.
-- Now EVERY approved stamp (whether QR scan or manual request approval)
-- atomically starts/increments the customer's 24-hour daily streak using
-- Postgres server time now(), preserves referral bonus v2, and notifies the
-- customer. Also backfills active streaks for approved stamps in the last 24h.
-- =============================================================================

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
  v_streak public.customer_streaks;
  v_stamps integer := greatest(1, least(coalesce(p_stamp_count, 1), 10));
  v_new_count integer;
  v_reward_unlocked boolean := false;
  v_referral_status text := 'none';
  v_new_streak integer := 1;
  v_longest integer := 1;
  v_restorable integer := 0;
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

  -- Atomically start or increment the customer's 24h daily streak using server now()
  insert into public.customer_streaks (
    business_id, customer_id, current_streak, longest_streak,
    restorable_streak, free_restores_remaining
  )
  values (v_req.business_id, v_req.customer_id, 0, 0, 0, 3)
  on conflict (business_id, customer_id) do nothing;

  select * into v_streak
  from public.customer_streaks
  where business_id = v_req.business_id
    and customer_id = v_req.customer_id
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

  insert into public.notification_history (business_id, user_id, category, title, body)
  values (
    v_req.business_id,
    v_req.customer_id,
    case when v_reward_unlocked then 'reward_unlocked' else 'stamp_approved' end,
    case when v_reward_unlocked then 'Reward unlocked!' else format('+%s stamp(s) approved', v_stamps) end,
    case when v_reward_unlocked
      then format('You unlocked: %s · Streak %s!', v_card.reward_title_snapshot, v_new_streak)
      else format('You now have %s of %s stamps · Streak %s active!', v_new_count, v_card.threshold_snapshot, v_new_streak)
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
      'current_streak', v_new_streak,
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
    'current_streak', v_new_streak,
    'longest_streak', v_longest,
    'referral_status', v_referral_status,
    'referral_bonus_awarded', (v_referral_status = 'rewarded')
  );
end;
$$;

revoke execute on function public.approve_stamp_request(uuid, numeric, integer) from public, anon;
grant execute on function public.approve_stamp_request(uuid, numeric, integer) to authenticated;

-- Backfill: any customer with an approved stamp transaction in the last 24h
-- whose streak row is missing or stuck at 0 gets their active streak initialized.
insert into public.customer_streaks (
  business_id, customer_id, current_streak, longest_streak,
  restorable_streak, free_restores_remaining, last_approved_at, updated_at
)
select
  st.business_id,
  st.customer_id,
  greatest(1, count(*)::integer) as streak_count,
  greatest(1, count(*)::integer) as longest_count,
  0,
  3,
  max(st.created_at),
  now()
from public.stamp_transactions st
where st.entry_type = 'stamp'
  and st.delta > 0
  and st.created_at >= (now() - interval '24 hours')
group by st.business_id, st.customer_id
on conflict (business_id, customer_id) do update
set current_streak = greatest(public.customer_streaks.current_streak, excluded.current_streak),
    longest_streak = greatest(public.customer_streaks.longest_streak, excluded.longest_streak),
    last_approved_at = greatest(coalesce(public.customer_streaks.last_approved_at, excluded.last_approved_at), excluded.last_approved_at),
    updated_at = now()
where public.customer_streaks.current_streak = 0
   or public.customer_streaks.last_approved_at is null;
