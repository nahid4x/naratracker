-- Fix: owner could set viewer_approved_at themselves via UPDATE (forging the friend's consent).
-- Only approve_share() (SECURITY DEFINER) may write viewer_approved_at.
revoke update on public.sharing_permissions from authenticated;
grant update (enabled, paused, revoked_at, owner_approved_at) on public.sharing_permissions to authenticated;
