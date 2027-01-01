-- ============================================================================
-- StampMate Migration 008 (Batch-Safe Stamp Reversal / Undo)
-- Updates reverse_stamp_transaction() so owners can safely undo an accidental
-- approval (including +2 to +10 batch stamps) while preserving the full
-- append-only audit trail and notifying the customer.
-- Safe to run on top of 001–007. Does not delete historical ledger rows.
-- ============================================================================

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

  if not exists (
    select 1 from public.business_members
    where business_id = v_orig.business_id
      and user_id = v_actor
      and role = 'owner'
  ) then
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

  -- If the card had an unredeemed reward unlocked and now drops below threshold,
  -- remove the unredeemed reward and move the card back to active.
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

revoke execute on function public.reverse_stamp_transaction(uuid, text) from public, anon;
grant execute on function public.reverse_stamp_transaction(uuid, text) to authenticated;
