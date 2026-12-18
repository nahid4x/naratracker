-- Run: supabase test db   (pgTAP). Covers cross-user leakage, bypass, revocation, token deny.
begin;
select plan(12);

insert into auth.users(id,email) values
 ('00000000-0000-0000-0000-00000000000a','a@t.dev'),
 ('00000000-0000-0000-0000-00000000000b','b@t.dev'),
 ('00000000-0000-0000-0000-00000000000c','c@t.dev');   -- stranger
insert into friendships(requester_id,addressee_id,status) values
 ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','accepted');
insert into activity_events(actor_id,platform,category,source_type,source_ref,occurred_at,dedupe_key) values
 ('00000000-0000-0000-0000-00000000000a','instagram','story','user_shared','ref1',now(),'k1');

create or replace function t_as(u uuid) returns void language plpgsql as $$
begin perform set_config('request.jwt.claims', json_build_object('sub',u,'role','authenticated')::text, true);
      set local role authenticated; end $$;

-- 1. no permission => friend cannot read
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from activity_events), 0, 'friend without permission sees nothing');

-- 2. one-sided approval => still nothing
reset role;
insert into sharing_permissions(owner_id,viewer_id,category,enabled,owner_approved_at) values
 ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','story',true,now());
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from activity_events), 0, 'one-sided consent grants nothing');

-- 3. mutual approval => visible
select approve_share('00000000-0000-0000-0000-00000000000a','story');
select is((select count(*)::int from activity_events), 1, 'mutual consent grants access');

-- 4. stranger sees nothing
select t_as('00000000-0000-0000-0000-00000000000c');
select is((select count(*)::int from activity_events), 0, 'stranger sees nothing');

-- 5. pause => hidden immediately
reset role;
update sharing_permissions set paused = true;
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from activity_events), 0, 'paused sharing hides events');

-- 6. revoke => hidden
reset role; update sharing_permissions set paused=false, revoked_at=now();
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from activity_events), 0, 'revoked sharing hides events');

-- 7. block => hidden even if permission restored
reset role; update sharing_permissions set revoked_at=null;
update friendships set status='blocked', blocked_by='00000000-0000-0000-0000-00000000000a';
select t_as('00000000-0000-0000-0000-00000000000b');
select is((select count(*)::int from activity_events), 0, 'block overrides permission');

-- 8. cannot forge events for others or fake "verified"
select t_as('00000000-0000-0000-0000-00000000000b');
select throws_ok($$insert into activity_events(actor_id,platform,category,source_type,source_ref,occurred_at,dedupe_key)
  values ('00000000-0000-0000-0000-00000000000a','instagram','story','user_shared','x',now(),'k2')$$,
  '42501', null, 'cannot insert event as another user');
select throws_ok($$insert into activity_events(actor_id,platform,category,source_type,source_ref,occurred_at,dedupe_key)
  values ('00000000-0000-0000-0000-00000000000b','instagram','story','verified','x',now(),'k3')$$,
  '42501', null, 'client cannot create verified events');

-- 9. tokens and webhook receipts unreadable
select throws_ok($$select * from social_tokens$$, '42501', null, 'social_tokens denied');
select throws_ok($$select * from webhook_receipts$$, '42501', null, 'webhook_receipts denied');

-- 10. owner cannot forge viewer approval
select t_as('00000000-0000-0000-0000-00000000000a');
select throws_ok($$update sharing_permissions set viewer_approved_at = now()$$, '42501', null, 'owner cannot forge viewer consent');

select * from finish();
rollback;
