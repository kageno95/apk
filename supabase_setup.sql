-- ShadowTools Supabase Auth Setup (copy-paste into Supabase SQL Editor -> Run)
-- 1. Profiles table with strict role constraint
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  name text not null default '',
  email text not null default '',
  role text not null default 'member' check (role in ('admin', 'sub_admin', 'member')),
  provider text not null default 'email',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 2. Enable Row-Level Security (RLS) so members cannot escalate their own role
alter table public.profiles enable row level security;

-- Helper: check if current authenticated user is admin (avoids recursive RLS)
create or replace function public.is_admin()
returns boolean
language sql
security definer
stable
as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid() and role = 'admin'
  );
$$;

-- Policies
drop policy if exists "Users can read own profile" on public.profiles;
create policy "Users can read own profile"
  on public.profiles for select
  using (auth.uid() = id or public.is_admin());

drop policy if exists "Admins can update roles" on public.profiles;
create policy "Admins can update roles"
  on public.profiles for update
  using (public.is_admin())
  with check (public.is_admin());

drop policy if exists "Admins can delete non-admin profiles" on public.profiles;
create policy "Admins can delete non-admin profiles"
  on public.profiles for delete
  using (public.is_admin() and role <> 'admin');

-- 3. Auto-create profile when a new user signs up (Email, Google, GitHub, Facebook)
--    First user ever created becomes 'admin'; all subsequent users become 'member'.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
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

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute procedure public.handle_new_user();
