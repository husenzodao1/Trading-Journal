/**
 * Клиентҳои Supabase дар сервер — БЕ калиди service_role.
 * - userClient: бо JWT-и корбар → RLS амал мекунад.
 * - serverClient: калиди anon (танҳо маълумоти ҷамъиятии бозор: каталог, шамъҳо).
 * - srv(): амалҳои ҳуқуқдор тавассути функсияҳои SECURITY DEFINER (миграцияи 007),
 *   ки SERVER_RPC_SECRET-ро месанҷанд. Сирр танҳо дар сервер аст.
 */
import 'server-only';
import { createClient, type SupabaseClient, type User } from '@supabase/supabase-js';
import { supabaseEnv } from '../env';
import { HttpError } from '../http';

let server: SupabaseClient | null = null;
export function serverClient(): SupabaseClient {
  if (!server) {
    const { url, anon } = supabaseEnv();
    server = createClient(url, anon, { auth: { persistSession: false, autoRefreshToken: false } });
  }
  return server;
}

export function userClient(jwt: string): SupabaseClient {
  const { url, anon } = supabaseEnv();
  return createClient(url, anon, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: `Bearer ${jwt}` } },
  });
}

/** Даъвати функсияи ҳуқуқдори srv_* бо сирри сервер */
export async function srv<T = unknown>(fn: string, args: Record<string, unknown> = {}): Promise<T> {
  const secret = process.env.SERVER_RPC_SECRET;
  if (!secret) throw new Error('SERVER_RPC_SECRET missing');
  const { data, error } = await serverClient().rpc(fn, { p_secret: secret, ...args });
  if (error) throw error;
  return data as T;
}

export interface AuthCtx { user: User; sb: SupabaseClient; jwt: string }

/** Санҷиши JWT-и Supabase дар ҳар дархости API */
export async function requireUser(req: Request): Promise<AuthCtx> {
  const h = req.headers.get('authorization') || '';
  const jwt = h.toLowerCase().startsWith('bearer ') ? h.slice(7).trim() : '';
  if (!jwt) throw new HttpError(401, 'Ворид нашудаед');
  const { data, error } = await serverClient().auth.getUser(jwt);
  if (error || !data.user) throw new HttpError(401, 'Сессия гузаштааст. Аз нав ворид шавед');
  return { user: data.user, sb: userClient(jwt), jwt };
}
