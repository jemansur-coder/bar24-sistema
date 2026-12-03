// GET /api/infinitepay/retorno?order_nsu=&transaction_nsu=&slug=&capture_method=&receipt_url=
// Página para onde a InfinitePay manda o cliente depois de pagar. Confere o pagamento (mesma regra do
// webhook) e mostra o resultado. No tablet, o app fecha o checkout sozinho ao chegar aqui.
import { confirmar } from '../../server/infinitepay.js';

const esc = (s) => String(s || '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

export default async function handler(req, res) {
  const q = new URL(req.url, 'http://x').searchParams;
  let r = { ok: false };
  try {
    r = await confirmar({
      pedido: q.get('order_nsu'), transacao: q.get('transaction_nsu'), slug: q.get('slug') || q.get('invoice_slug'),
      metodo: q.get('capture_method'), recibo: q.get('receipt_url'),
    }, 'infinitepay-retorno');
  } catch (e) { console.error('retorno InfinitePay', e); }
  const recibo = q.get('receipt_url');
  const titulo = r.ok ? 'Pagamento aprovado!' : 'Estamos confirmando seu pagamento';
  const texto = r.ok ? (r.quitada ? 'Conta encerrada. Obrigado e volte sempre!' : 'Pagamento lançado na sua conta.') : 'Se o pagamento foi feito, ele aparece na conta da mesa em instantes.';
  res.statusCode = 200;
  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.end(`<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Bar 24 Horas</title>
<style>body{margin:0;font-family:system-ui,sans-serif;background:#f6f4ef;color:#1b1b1b;display:grid;place-items:center;min-height:100vh;text-align:center;padding:24px;box-sizing:border-box}
.c{max-width:420px}.ok{width:72px;height:72px;border-radius:50%;background:${r.ok ? '#2e7d32' : '#b7791f'};color:#fff;font-size:40px;display:grid;place-items:center;margin:0 auto 16px}
h1{font-size:26px;margin:0 0 8px;color:${r.ok ? '#2e7d32' : '#8a5a00'}}p{font-size:17px;color:#555}a{color:#b7791f}</style></head>
<body><div class="c"><div class="ok">${r.ok ? '✓' : '…'}</div><h1>${titulo}</h1><p>${texto}</p>${recibo && /^https:\/\//.test(recibo) ? `<p><a href="${esc(recibo)}">Ver comprovante</a></p>` : ''}</div></body></html>`);
}
