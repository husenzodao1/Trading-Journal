'use client';
/** Клиенти браузерии Supabase (танҳо калиди anon — бехатар) */
import { createClient, type SupabaseClient } from '@supabase/supabase-js';

let client: SupabaseClient | null = null;
export function sb(): SupabaseClient {
  if (!client) {
    const url = process.env.NEXT_PUBLIC_SUPABASE_URL ?? '';
    const anon = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY ?? '';
    client = createClient(url || 'http://localhost:54321', anon || 'public-anon-key', { auth: { persistSession: true, autoRefreshToken: true, storageKey: 'tj-auth' } });
  }
  return client;
}
export const supabaseConfigured = () => !!process.env.NEXT_PUBLIC_SUPABASE_URL && !!process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
