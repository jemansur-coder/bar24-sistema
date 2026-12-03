import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { migrar, seed } from './logica.js';
import { aplicar, diff } from './sync/patch.js';

// As regras do sistema ficam em logica.js (também usadas pelo servidor em api/).
export * from './logica.js';

// Onde ficam os dados:
// - Com servidor (sistema publicado na Vercel com banco): todos os aparelhos (caixa, cozinha, garçom,
//   tablets das mesas) leem e gravam no mesmo banco, por /api/estado. Cada aparelho manda só o que
//   mudou e busca as mudanças dos outros a cada ~1,5 s.
// - Sem servidor (abrindo o build direto, ou dentro do APK sem endereço configurado): fica no navegador
//   (localStorage) e sincroniza só entre abas do mesmo navegador, como no protótipo.
const KEY = 'bar24-dados-v1';
const KEY_SERVIDOR = 'bar24-servidor-v1'; // cópia local do último estado confirmado pelo servidor
const INTERVALO = 1500;
const SERVIDOR_PADRAO = 'https://bar24-sistema.vercel.app/api';
const Ctx = createContext(null);

function load() {
  try {
    const raw = localStorage.getItem(KEY);
    if (raw) return migrar(JSON.parse(raw));
  } catch (e) { /* sem storage */ }
  return seed();
}
function save(s) {
  try { localStorage.setItem(KEY, JSON.stringify(s)); } catch (e) { /* ignora */ }
}

// endereço da API: mesmo site por padrão; dá para apontar para outro com localStorage "bar24-api"
function paginaPublicaCardapio() {
  if (typeof location === 'undefined') return false;
  return /\/cardapio\/?$/.test(location.pathname) || /^#\/?cardapio(\?|$)/.test(location.hash);
}

