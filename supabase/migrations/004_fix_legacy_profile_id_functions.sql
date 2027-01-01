-- ============================================================================
-- StampMate Hotfix Migration (004)
-- Fixes legacy functions left over from the pre-rewrite schema that still
-- referenced business_members.profile_id after renaming it to user_id.
-- Does NOT delete any data or touch push_tokens.
-- ============================================================================

-- 1. Update legacy is_business_member() helper to use user_id instead of profile_id
create or replace function public.is_business_member(target_business_id uuid)
returns boolean
language sql
stable
security definer
set search_path to 'public'
as $function$
  select exists (
    select 1 from public.business_members
    where business_id = target_business_id
      and user_id = auth.uid()
  );
$function$;

grant execute on function public.is_business_member(uuid) to authenticated;

-- 2. Drop the obsolete 3-argument register_business() overload that inserted into profile_id
--    (keeps the current 6-argument register_business() RPC intact).
drop function if exists public.register_business(text, text, text);
