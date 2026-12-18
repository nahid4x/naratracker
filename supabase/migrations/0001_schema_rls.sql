-- Nara Tracker: base schema. RLS + policies live in the same migration as each table.
create extension if not exists pgcrypto;

-- ---------- enums ----------
create type friendship_status as enum ('pending','accepted','blocked');
create type platform_t       as enum ('instagram','facebook','whatsapp');
create type source_type_t    as enum ('verified','user_shared');
create type category_t       as enum ('story','status','shared_link','post');

-- ---------- profiles ----------
create table public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null check (char_length(display_name) between 1 and 60),
  avatar_url text check (avatar_url is null or avatar_url ~ '^https://'),
  created_at timestamptz not null default now()
);
alter table public.profiles enable row level security;
alter table public.profiles force row level security;

-- ---------- friendships ----------
create table public.friendships (
  id uuid primary key default gen_random_uuid(),
  requester_id uuid not null references public.profiles(id) on delete cascade,
  addressee_id uuid not null references public.profiles(id) on delete cascade,
  status friendship_status not null default 'pending',
  blocked_by uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now(),
  check (requester_id <> addressee_id)
);
create unique index friendships_pair_uq on public.friendships
  (least(requester_id, addressee_id), greatest(requester_id, addressee_id));
alter table public.friendships enable row level security;
alter table public.friendships force row level security;

-- ---------- sharing_permissions ----------
create table public.sharing_permissions (
  owner_id uuid not null references public.profiles(id) on delete cascade,
  viewer_id uuid not null references public.profiles(id) on delete cascade,
  category category_t not null,
  enabled boolean not null default false,
  owner_approved_at timestamptz,
  viewer_approved_at timestamptz,
  paused boolean not null default false,
  revoked_at timestamptz,
  primary key (owner_id, viewer_id, category),
  check (owner_id <> viewer_id)
);
alter table public.sharing_permissions enable row level security;
alter table public.sharing_permissions force row level security;

-- ---------- social_accounts (tokens live in a separate, client-inaccessible table) ----------
create table public.social_accounts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  platform platform_t not null,
  status text not null default 'connected' check (status in ('connected','expired','disconnected')),
  scopes text[] not null default '{}',
  connected_at timestamptz not null default now(),
  unique (user_id, platform)
);
alter table public.social_accounts enable row level security;
alter table public.social_accounts force row level security;

create table public.social_tokens (            -- service role only: RLS on, NO policies => deny all
  account_id uuid primary key references public.social_accounts(id) on delete cascade,
  token_ciphertext bytea not null,
  updated_at timestamptz not null default now()
);
alter table public.social_tokens enable row level security;
alter table public.social_tokens force row level security;
revoke all on public.social_tokens from anon, authenticated;

-- ---------- activity_events ----------
create table public.activity_events (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid not null references public.profiles(id) on delete cascade,
  platform platform_t not null,
  category category_t not null,
  source_type source_type_t not null,
  source_ref text not null check (char_length(source_ref) between 1 and 512),
  occurred_at timestamptz not null,
  dedupe_key text not null unique,
  created_at timestamptz not null default now()
);
create index activity_events_actor_time on public.activity_events (actor_id, occurred_at desc);
alter table public.activity_events enable row level security;
alter table public.activity_events force row level security;

-- ---------- notifications ----------
create table public.notifications (
  id uuid primary key default gen_random_uuid(),
  recipient_id uuid not null references public.profiles(id) on delete cascade,
  event_id uuid not null references public.activity_events(id) on delete cascade,
  type text not null check (type in ('friend_activity','friend_request','consent_request')),
  read_at timestamptz,
  created_at timestamptz not null default now()
);
create index notifications_recipient on public.notifications (recipient_id, created_at desc);
alter table public.notifications enable row level security;
alter table public.notifications force row level security;

