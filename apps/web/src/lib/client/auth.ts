'use client';
/**
 * Web sign-in (Google via Supabase OAuth). In owner mode (AUTH_MODE=owner) no sign-in is needed.
 * The session is kept by supabase-js (auto refresh); every API call carries the Bearer token.
 */
import { createClient, type SupabaseClient } from '@supabase/supabase-js';
import { getLang } from '@/lib/i18n';

export interface AuthConfig { mode: 'owner' | 'google'; google_client_id: string | null; supabase_url: string | null; supabase_anon_key: string | null }
let cfgP: Promise<AuthConfig> | null = null;
let client: SupabaseClient | null = null;

export function authConfig(): Promise<AuthConfig> {
  cfgP ??= fetch('/api/auth/config').then((r) => r.json() as Promise<AuthConfig>).catch(() => ({ mode: 'owner', google_client_id: null, supabase_url: null, supabase_anon_key: null }) as AuthConfig);
  return cfgP;
}

async function sb(): Promise<SupabaseClient | null> {
  const c = await authConfig();
  if (c.mode !== 'google' || !c.supabase_url || !c.supabase_anon_key) return null;
  client ??= createClient(c.supabase_url, c.supabase_anon_key, { auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true, flowType: 'pkce' } });
  return client;
}

/** null → owner mode (no token needed) */
export async function accessToken(): Promise<string | null> {
  const c = await sb();
  if (!c) return null;
  const { data } = await c.auth.getSession();
  return data.session?.access_token ?? null;
}

export async function needsSignIn(): Promise<boolean> {
  const c = await sb();
  if (!c) return false;
  const { data } = await c.auth.getSession();
  return !data.session;
}

export async function signInWithGoogle() {
  const c = await sb();
  if (!c) return;
  await c.auth.signInWithOAuth({ provider: 'google', options: { redirectTo: location.origin } });
}

export async function signOut() {
  const c = await sb();
  await c?.auth.signOut();
  location.reload();
}

export async function sessionEmail(): Promise<string | null> {
  const c = await sb();
  if (!c) return null;
  return (await c.auth.getSession()).data.session?.user.email ?? null;
}

/** Headers for every API request: language + Bearer token (Google mode) */
export async function authHeaders(): Promise<Record<string, string>> {
  const h: Record<string, string> = { 'x-lang': getLang() };
  const tk = await accessToken();
  if (tk) h.Authorization = `Bearer ${tk}`;
  return h;
}
