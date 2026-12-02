// GET  /api/estado?desde=N  -> { versao, ops: [{versao, ops, origem}] }  ou  { versao, doc } (estado inteiro)
// POST /api/estado  { ops, origem }  -> { versao }   (mudanças feitas na tela de um aparelho)
import { aplicar } from '../src/sync/patch.js';
import { alterar, ler, opsDesde, reiniciar } from '../server/armazem.js';
import { autorizado, corpo, permitirCors, responder } from '../server/http.js';

export default async function handler(req, res) {
  if (permitirCors(req, res) || !autorizado(req, res)) return;
  try {
    if (req.method === 'GET') {
      const q = new URL(req.url, 'http://x').searchParams;
      const desde = Number(q.get('desde') || 0);
      if (desde > 0) {
        const lista = await opsDesde(desde);
        if (lista) return responder(res, 200, { versao: lista.length ? lista[lista.length - 1].versao : desde, ops: lista });
      }
      const { versao, doc } = await ler();
      return responder(res, 200, { versao, doc });
    }
    if (req.method === 'POST') {
      const b = await corpo(req);
      if (b.reiniciar) { const r = await reiniciar(String(b.origem || '')); return responder(res, 200, { versao: r.versao }); }
      if (!Array.isArray(b.ops)) return responder(res, 400, { erro: 'ops' });
      const r = await alterar((doc) => { aplicar(doc, b.ops); return { ops: b.ops, resultado: null }; }, String(b.origem || ''));
      return responder(res, 200, { versao: r.versao });
    }
    return responder(res, 405, { erro: 'metodo' });
  } catch (e) {
    return responder(res, 500, { erro: 'servidor', mensagem: String(e && e.message || e) });
  }
}
