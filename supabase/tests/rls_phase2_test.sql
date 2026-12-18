-- pgTAP: Phase 2/3 security tests (run with `supabase test db`).
begin;
select plan(14);

insert into auth.users(id,email,email_confirmed_at) values
 ('00000000-0000-0000-0000-00000000000a','a@t.dev',now()),
 ('00000000-0000-0000-0000-00000000000b','b@t.dev',now()),
 ('00000000-0000-0000-0000-00000000000c','c@t.dev',now());

create or replace function t_as(u uuid) returns void language plpgsql as $$
begin perform set_config('request.jwt.claims', json_build_object('sub',u,'role','authenticated')::text, true);
      set local role authenticated; end $$;

-- token leakage: no token-like column on client-readable social_accounts
select is((select count(*)::int from information_schema.columns
           where table_schema='public' and table_name='social_accounts' and column_name ilike '%token%'), 0,
          'social_accounts exposes no token columns');

-- OAuth state store unreadable by clients
select t_as('00000000-0000-0000-0000-00000000000a');
select throws_ok($$select * from oauth_states$$, '42501', null, 'oauth_states denied to clients');
select throws_ok($$select check_rate_limit('x',1,60)$$, '42501', null, 'clients cannot call check_rate_limit');

-- forged friendship (as someone else) is rejected
select throws_ok($$insert into friendships(requester_id,addressee_id)
  values ('00000000-0000-0000-0000-00000000000b','00000000-0000-0000-0000-00000000000a')$$,
  '42501', null, 'cannot forge a friend request as another user');

-- invite: no enumeration; real address creates pending, unknown does not, both succeed silently
select lives_ok($$select invite_friend('b@t.dev')$$, 'invite existing email ok');
select lives_ok($$select invite_friend('nobody@t.dev')$$, 'invite unknown email gives same outcome');
reset role;
select is((select count(*)::int from friendships), 1, 'only the real address created a request');

-- B can see requester profile (pending) but C cannot
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from profiles where id='00000000-0000-0000-0000-00000000000a'), 1, 'pending requester name visible to addressee');
select t_as('00000000-0000-0000-0000-00000000000c');
select is((select count(*)::int from profiles where id='00000000-0000-0000-0000-00000000000a'), 0, 'stranger cannot read profile');

-- removing a friendship wipes sharing grants (no resurrection)
reset role;
update friendships set status='accepted';
insert into sharing_permissions(owner_id,viewer_id,category,enabled,owner_approved_at,viewer_approved_at)
 values ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','story',true,now(),now());
delete from friendships;
select is((select count(*)::int from sharing_permissions), 0, 'grants wiped when friendship deleted');

-- re-enabling a revoked grant resets the viewer approval
insert into friendships(requester_id,addressee_id,status) values
 ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','accepted');
insert into sharing_permissions(owner_id,viewer_id,category,enabled,owner_approved_at,viewer_approved_at,revoked_at)
 values ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','story',false,now(),now(),now());
update sharing_permissions set revoked_at=null, enabled=true;
select is((select viewer_approved_at from sharing_permissions), null::timestamptz, 're-enable requires new viewer approval');

-- rate limit: second hit in the window is refused
select is(check_rate_limit('t',1,3600), true,  'rate limit: first hit allowed');
select is(check_rate_limit('t',1,3600), false, 'rate limit: second hit refused');

-- user_shared flood is blocked by trigger
select throws_ok($q$do $d$ begin for i in 1..61 loop
  insert into activity_events(actor_id,platform,category,source_type,source_ref,occurred_at,dedupe_key)
  values ('00000000-0000-0000-0000-00000000000a','instagram','story','user_shared','r',now(),'f'||i);
  end loop; end $d$$q$, 'P0001', null, 'event flood rate-limited');

select * from finish();
rollback;
