begin;
select plan(5);
insert into auth.users(id,email,email_confirmed_at) values
 ('00000000-0000-0000-0000-00000000000a','a@t.dev',now()),
 ('00000000-0000-0000-0000-00000000000b','b@t.dev',now());
insert into friendships(requester_id,addressee_id,status) values
 ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','accepted');
insert into sharing_permissions(owner_id,viewer_id,category,enabled,owner_approved_at,viewer_approved_at) values
 ('00000000-0000-0000-0000-00000000000a','00000000-0000-0000-0000-00000000000b','story',true,now(),now());
insert into activity_events(actor_id,platform,category,source_type,source_ref,occurred_at,dedupe_key) values
 ('00000000-0000-0000-0000-00000000000a','instagram','story','user_shared','r',now(),'k');
insert into user_devices(user_id,device_name) values ('00000000-0000-0000-0000-00000000000a','Pixel');

delete from auth.users where id='00000000-0000-0000-0000-00000000000a';

select is((select count(*)::int from profiles where id='00000000-0000-0000-0000-00000000000a'), 0, 'profile removed');
select is((select count(*)::int from activity_events), 0, 'events removed');
select is((select count(*)::int from friendships), 0, 'friendships removed');
select is((select count(*)::int from sharing_permissions), 0, 'permissions removed');
select is((select count(*)::int from user_devices), 0, 'devices removed');
select * from finish();
rollback;
