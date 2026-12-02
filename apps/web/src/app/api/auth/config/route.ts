/** GET /api/auth/config — public sign-in settings for the apps (no secrets: anon key and OAuth client id are public) */
import { ok, route } from '@/lib/http';
import { authMode } from '@/lib/supabase/server';

export const dynamic = 'force-dynamic';

export const GET = route(async () => ok({
  mode: authMode(),
  google_client_id: process.env.GOOGLE_WEB_CLIENT_ID ?? null,
  supabase_url: process.env.NEXT_PUBLIC_SUPABASE_URL ?? null,
  supabase_anon_key: process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY ?? null,
  app_name: 'Trade Atlas',
}));
