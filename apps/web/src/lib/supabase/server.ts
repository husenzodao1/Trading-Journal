/**
 * Клиентҳои Supabase дар сервер.
 * - userClient: бо JWT-и корбар → RLS амал мекунад (бехатар).
 * - adminClient: service_role → танҳо барои кэши шамъҳо, каталог, MT5 sync.
 */
import 'server-only';
import { createClient, type SupabaseClient, type User } from '@supabase/supabase-js';
import { supabaseEnv } from '../env';
import { HttpError } from '../http';

let admin: SupabaseClient | null = null;
export function adminClient(): SupabaseClient {
  if (!admin) {
    const { url, service } = supabaseEnv();
    admin = createClient(url, service, { auth: { persistSession: false, autoRefreshToken: false } });
  }
  return admin;
}

export function userClient(jwt: string): SupabaseClient {
  const { url, anon } = supabaseEnv();
  return createClient(url, anon, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: `Bearer ${jwt}` } },
  });
}

export interface AuthCtx { user: User; sb: SupabaseClient; jwt: string }

/** Санҷиши JWT-и Supabase дар ҳар /api/* */
export async function requireUser(req: Request): Promise<AuthCtx> {
  const h = req.headers.get('authorization') || '';
  const jwt = h.toLowerCase().startsWith('bearer ') ? h.slice(7).trim() : '';
  if (!jwt) throw new HttpError(401, 'Ворид нашудаед');
  const { data, error } = await adminClient().auth.getUser(jwt);
  if (error || !data.user) throw new HttpError(401, 'Сессия гузаштааст. Аз нав ворид шавед');
  return { user: data.user, sb: userClient(jwt), jwt };
}
