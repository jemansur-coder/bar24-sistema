// POST /api/infinitepay/link  { mesaId, comandaId?, valor? }  -> { pedido, url, valor, comanda }
// Chamado pelo botão "Pagar minha conta" do tablet da mesa. A chave da InfinitePay fica só no servidor.
import { criarLink } from '../../server/infinitepay.js';
import { autorizado, corpo, permitirCors, responder } from '../../server/http.js';

export default async function handler(req, res) {
  if (permitirCors(req, res) || !autorizado(req, res)) return;
  if (req.method !== 'POST') return responder(res, 405, { erro: 'metodo' });
  try {
    const b = await corpo(req);
    const r = await criarLink(req, { mesaId: b.mesaId, comandaId: b.comandaId, valor: b.valor });
    return responder(res, r.erro ? (r.erro === 'infinitepay' ? 502 : 400) : 200, r);
  } catch (e) {
    return responder(res, 500, { erro: 'servidor', mensagem: String(e && e.message || e) });
  }
}
