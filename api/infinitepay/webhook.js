// POST /api/infinitepay/webhook  (chamado pela InfinitePay quando o pagamento é aprovado)
// Corpo: { invoice_slug, amount, paid_amount, installments, capture_method, transaction_nsu, order_nsu, receipt_url, items }
// Não exige a chave do bar (a InfinitePay não a conhece). Segurança: o aviso só vale depois de
// conferido em /payment_check com o handle da conta, e o order_nsu tem que ser um pedido nosso.
// 200 = recebido; 400 = a InfinitePay tenta de novo mais tarde.
import { confirmar } from '../../server/infinitepay.js';
import { corpo, responder } from '../../server/http.js';

export default async function handler(req, res) {
  if (req.method !== 'POST') return responder(res, 405, { erro: 'metodo' });
  try {
    const b = await corpo(req);
    const r = await confirmar({
      pedido: b.order_nsu, transacao: b.transaction_nsu, slug: b.invoice_slug || b.slug,
      metodo: b.capture_method, parcelas: b.installments, recibo: b.receipt_url,
    }, 'infinitepay-webhook');
    // pedido que não é nosso: responde 200 para a InfinitePay não insistir
    if (r.ok || r.motivo === 'pedido-desconhecido') return responder(res, 200, { ok: true });
    return responder(res, 400, { ok: false, motivo: r.motivo });
  } catch (e) {
    console.error('webhook InfinitePay', e);
    return responder(res, 400, { ok: false, motivo: 'erro' });
  }
}