-- ---------- webhook_receipts (service role only) ----------
create table public.webhook_receipts (
  id uuid primary key default gen_random_uuid(),
  provider text not null,
  event_id text not null,
  received_at timestamptz not null default now(),
  unique (provider, event_id)
);
alter table public.webhook_receipts enable row level security;
alter table public.webhook_receipts force row level security;
revoke all on public.webhook_receipts from anon, authenticated;

-- ---------- audit_log (own rows readable; written only by server/definer functions) ----------
create table public.audit_log (
  id bigint generated always as identity primary key,
  user_id uuid references public.profiles(id) on delete set null,
  action text not null,
  meta jsonb not null default '{}',     -- never tokens or private content
  created_at timestamptz not null default now()
);
alter table public.audit_log enable row level security;
alter table public.audit_log force row level security;
revoke insert, update, delete on public.audit_log from anon, authenticated;

-- ---------- user_devices ----------
create table public.user_devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  session_id uuid,
  device_name text check (char_length(device_name) <= 80),
  fcm_token text,
  last_seen_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);
alter table public.user_devices enable row level security;
alter table public.user_devices force row level security;

-- ====================================================================
-- Authorization helpers: SECURITY DEFINER, fixed search_path
-- ====================================================================
create or replace function public.is_blocked(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select exists (select 1 from friendships
    where status = 'blocked'
      and ((requester_id = a and addressee_id = b) or (requester_id = b and addressee_id = a)));
$$;

create or replace function public.are_friends(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select exists (select 1 from friendships
    where status = 'accepted'
      and ((requester_id = a and addressee_id = b) or (requester_id = b and addressee_id = a)))
    and not public.is_blocked(a, b);
$$;

-- viewer may see owner's category only when BOTH approved, enabled, not paused/revoked
create or replace function public.has_share_permission(owner uuid, viewer uuid, cat category_t)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select public.are_friends(owner, viewer)
     and exists (select 1 from sharing_permissions sp
       where sp.owner_id = owner and sp.viewer_id = viewer and sp.category = cat
         and sp.enabled and not sp.paused and sp.revoked_at is null
         and sp.owner_approved_at is not null and sp.viewer_approved_at is not null);
$$;

revoke all on function public.is_blocked(uuid,uuid), public.are_friends(uuid,uuid),
  public.has_share_permission(uuid,uuid,category_t) from public, anon;
grant execute on function public.is_blocked(uuid,uuid), public.are_friends(uuid,uuid),
  public.has_share_permission(uuid,uuid,category_t) to authenticated;

-- ====================================================================
-- Policies (deny by default; one per operation)
-- ====================================================================
-- profiles: self, or an accepted non-blocked friend. Profile row is created by trigger only.
create policy profiles_select on public.profiles for select to authenticated
  using (id = auth.uid() or public.are_friends(auth.uid(), id));
create policy profiles_update on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());
create policy profiles_delete on public.profiles for delete to authenticated
  using (id = auth.uid());

-- friendships: participants only. Requests start pending, addressee decides.
create policy friendships_select on public.friendships for select to authenticated
  using (auth.uid() in (requester_id, addressee_id));
create policy friendships_insert on public.friendships for insert to authenticated
  with check (requester_id = auth.uid() and status = 'pending' and blocked_by is null
              and not public.is_blocked(auth.uid(), addressee_id));
create policy friendships_update on public.friendships for update to authenticated
  using (auth.uid() in (requester_id, addressee_id) and
         (status = 'pending' and addressee_id = auth.uid()          -- accept
          or status = 'accepted'                                    -- block
          or status = 'blocked' and blocked_by = auth.uid()))       -- unblock-by-blocker
  with check (auth.uid() in (requester_id, addressee_id)
              and (status <> 'blocked' or blocked_by = auth.uid()));
create policy friendships_delete on public.friendships for delete to authenticated
  using (auth.uid() in (requester_id, addressee_id) and (status <> 'blocked' or blocked_by = auth.uid()));

-- sharing_permissions: owner edits own grant; viewer may only set viewer_approved_at (via RPC below)
create policy sp_select on public.sharing_permissions for select to authenticated
  using (auth.uid() in (owner_id, viewer_id));
create policy sp_insert on public.sharing_permissions for insert to authenticated
  with check (owner_id = auth.uid() and public.are_friends(owner_id, viewer_id)
              and viewer_approved_at is null and revoked_at is null);
create policy sp_update_owner on public.sharing_permissions for update to authenticated
  using (owner_id = auth.uid()) with check (owner_id = auth.uid());
create policy sp_delete on public.sharing_permissions for delete to authenticated
  using (owner_id = auth.uid());

create or replace function public.approve_share(p_owner uuid, p_category category_t)
returns void language plpgsql security definer set search_path = public, pg_temp as $$
begin
  if not public.are_friends(p_owner, auth.uid()) then raise exception 'not allowed'; end if;
  update sharing_permissions set viewer_approved_at = now()
   where owner_id = p_owner and viewer_id = auth.uid() and category = p_category and revoked_at is null;
  insert into audit_log(user_id, action, meta) values (auth.uid(), 'share_approved',
    jsonb_build_object('owner', p_owner, 'category', p_category));
end $$;
revoke all on function public.approve_share(uuid, category_t) from public, anon;
grant execute on function public.approve_share(uuid, category_t) to authenticated;

-- social_accounts: read own; disconnect own; connect happens only in Edge Function (service role)
create policy sa_select on public.social_accounts for select to authenticated using (user_id = auth.uid());
create policy sa_delete on public.social_accounts for delete to authenticated using (user_id = auth.uid());
revoke insert, update on public.social_accounts from authenticated;

-- activity_events: actor reads own; viewer reads only with mutual, active permission
create policy ae_select_own on public.activity_events for select to authenticated using (actor_id = auth.uid());
create policy ae_select_friend on public.activity_events for select to authenticated
  using (public.has_share_permission(actor_id, auth.uid(), category));
-- user_shared events may only be created by the actor. verified events: service role only.
create policy ae_insert on public.activity_events for insert to authenticated
  with check (actor_id = auth.uid() and source_type = 'user_shared');
create policy ae_delete on public.activity_events for delete to authenticated using (actor_id = auth.uid());
revoke update on public.activity_events from authenticated;

-- notifications: recipient only; client can only mark read
create policy n_select on public.notifications for select to authenticated using (recipient_id = auth.uid());
create policy n_update on public.notifications for update to authenticated
  using (recipient_id = auth.uid()) with check (recipient_id = auth.uid());
create policy n_delete on public.notifications for delete to authenticated using (recipient_id = auth.uid());
revoke insert on public.notifications from authenticated;
revoke update on public.notifications from authenticated;
grant update (read_at) on public.notifications to authenticated;

-- audit_log: read own
create policy audit_select on public.audit_log for select to authenticated using (user_id = auth.uid());

-- user_devices: own
create policy ud_select on public.user_devices for select to authenticated using (user_id = auth.uid());
create policy ud_insert on public.user_devices for insert to authenticated with check (user_id = auth.uid());
create policy ud_update on public.user_devices for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
create policy ud_delete on public.user_devices for delete to authenticated using (user_id = auth.uid());

-- ---------- profile bootstrap on signup ----------
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
begin
  insert into profiles(id, display_name)
  values (new.id, left(coalesce(nullif(new.raw_user_meta_data->>'display_name',''), split_part(new.email,'@',1)), 60));
  return new;
end $$;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------- fan-out: notify friends who currently have permission ----------
create or replace function public.notify_on_event()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
begin
  insert into notifications(recipient_id, event_id, type)
  select sp.viewer_id, new.id, 'friend_activity'
  from sharing_permissions sp
  where sp.owner_id = new.actor_id and sp.category = new.category
    and public.has_share_permission(sp.owner_id, sp.viewer_id, sp.category);
  return new;
end $$;
create trigger activity_notify after insert on public.activity_events
  for each row execute function public.notify_on_event();
