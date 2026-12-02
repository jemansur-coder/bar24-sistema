// POST /api/acao  { acao, args, operador, origem }  -> { versao, resultado }
// Executa no servidor uma das regras do sistema (objeto A de src/logica.js), as mesmas usadas
// pelas telas web. É a porta de entrada dos apps nativos (ex.: app do garçom na maquininha GetNet).
import { A, setOperadorAtual } from '../src/logica.js';
import { diff } from '../src/sync/patch.js';
import { alterar } from '../server/armazem.js';
import { autorizado, corpo, permitirCors, responder } from '../server/http.js';

export default async function handler(req, res) {
  if (permitirCors(req, res) || !autorizado(req, res)) return;
  if (req.method !== 'POST') return responder(res, 405, { erro: 'metodo' });
  try {
    const b = await corpo(req);
    const fn = Object.prototype.hasOwnProperty.call(A, b.acao) ? A[b.acao] : null;
    if (typeof fn !== 'function') return responder(res, 400, { erro: 'acao', mensagem: 'Ação desconhecida: ' + b.acao });
    const args = Array.isArray(b.args) ? b.args : [];
    const r = await alterar((doc) => {
      const antes = structuredClone(doc);
      setOperadorAtual(b.operador ? { nome: String(b.operador) } : null);
      let resultado;
      try { resultado = fn(doc, ...args); } finally { setOperadorAtual(null); }
      return { ops: diff(antes, doc), resultado: resultado === undefined ? null : resultado };
    }, String(b.origem || 'app'));
    return responder(res, 200, { versao: r.versao, resultado: r.resultado });
  } catch (e) {
    return responder(res, 500, { erro: 'servidor', mensagem: String(e && e.message || e) });
  }
}
