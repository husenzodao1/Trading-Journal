'use client';
/** Воридшавӣ / бақайдгирӣ (Supabase Auth, почта + рамз) */
import { useState } from 'react';
import { Loader2 } from 'lucide-react';
import { sb, supabaseConfigured } from '@/lib/client/supabase';

const ERR: Record<string, string> = {
  'Invalid login credentials': 'Почта ё рамз нодуруст аст',
  'User already registered': 'Ин почта аллакай сабт шудааст',
  'Email not confirmed': 'Почтаро тасдиқ кунед (паёмро дар қуттӣ санҷед)',
};

export function AuthScreen() {
  const [mode, setMode] = useState<'in' | 'up'>('in');
  const [email, setEmail] = useState('');
  const [pw, setPw] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ t: string; err: boolean } | null>(null);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (pw.length < 8) return setMsg({ t: 'Рамз бояд ҳадди ақал 8 аломат бошад', err: true });
    setBusy(true); setMsg(null);
    const r = mode === 'in' ? await sb().auth.signInWithPassword({ email, password: pw }) : await sb().auth.signUp({ email, password: pw, options: { emailRedirectTo: location.origin } });
    setBusy(false);
    if (r.error) return setMsg({ t: ERR[r.error.message] ?? 'Хатогӣ рух дод. Дубора кӯшиш кунед', err: true });
    if (mode === 'up' && !r.data.session) setMsg({ t: 'Ба почтаи худ пайванди тасдиқро фиристодем', err: false });
  };

  return (
    <div className="flex min-h-[100dvh] items-center justify-center bg-canvas p-4">
      <form onSubmit={submit} className="animate-pop flex w-full max-w-sm flex-col gap-3.5 rounded-card border border-hairline bg-surface p-6 text-xs">
        <div className="mb-1">
          <h1 className="text-base font-semibold text-txt-primary">{mode === 'in' ? 'Воридшавӣ' : 'Бақайдгирӣ'}</h1>
          <p className="mt-1 text-txt-secondary">Журнали савдо ва таҳлилгари AI</p>
        </div>
        {!supabaseConfigured() && <p className="rounded-ctl border border-amber/40 bg-canvas p-2.5 text-amber">Supabase ҳанӯз танзим нашудааст.</p>}
        <div>
          <label className="mb-1 block text-[11px] text-txt-secondary">Почтаи электронӣ</label>
          <input type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} className="w-full rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-primary" />
        </div>
        <div>
          <label className="mb-1 block text-[11px] text-txt-secondary">Рамз</label>
          <input type="password" required minLength={8} autoComplete={mode === 'in' ? 'current-password' : 'new-password'} value={pw} onChange={(e) => setPw(e.target.value)} className="w-full rounded-ctl border border-hairline bg-canvas px-3 py-2 text-txt-primary" />
        </div>
        {msg && <p className={msg.err ? 'text-danger' : 'text-emerald'}>{msg.t}</p>}
        <button type="submit" disabled={busy} className="flex items-center justify-center gap-1.5 rounded-ctl bg-emerald py-2 font-semibold text-canvas transition-colors hover:bg-emerald-hover disabled:opacity-60">{busy && <Loader2 className="h-3.5 w-3.5 animate-spin" />}{mode === 'in' ? 'Ворид шудан' : 'Сабт шудан'}</button>
        <button type="button" onClick={() => { setMode(mode === 'in' ? 'up' : 'in'); setMsg(null); }} className="text-txt-secondary transition-colors hover:text-emerald">{mode === 'in' ? 'Ҳисоб надоред? Бақайдгирӣ' : 'Ҳисоб доред? Воридшавӣ'}</button>
      </form>
    </div>
  );
}