export function urlApi() {
  try { const u = localStorage.getItem('bar24-api'); if (u) return u.replace(/\/$/, ''); } catch (e) { /* ignora */ }
  // dentro dos apps Android (cópia do sistema embutida no APK) o servidor é o sistema publicado
  if (typeof location !== 'undefined' && location.hostname === 'app.bar24.local') return SERVIDOR_PADRAO;
  // cópia estática na hospedagem da MindNext (HostGator, sem /api própria): usa o mesmo servidor
  if (typeof location !== 'undefined' && /(^|\.)mindnext\.com\.br$/.test(location.hostname)) return SERVIDOR_PADRAO;
  if (typeof location !== 'undefined' && /^https?:$/.test(location.protocol)) return new URL('api', location.href.split('#')[0].replace(/[^/]*$/, '')).href.replace(/\/$/, '');
  return null;
}
export function cabecalhos() {
  const h = { 'Content-Type': 'application/json' };
  try { const k = localStorage.getItem('bar24-chave'); if (k) h['x-bar24-chave'] = k; } catch (e) { /* ignora */ }
  return h;
}
// Conectar um aparelho ao bar quando o servidor exige chave (BAR24_CHAVE): abrir uma vez o link com ?chave=XXXX
try {
  const m = (location.search + location.hash).match(/[?&]chave=([^&#]+)/);
  if (m) localStorage.setItem('bar24-chave', decodeURIComponent(m[1]));
} catch (e) { /* ignora */ }
const ID_APARELHO = Math.random().toString(36).slice(2, 10);

export function StoreProvider({ children }) {
  const [state, setState] = useState(load);
  const [conexao, setConexao] = useState('local'); // local | conectando | online | offline
  const ref = useRef(state);
  ref.current = state;
  // sincronização com o servidor
  const sync = useRef({ ativo: false, base: null, versao: 0, pendentes: [], enviando: false, seq: 0 });

  // estado da tela = último estado confirmado pelo servidor + mudanças deste aparelho ainda não confirmadas
  const recalcular = useCallback(() => {
    const y = sync.current;
    const s = structuredClone(y.base);
    y.pendentes.forEach((p) => aplicar(s, p.ops));
    ref.current = s;
    setState(s);
    try { localStorage.setItem(KEY_SERVIDOR, JSON.stringify({ versao: y.versao, doc: y.base })); } catch (e) { /* ignora */ }
  }, []);

  const enviar = useCallback(async () => {
    const y = sync.current; const api = urlApi();
    if (!y.ativo || y.enviando || !api) return;
    const p = y.pendentes.find((x) => !x.enviado);
    if (!p) return;
    y.enviando = true;
    try {
      const r = await fetch(api + '/estado', { method: 'POST', headers: cabecalhos(), body: JSON.stringify(p.reiniciar ? { reiniciar: true, origem: p.id } : { ops: p.ops, origem: p.id }) });
      if (!r.ok) throw new Error('HTTP ' + r.status);
      p.enviado = true;
      setConexao('online');
    } catch (e) {
      setConexao('offline');
    } finally {
      y.enviando = false;
    }
    if (y.pendentes.some((x) => !x.enviado)) setTimeout(enviar, p.enviado ? 0 : 3000);
    else buscar();
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const buscar = useCallback(async () => {
    const y = sync.current; const api = urlApi();
    if (!api) return false;
    try {
      const r = await fetch(api + '/estado?desde=' + (y.ativo ? y.versao : 0), { headers: cabecalhos(), cache: 'no-store' });
      if (!r.ok || !(r.headers.get('content-type') || '').includes('json')) return false;
      const d = await r.json();
      if (d.doc) {
        // estado inteiro (primeira conexão ou histórico não alcança): descarta o que já foi confirmado
        y.base = migrar(d.doc); y.versao = d.versao;
        y.pendentes = y.pendentes.filter((p) => !p.enviado);
      } else if (d.ops && d.ops.length) {
        d.ops.forEach((o) => {
          aplicar(y.base, o.ops);
          y.versao = o.versao;
          y.pendentes = y.pendentes.filter((p) => p.id !== o.origem);
        });
      } else {
        if (conexaoRef.current !== 'online') setConexao('online');
        return true;
      }
      y.ativo = true;
      setConexao('online');
      recalcular();
      return true;
    } catch (e) {
      if (y.ativo) setConexao('offline');
      return false;
    }
  }, [recalcular]);
  const conexaoRef = useRef(conexao);
  conexaoRef.current = conexao;

  useEffect(() => {
    // cardápio público (/cardapio): qualquer pessoa abre sem acesso ao sistema; não baixa os dados do bar,
    // só o cardápio por /api/cardapio
    if (paginaPublicaCardapio()) return undefined;
    let parar = false; let t = null;
    // começa com a cópia local do servidor (abre rápido e funciona sem internet), depois confirma
    try {
      const c = JSON.parse(localStorage.getItem(KEY_SERVIDOR) || 'null');
      if (c && c.doc) { const y = sync.current; y.base = migrar(c.doc); y.versao = c.versao; }
    } catch (e) { /* ignora */ }
    setConexao(urlApi() ? 'conectando' : 'local');
    (async () => {
      const ok = await buscar();
      if (parar) return;
      if (!ok) {
        // sem servidor: modo local (protótipo)
        sync.current.ativo = false; setConexao('local');
        return;
      }
      const ciclo = async () => { if (parar) return; await buscar(); t = setTimeout(ciclo, document.hidden ? INTERVALO * 4 : INTERVALO); };
      t = setTimeout(ciclo, INTERVALO);
    })();
    const onStorage = (e) => { if (!sync.current.ativo && e.key === KEY && e.newValue) setState(JSON.parse(e.newValue)); };
    window.addEventListener('storage', onStorage);
    return () => { parar = true; clearTimeout(t); window.removeEventListener('storage', onStorage); };
  }, [buscar]);

  const act = useCallback((fn) => {
    const antes = ref.current;
    const draft = structuredClone(antes);
    const r = fn(draft);
    ref.current = draft;
    setState(draft);
    const y = sync.current;
    if (y.ativo) {
      const ops = diff(antes, draft);
      if (ops.length) { y.pendentes.push({ id: ID_APARELHO + ':' + ++y.seq, ops }); enviar(); }
    } else save(draft);
    return r;
  }, [enviar]);

  const reset = useCallback(() => {
    const s = seed(); const y = sync.current;
    if (y.ativo) { y.pendentes.push({ id: ID_APARELHO + ':' + ++y.seq, ops: [{ op: 'set', path: [], value: s }], reiniciar: true }); ref.current = s; setState(s); enviar(); return; }
    ref.current = s; setState(s); save(s);
  }, [enviar]);

  return <Ctx.Provider value={{ s: state, act, reset, conexao }}>{children}</Ctx.Provider>;
}

export const useStore = () => useContext(Ctx);

export function useNow(ms = 1000) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const t = setInterval(() => setNow(Date.now()), ms); return () => clearInterval(t); }, [ms]);
  return now;
}
