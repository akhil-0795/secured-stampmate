-- ============================================================================
-- StampMate Migration 014: Rotating 60-Second Single-Use Customer QR Tokens
-- (Note: 012_referral_bonus_v2.sql and 013_owner_dashboard_stats.sql already
-- exist in this repo, so this migration is numbered 014 to avoid overwriting
-- them.)
--
-- Replaces static customer UUID QR scanning with cryptographically random,
-- single-use QR tokens that expire after 60 seconds using Postgres server
-- time (now()). Works across ALL shops with ONE customer QR screen.
--
-- Security guarantees:
--   - Direct client SELECT/INSERT/UPDATE/DELETE on public.qr_tokens is revoked.
--   - Only authenticated customers can generate their own tokens via
--     generate_customer_qr_token().
--   - Only active owners or active cashiers of p_business_id can validate/redeem
--     tokens via lookup_customer_qr_token() / grant_stamp_by_qr_token().
--   - Token expiry (expires_at < now()) and single-use (used_at is not null)
--     are enforced strictly on the server with row-level FOR UPDATE locking.
--   - Legacy direct client EXECUTE on static lookup_customer_qr / grant_stamp_by_qr
--     is revoked so screenshots of static UUIDs cannot bypass rotation.
--
-- Safe to run on top of migrations 001–013. Does not delete existing data.
-- ============================================================================

-- 1) Short-lived single-use QR tokens table
create table if not exists public.qr_tokens (
  token text primary key check (char_length(token) between 24 and 128),
  customer_id uuid not null references auth.users(id) on delete cascade,
  expires_at timestamptz not null default (now() + interval '60 seconds'),
  used_at timestamptz,
  used_by uuid references auth.users(id) on delete set null,
  used_business_id uuid references public.businesses(id) on delete set null,
  created_at timestamptz not null default now()
);

create index if not exists idx_qr_tokens_customer_created
  on public.qr_tokens (customer_id, created_at desc);

create index if not exists idx_qr_tokens_expires_at
  on public.qr_tokens (expires_at);

alter table public.qr_tokens enable row level security;

-- Strictly block all direct client table reads/writes; RPCs only.
revoke all on public.qr_tokens from public, anon, authenticated;
drop policy if exists qr_tokens_deny_all on public.qr_tokens;
create policy qr_tokens_deny_all on public.qr_tokens
  for all to public, anon, authenticated
  using (false)
  with check (false);

-- 2) Customer RPC: generate a fresh 60-second single-use QR token
--    Invalidates any previous unused tokens for this customer.
create or replace function public.generate_customer_qr_token()
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_customer_id uuid := auth.uid();
  v_token text;
  v_now timestamptz := now();
  v_expires_at timestamptz := v_now + interval '60 seconds';
begin
  if v_customer_id is null then
    raise exception 'Authentication required to generate a QR code.';
  end if;

  -- Invalidate old unused tokens for this customer and opportunistically prune stale rows
  delete from public.qr_tokens
  where (customer_id = v_customer_id and used_at is null)
     or (expires_at < v_now - interval '1 hour');

  -- Generate 122-bit CSPRNG hex token (zero extra extension dependency)
  v_token := replace(gen_random_uuid()::text, '-', '');

  insert into public.qr_tokens (token, customer_id, expires_at, created_at)
  values (v_token, v_customer_id, v_expires_at, v_now);

  return jsonb_build_object(
    'token', v_token,
    'qr_payload', 'stampmate://qr/' || v_token,
    'expires_at', v_expires_at,
    'server_now', v_now,
    'ttl_seconds', 60
  );
end;
$$;

