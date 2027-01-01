-- ============================================================================
-- StampMate Migration 013: Owner Dashboard Analytics RPC
-- (Note: 011_referral_bonus.sql and 012_referral_bonus_v2.sql already exist
-- in this repo, so this migration is numbered 013 to avoid overwriting them.
-- Also note: StampMate records counter events in public.audit_log rather than
-- a separate stamp_activity_log table, so recent_activity reads directly from
-- public.audit_log joined with member roles and profile names.)
--
-- Adds ONE owner-only SECURITY DEFINER RPC:
--   public.get_owner_dashboard_stats(p_shop_id uuid)
--
-- Security guarantees:
--   - ONLY an authenticated active OWNER of p_shop_id may execute this RPC
--     (enforced server-side via public.is_business_owner(p_shop_id)).
--   - Cashiers, staff, and customers are strictly blocked at the DB level.
--   - All date windows use authoritative Postgres server time (now()).
--   - Safe to run on top of migrations 001–012. Does not modify existing data.
-- ============================================================================

-- Fast read indexes for dashboard analytics
create index if not exists idx_audit_log_business_created
  on public.audit_log (business_id, created_at desc);

create index if not exists idx_rewards_business_redeemed_at
  on public.rewards (business_id, redeemed_at desc)
  where status = 'redeemed';

