// Dzióbek Pracka – przekaźnik serduszek (Cloudflare Worker)
// Aplikacja wysyła tu serduszko, a Worker od razu przekazuje je do ntfy.sh.
// Sekrety Workera (Settings → Variables and Secrets):
//   KEY          – dowolny długi klucz; ten sam wpisujesz w aplikacji jako „Klucz przekaźnika”
//   NTFY_TOPICS  – oba kanały „Mój kanał”, oddzielone spacją
//   NTFY_TOKEN   – (opcjonalnie) token konta ntfy.sh, zaczyna się od tk_

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, X-Key',
};

const reply = (text, status = 200) => new Response(text, { status, headers: CORS });

async function sha256(text) {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map(b => b.toString(16).padStart(2, '0')).join('');
}

export default {
  async fetch(req, env) {
    if (req.method === 'OPTIONS') return new Response(null, { headers: CORS });
    if (req.method !== 'POST') return reply('Dzióbek – przekaźnik działa');
    if (!env.KEY || req.headers.get('X-Key') !== env.KEY) return reply('Zły klucz', 403);

    let p;
    try { p = await req.json(); } catch { return reply('Zły JSON', 400); }

    let topic = '';
    for (const t of String(env.NTFY_TOPICS || '').split(/[\s,;]+/).filter(Boolean)) {
      if ((await sha256(t)) === p.h) topic = t;
    }
    if (!topic) return reply('Nieznany kanał – dopisz go do NTFY_TOPICS', 404);

    const headers = { 'Content-Type': 'application/json' };
    if (env.NTFY_TOKEN) headers.Authorization = 'Bearer ' + env.NTFY_TOKEN;

    const r = await fetch('https://ntfy.sh/', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        topic,
        title: String(p.title || '').slice(0, 80),
        message: String(p.msg || '').slice(0, 300),
        priority: 4,
        icon: typeof p.icon === 'string' && p.icon.startsWith('https://') ? p.icon : undefined,
      }),
    });
    return r.ok ? reply('ok') : reply('ntfy ' + r.status + ' ' + (await r.text()).slice(0, 200), 502);
  },
};
