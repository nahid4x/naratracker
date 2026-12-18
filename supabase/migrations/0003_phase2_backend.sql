-- Phase 2/3 backend: invites, OAuth state, rate limits, consent hygiene, definer-write policies.

-- Definer functions run as the migration owner; give that role explicit policies so FORCE RLS never blocks them.
create policy definer_all_audit  on public.audit_log           for all to postgres using (true) with check (true);
create policy definer_all_notif  on public.notifications       for all to postgres using (true) with check (true);
create policy definer_all_sp     on public.sharing_permissions for all to postgres using (true) with check (true);
create policy definer_all_fr     on public.friendships         for all to postgres using (true) with check (true);

-- Dedupe key unique per actor (a global unique key let one user pre-claim another's keys).
alter table public.activity_events drop constraint if exists activity_events_dedupe_key_key;
alter table public.activity_events add constraint activity_events_actor_dedupe_uq unique (actor_id, dedupe_key);

-- Pending requests make the other party's profile (display name only) visible.
create or replace function public.has_pending(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public, pg_temp as $$
  select exists (select 1 from friendships where status = 'pending'
    and ((requester_id = a and addressee_id = b) or (requester_id = b and addressee_id = a)));
$$;
revoke all on function public.has_pending(uuid,uuid) from public, anon;
grant execute on function public.has_pending(uuid,uuid) to authenticated;
drop policy profiles_select on public.profiles;
create policy profiles_select on public.profiles for select to authenticated
  using (id = auth.uid() or public.are_friends(auth.uid(), id) or public.has_pending(auth.uid(), id));

-- Invite by email without account enumeration: identical result whether or not the email exists.
create or replace function public.invite_friend(p_email text)
returns void language plpgsql security definer set search_path = public, auth, pg_temp as $$
declare v_target uuid; v_cnt int;
begin
  if auth.uid() is null then raise exception 'unauthorized' using errcode = '42501'; end if;
  select count(*) into v_cnt from audit_log
   where user_id = auth.uid() and action = 'invite' and created_at > now() - interval '1 hour';
  if v_cnt >= 20 then raise exception 'rate_limited' using errcode = 'P0001'; end if;
  insert into audit_log(user_id, action) values (auth.uid(), 'invite');
  select id into v_target from auth.users
   where lower(email) = lower(trim(p_email)) and email_confirmed_at is not null limit 1;
  if v_target is null or v_target = auth.uid() or public.is_blocked(auth.uid(), v_target) then return; end if;
  if exists (select 1 from friendships where (requester_id = auth.uid() and addressee_id = v_target)
                                          or (requester_id = v_target and addressee_id = auth.uid())) then return; end if;
  insert into friendships(requester_id, addressee_id) values (auth.uid(), v_target);
end $$;
revoke all on function public.invite_friend(text) from public, anon;
grant execute on function public.invite_friend(text) to authenticated;

-- Removing or blocking a friend wipes all sharing grants between the pair (no consent resurrection on re-friend).
create or replace function public.wipe_pair_permissions()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
declare a uuid; b uuid;
begin
  if tg_op = 'DELETE' then a := old.requester_id; b := old.addressee_id;
  else a := new.requester_id; b := new.addressee_id; end if;
  delete from sharing_permissions where (owner_id = a and viewer_id = b) or (owner_id = b and viewer_id = a);
  return null;
end $$;
create trigger friendships_wipe_del after delete on public.friendships
  for each row execute function public.wipe_pair_permissions();
create trigger friendships_wipe_block after update of status on public.friendships
  for each row when (new.status = 'blocked') execute function public.wipe_pair_permissions();

-- Re-enabling a revoked grant requires the viewer to approve again.
create or replace function public.reset_viewer_approval()
returns trigger language plpgsql as $$
begin
  if old.revoked_at is not null and new.revoked_at is null then new.viewer_approved_at := null; end if;
  return new;
end $$;
create trigger sp_reset_approval before update on public.sharing_permissions
  for each row execute function public.reset_viewer_approval();

-- Client-side rate limit on user_shared events: 60 per minute per actor.
create or replace function public.enforce_event_rate()
returns trigger language plpgsql security definer set search_path = public, pg_temp as $$
begin
  if new.source_type = 'user_shared' and
     (select count(*) from activity_events where actor_id = new.actor_id and created_at > now() - interval '1 minute') >= 60 then
    raise exception 'rate_limited' using errcode = 'P0001';
  end if;
  return new;
end $$;
create trigger ae_rate before insert on public.activity_events
  for each row execute function public.enforce_event_rate();

-- OAuth state + PKCE verifier store (service role only).
create table public.oauth_states (
  state text primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  platform platform_t not null,
  code_verifier text not null,
  expires_at timestamptz not null,
  used_at timestamptz
);
alter table public.oauth_states enable row level security;
alter table public.oauth_states force row level security;
revoke all on public.oauth_states from anon, authenticated;

-- Generic rate limiter for Edge Functions (service role only).
create table public.rate_limits (
  key text not null, window_start timestamptz not null, hits int not null default 1,
  primary key (key, window_start)
);
alter table public.rate_limits enable row level security;
alter table public.rate_limits force row level security;
revoke all on public.rate_limits from anon, authenticated;

create or replace function public.check_rate_limit(p_key text, p_max int, p_window_secs int)
returns boolean language plpgsql security definer set search_path = public, pg_temp as $$
declare w timestamptz := to_timestamp(floor(extract(epoch from now()) / p_window_secs) * p_window_secs); h int;
begin
  insert into rate_limits(key, window_start) values (p_key, w)
  on conflict (key, window_start) do update set hits = rate_limits.hits + 1 returning hits into h;
  delete from rate_limits where window_start < now() - interval '1 day';
  return h <= p_max;
end $$;
revoke all on function public.check_rate_limit(text,int,int) from public, anon, authenticated;
grant execute on function public.check_rate_limit(text,int,int) to service_role;
