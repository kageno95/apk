-- ShadowTools Supabase Auth Setup (hardened with Supabase & Postgres best practices)
-- Safe to run repeatedly in Supabase SQL Editor or via Supabase MCP execute_sql.

-- 1. Non-exposed schema for SECURITY DEFINER helpers (prevents public RPC exposure)
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

-- 2. Profiles table with strict role constraint
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  name text not null default '',
  email text not null default '',
  role text not null default 'member' check (role in ('admin', 'sub_admin', 'member')),
  provider text not null default 'email',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_profiles_role on public.profiles (role);

-- 3. Explicit Data API privileges + Row-Level Security (RLS)
revoke all on public.profiles from anon;
grant select, update, delete on public.profiles to authenticated;
alter table public.profiles enable row level security;

-- 4. Private SECURITY DEFINER helper (not callable directly via Data API / anon)
create or replace function private.is_admin()
returns boolean
language sql
security definer
set search_path = ''
stable
as $$
  select exists (
    select 1
    from public.profiles
    where id = (select auth.uid())
      and role = 'admin'
  );
$$;

revoke all on function private.is_admin() from public, anon;
grant execute on function private.is_admin() to authenticated;

-- 5. RLS policies (explicit TO authenticated + cached (select auth.uid()) + USING & WITH CHECK)
drop policy if exists "Users can read own profile" on public.profiles;
create policy "Users can read own profile"
  on public.profiles for select
  to authenticated
  using ((select auth.uid()) = id or private.is_admin());

drop policy if exists "Admins can update roles" on public.profiles;
create policy "Admins can update roles"
  on public.profiles for update
  to authenticated
  using (private.is_admin())
  with check (private.is_admin() and role in ('admin', 'sub_admin', 'member'));

drop policy if exists "Admins can delete non-admin profiles" on public.profiles;
create policy "Admins can delete non-admin profiles"
  on public.profiles for delete
  to authenticated
  using (private.is_admin() and role <> 'admin');

-- 6. Auto-create profile trigger (first user ever created becomes 'admin', all others 'member')
create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  assigned_role text;
  user_count integer;
  display_name text;
  auth_provider text;
begin
  select count(*) into user_count from public.profiles;
  if user_count = 0 then
    assigned_role := 'admin';
  else
    assigned_role := 'member';
  end if;

  display_name := coalesce(
    new.raw_user_meta_data ->> 'full_name',
    new.raw_user_meta_data ->> 'name',
    new.raw_user_meta_data ->> 'user_name',
    split_part(coalesce(new.email, 'user'), '@', 1)
  );
  auth_provider := coalesce(new.raw_app_meta_data ->> 'provider', 'email');

  insert into public.profiles (id, name, email, role, provider)
  values (new.id, display_name, coalesce(new.email, ''), assigned_role, auth_provider)
  on conflict (id) do nothing;

  return new;
end;
$$;

revoke all on function private.handle_new_user() from public, anon, authenticated;

-- Clean up legacy public helper functions if an older version was executed earlier
drop trigger if exists on_auth_user_created on auth.users;
drop function if exists public.handle_new_user();
drop function if exists public.is_admin();

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute procedure private.handle_new_user();
