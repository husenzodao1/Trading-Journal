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

/**
 * Реҷаи ЯК СОҲИБ (бе бақайдгирӣ ва воридшавӣ): сервер бо ҳисоби OWNER_EMAIL/OWNER_PASSWORD
 * (танҳо дар Vercel) ворид мешавад ва токенро то анҷоми мӯҳлат нигоҳ медорад.
 * RLS ва тағйирнопазирӣ бетағйир кор мекунанд.
 */
let owner: { user: User; jwt: string; exp: number } | null = null;
let ownerPending: Promise<{ user: User; jwt: string; exp: number }> | null = null;

async function ownerSession() {
  if (owner && owner.exp - 120 > Date.now() / 1000) return owner;
  if (!ownerPending) {
    ownerPending = (async () => {
      const email = process.env.OWNER_EMAIL, password = process.env.OWNER_PASSWORD;
      if (!email || !password) throw new HttpError(500, 'Ҳисоби соҳиб танзим нашудааст');
      const { url, anon } = supabaseEnv();
      const c = createClient(url, anon, { auth: { persistSession: false, autoRefreshToken: false } });
      const { data, error } = await c.auth.signInWithPassword({ email, password });
      if (error || !data.session) throw new HttpError(500, 'Ҳисоби соҳиб дастнорас аст');
      owner = { user: data.session.user, jwt: data.session.access_token, exp: data.session.expires_at ?? Date.now() / 1000 + 3000 };
      return owner;
    })().finally(() => { ownerPending = null; });
  }
  return ownerPending;
}

// eslint-disable-next-line @typescript-eslint/no-unused-vars
export async function requireUser(_req?: Request): Promise<AuthCtx> {
  const o = await ownerSession();
  return { user: o.user, sb: userClient(o.jwt), jwt: o.jwt };
}