-- 3) Owner/Cashier RPC: validate a scanned rotating QR token & preview customer card
--    Does NOT consume the token yet so staff can review batch stamps & cooldown first.
create or replace function public.lookup_customer_qr_token(
  p_business_id uuid,
  p_token text
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_actor uuid := auth.uid();
  v_clean_token text := lower(trim(coalesce(p_token, '')));
  v_tok public.qr_tokens;
  v_preview jsonb;
  v_remaining integer;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_staff(p_business_id) then
    raise exception 'Only authorized staff of this shop can scan customer QR codes.';
  end if;

  if v_clean_token = '' or char_length(v_clean_token) < 24 then
    raise exception 'Invalid QR code — ask customer to refresh.';
  end if;

  select * into v_tok
  from public.qr_tokens
  where token = v_clean_token;

  if not found then
    raise exception 'Invalid QR code — ask customer to refresh.';
  end if;

  if v_tok.used_at is not null then
    raise exception 'QR already used — ask customer to refresh.';
  end if;

  if v_tok.expires_at < now() then
    raise exception 'QR expired — ask customer to refresh.';
  end if;

  if v_tok.customer_id = v_actor then
    raise exception 'You cannot scan your own QR code to grant stamps.';
  end if;

  v_preview := public.lookup_customer_qr(p_business_id, v_tok.customer_id);
  v_remaining := greatest(0, floor(extract(epoch from (v_tok.expires_at - now())))::int);

  return v_preview || jsonb_build_object(
    'qr_token', v_tok.token,
    'token_expires_in_seconds', v_remaining
  );
end;
$$;

-- 4) Owner/Cashier RPC: atomically validate, consume (single-use), and grant stamp(s)
create or replace function public.grant_stamp_by_qr_token(
  p_business_id uuid,
  p_token text,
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
  v_clean_token text := lower(trim(coalesce(p_token, '')));
  v_key text := nullif(trim(coalesce(p_idempotency_key, '')), '');
  v_existing_req public.stamp_requests;
  v_card public.loyalty_cards;
  v_tok public.qr_tokens;
  v_result jsonb;
begin
  if v_actor is null then
    raise exception 'Authentication required.';
  end if;

  if not public.is_business_staff(p_business_id) then
    raise exception 'Only authorized staff of this shop can grant stamps by QR.';
  end if;

  -- Idempotency check BEFORE token check so network retries never report false "already used"
  if v_key is not null then
    select * into v_existing_req
    from public.stamp_requests
    where idempotency_key = v_key
      and business_id = p_business_id;

    if found then
      select * into v_card
      from public.loyalty_cards
      where id = v_existing_req.loyalty_card_id;

      return jsonb_build_object(
        'request_id', v_existing_req.id,
        'stamps_granted', greatest(1, coalesce(p_stamp_count, 1)),
        'stamp_count', coalesce(v_card.stamp_count, 0),
        'threshold', coalesce(v_card.threshold_snapshot, 1),
        'reward_unlocked', (coalesce(v_card.status, '') = 'reward_unlocked'),
        'reward_title', coalesce(v_card.reward_title_snapshot, ''),
        'current_streak', 1,
        'one_stamp_away', false,
        'cooldown_overridden', false,
        'referral_status', 'none',
        'referral_bonus_awarded', false,
        'duplicate', true
      );
    end if;
  end if;

  if v_clean_token = '' or char_length(v_clean_token) < 24 then
    raise exception 'Invalid QR code — ask customer to refresh.';
  end if;

  -- Lock the token row so two concurrent counter scans cannot both succeed
  select * into v_tok
  from public.qr_tokens
  where token = v_clean_token
  for update;

  if not found then
    raise exception 'Invalid QR code — ask customer to refresh.';
  end if;

  if v_tok.used_at is not null then
    raise exception 'QR already used — ask customer to refresh.';
  end if;

  if v_tok.expires_at < now() then
    raise exception 'QR expired — ask customer to refresh.';
  end if;

  if v_tok.customer_id = v_actor then
    raise exception 'You cannot grant stamps to yourself.';
  end if;

  -- Delegate to existing atomic stamp/streak/referral/cooldown/audit logic.
  -- If any check inside fails (e.g. cooldown, min spend, unlocked reward),
  -- Postgres rolls back the whole transaction so the token remains unused.
  v_result := public.grant_stamp_by_qr(
    p_business_id,
    v_tok.customer_id,
    p_stamp_count,
    p_confirmed_spend,
    v_key,
    p_override_cooldown
  );

  -- Mark single-use token consumed using authoritative server time now()
  update public.qr_tokens
  set used_at = now(),
      used_by = v_actor,
      used_business_id = p_business_id
  where token = v_tok.token;

  return v_result || jsonb_build_object('qr_token_consumed', true);
end;
$$;

-- 5) Permissions: only token-based RPCs are callable from clients.
revoke execute on function public.generate_customer_qr_token() from public, anon;
grant execute on function public.generate_customer_qr_token() to authenticated;

revoke execute on function public.lookup_customer_qr_token(uuid, text) from public, anon;
grant execute on function public.lookup_customer_qr_token(uuid, text) to authenticated;

revoke execute on function public.grant_stamp_by_qr_token(uuid, text, integer, numeric, text, boolean) from public, anon;
grant execute on function public.grant_stamp_by_qr_token(uuid, text, integer, numeric, text, boolean) to authenticated;

-- Block direct client calls to the old static-UUID RPCs so screenshots can never bypass rotation
revoke execute on function public.lookup_customer_qr(uuid, uuid) from public, anon, authenticated;
revoke execute on function public.grant_stamp_by_qr(uuid, uuid, integer, numeric, text, boolean) from public, anon, authenticated;