create or replace function public.get_owner_dashboard_stats(
  p_shop_id uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_today_start timestamptz := date_trunc('day', now());
  v_month_start timestamptz := date_trunc('month', now());
  v_stamps_today integer := 0;
  v_rewards_redeemed_today integer := 0;
  v_new_customers_today integer := 0;
  v_one_stamp_away_count integer := 0;
  v_active_streaks_count integer := 0;
  v_referrals_rewarded_this_month integer := 0;
  v_last_7_days_stamps jsonb := '[]'::jsonb;
  v_recent_activity jsonb := '[]'::jsonb;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if p_shop_id is null then
    raise exception 'Shop ID is required.';
  end if;

  -- Strictly block cashiers, staff, and customers at the database level.
  if not public.is_business_owner(p_shop_id) then
    raise exception 'Only the shop owner can view dashboard analytics.';
  end if;

  -- 1) Total non-reversed stamps granted today (includes batch stamps + QR scans)
  select coalesce(sum(st.delta), 0)::integer
  into v_stamps_today
  from public.stamp_transactions st
  where st.business_id = p_shop_id
    and st.entry_type = 'stamp'
    and st.created_at >= v_today_start
    and not exists (
      select 1 from public.stamp_transactions rev
      where rev.reversal_of = st.id
    );

  -- 2) Rewards redeemed today
  select count(*)::integer
  into v_rewards_redeemed_today
  from public.rewards r
  where r.business_id = p_shop_id
    and r.status = 'redeemed'
    and r.redeemed_at is not null
    and r.redeemed_at >= v_today_start;

  -- 3) Distinct customers who received their FIRST non-reversed stamp at this shop today
  select count(*)::integer
  into v_new_customers_today
  from (
    select st.customer_id
    from public.stamp_transactions st
    where st.business_id = p_shop_id
      and st.entry_type = 'stamp'
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
    group by st.customer_id
    having min(st.created_at) >= v_today_start
  ) first_timers;

  -- 4) Customers currently 1 stamp away from unlocking a reward
  select count(distinct lc.customer_id)::integer
  into v_one_stamp_away_count
  from public.loyalty_cards lc
  where lc.business_id = p_shop_id
    and lc.status = 'active'
    and lc.threshold_snapshot >= 1
    and lc.stamp_count = lc.threshold_snapshot - 1;

  -- 5) Customers with an unexpired daily streak (> 0 within last 24h)
  select count(*)::integer
  into v_active_streaks_count
  from public.customer_streaks cs
  where cs.business_id = p_shop_id
    and cs.current_streak > 0
    and cs.last_approved_at is not null
    and (now() - cs.last_approved_at) <= interval '24 hours';

  -- 6) Referrals rewarded in the current calendar month (server time)
  select count(*)::integer
  into v_referrals_rewarded_this_month
  from public.referrals ref
  where ref.business_id = p_shop_id
    and ref.status = 'rewarded'
    and ref.rewarded_at is not null
    and ref.rewarded_at >= v_month_start;

  -- 7) Last 7 days stamps series (always returns 7 ordered days, 0-padded)
  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'date', to_char(d.day_bucket, 'YYYY-MM-DD'),
        'day_label', left(to_char(d.day_bucket, 'Dy'), 1),
        'full_label', to_char(d.day_bucket, 'Dy'),
        'stamps', coalesce(daily.stamp_sum, 0)
      )
      order by d.day_bucket asc
    ),
    '[]'::jsonb
  )
  into v_last_7_days_stamps
  from generate_series(
    v_today_start - interval '6 days',
    v_today_start,
    interval '1 day'
  ) as d(day_bucket)
  left join (
    select
      date_trunc('day', st.created_at) as day_bucket,
      sum(st.delta)::integer as stamp_sum
    from public.stamp_transactions st
    where st.business_id = p_shop_id
      and st.entry_type = 'stamp'
      and st.created_at >= v_today_start - interval '6 days'
      and not exists (
        select 1 from public.stamp_transactions rev
        where rev.reversal_of = st.id
      )
    group by date_trunc('day', st.created_at)
  ) daily on daily.day_bucket = d.day_bucket;

  -- 8) Latest 5 counter/business activity entries from public.audit_log
  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id', al.id,
        'event_type', al.action,
        'note', case al.action
          when 'grant_stamp_by_qr' then
            format(
              'QR scan +%s stamp%s%s',
              coalesce((al.details->>'stamps_granted')::int, 1),
              case when coalesce((al.details->>'stamps_granted')::int, 1) = 1 then '' else 's' end,
              case when coalesce((al.details->>'cooldown_overridden')::boolean, false) then ' (override)' else '' end
            )
          when 'approve_stamp_request' then
            format(
              'Approved +%s stamp%s%s',
              coalesce((al.details->>'stamps_granted')::int, 1),
              case when coalesce((al.details->>'stamps_granted')::int, 1) = 1 then '' else 's' end,
              case when coalesce((al.details->>'reward_unlocked')::boolean, false) then ' · Reward unlocked' else '' end
            )
          when 'reject_stamp_request' then 'Rejected stamp request'
          when 'reverse_stamp_transaction' then
            format(
              'Reversed -%s stamp%s%s',
              coalesce((al.details->>'stamps_reversed')::int, 1),
              case when coalesce((al.details->>'stamps_reversed')::int, 1) = 1 then '' else 's' end,
              case
                when coalesce(nullif(trim(al.details->>'reason'), ''), '') <> ''
                then ' · ' || left(trim(al.details->>'reason'), 60)
                else ''
              end
            )
          when 'redeem_reward' then 'Confirmed reward redemption'
          when 'referral_bonus_awarded' then 'Referral bonus +1 to referrer'
          when 'referral_bonus_capped' then 'Referral hit 4/month cap'
          when 'add_shop_cashier' then 'Added cashier account'
          when 'set_shop_cashier_active' then 'Updated cashier access'
          when 'remove_shop_cashier' then 'Removed cashier account'
          when 'send_inactive_customer_reminders' then
            format('Sent reminders to %s customer(s)', coalesce((al.details->>'sent')::int, 0))
          else replace(initcap(al.action), '_', ' ')
        end,
        'actor_role', coalesce(
          nullif(bm.role, ''),
          case when al.actor_id is null then 'system' else 'owner' end
        ),
        'actor_name', coalesce(
          nullif(trim(bm.display_name), ''),
          nullif(trim(p.full_name), ''),
          case when bm.role = 'cashier' then 'Cashier' else 'Owner' end
        ),
        'created_at', al.created_at
      )
      order by al.created_at desc
    ),
    '[]'::jsonb
  )
  into v_recent_activity
  from (
    select *
    from public.audit_log
    where business_id = p_shop_id
      and action <> 'register_business'
    order by created_at desc
    limit 5
  ) al
  left join public.business_members bm
    on bm.business_id = al.business_id
   and bm.user_id = al.actor_id
  left join public.profiles p
    on p.id = al.actor_id;

  return jsonb_build_object(
    'stamps_today', coalesce(v_stamps_today, 0),
    'rewards_redeemed_today', coalesce(v_rewards_redeemed_today, 0),
    'new_customers_today', coalesce(v_new_customers_today, 0),
    'one_stamp_away_count', coalesce(v_one_stamp_away_count, 0),
    'active_streaks_count', coalesce(v_active_streaks_count, 0),
    'referrals_rewarded_this_month', coalesce(v_referrals_rewarded_this_month, 0),
    'last_7_days_stamps', v_last_7_days_stamps,
    'recent_activity', v_recent_activity,
    'generated_at', now()
  );
end;
$$;

revoke execute on function public.get_owner_dashboard_stats(uuid) from public, anon;
grant execute on function public.get_owner_dashboard_stats(uuid) to authenticated;
