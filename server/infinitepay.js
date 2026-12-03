// Integração com o checkout da InfinitePay (link de pagamento + webhook).
// Documentação oficial: https://www.infinitepay.io/checkout-documentacao
//
// Variáveis de ambiente (só no servidor, NUNCA no APK):
//   INFINITEPAY_HANDLE   InfiniteTag da conta que recebe, sem o "$" (obrigatória: a conferência do pagamento exige)
//   INFINITEPAY_API_KEY  chave "inchk_..." (opcional, recomendada: permite link de uso único, validade e Pix ligado)
//   BAR24_URL_PUBLICA    endereço público do sistema (opcional; padrão = endereço que recebeu o pedido)
//   INFINITEPAY_VALIDADE_MIN  minutos de validade do link (padrão 30; só vale com a API key)
//
// Fluxo: tablet -> POST /api/infinitepay/link -> InfinitePay cria o link -> cliente paga (Pix ou crédito)
//   -> InfinitePay chama /api/infinitepay/webhook (e o navegador volta em /api/infinitepay/retorno)
//   -> servidor confere em /payment_check -> A.checkoutPago dá baixa na comanda e no financeiro.
import { A, totalComanda, uid } from '../src/logica.js';
import { diff } from '../src/sync/patch.js';
import { alterar, ler } from './armazem.js';

const BASE = process.env.INFINITEPAY_BASE || 'https://api.checkout.infinitepay.io'; // INFINITEPAY_BASE só para testes
const MINIMO = 1; // R$ 1,00 é o mínimo aceito pelo checkout

export const handle = () => String(process.env.INFINITEPAY_HANDLE || '').trim().replace(/^\$/, '');
const chaveApi = () => String(process.env.INFINITEPAY_API_KEY || '').trim();
export const configurado = () => !!handle();

export function urlPublica(req) {
  const env = String(process.env.BAR24_URL_PUBLICA || '').trim().replace(/\/$/, '');
  if (env) return env;
  const h = req.headers || {};
  const host = h['x-forwarded-host'] || h.host || 'localhost';
  const proto = h['x-forwarded-proto'] || (/^localhost|^127\./.test(host) ? 'http' : 'https');
  return proto.split(',')[0] + '://' + String(host).split(',')[0];
}

async function chamar(caminho, corpo) {
  const h = { 'Content-Type': 'application/json', Accept: 'application/json' };
  if (chaveApi()) h['X-Api-Key'] = chaveApi();
  const r = await fetch(BASE + caminho, { method: 'POST', headers: h, body: JSON.stringify(corpo), signal: AbortSignal.timeout(15000) });
  const texto = await r.text();
  let dados = null;
  try { dados = JSON.parse(texto); } catch (e) { dados = { bruto: texto.slice(0, 500) }; }
  return { status: r.status, dados };
}

// a resposta de /links traz a URL do checkout; a documentação não fixa o nome do campo, então procura
export function acharUrl(o) {
  if (!o || typeof o !== 'object') return '';
  for (const k of ['url', 'link', 'checkout_url', 'payment_url']) if (typeof o[k] === 'string' && /^https?:\/\//.test(o[k])) return o[k];
  for (const v of Object.values(o)) { const u = typeof v === 'object' ? acharUrl(v) : ''; if (u) return u; }
  return '';
}

async function mudar(fn, origem) {
  return alterar((doc) => {
    const antes = structuredClone(doc);
    const resultado = fn(doc);
    return { ops: diff(antes, doc), resultado: resultado === undefined ? null : resultado };
  }, origem);
}

// ------------------------------------------------------------------ criar link
// valor em reais; sem valor = tudo o que falta pagar. Reaproveita um link aberto do mesmo valor.
export async function criarLink(req, { mesaId, comandaId, valor }) {
  if (!configurado()) return { erro: 'nao-configurado', mensagem: 'Pagamento pelo tablet ainda não configurado no servidor (falta INFINITEPAY_HANDLE).' };
  const { doc } = await ler();
  const c = doc.comandas.find((x) => x.status === 'aberta' && (comandaId ? x.id === comandaId : x.mesaId === mesaId));
  if (!c) return { erro: 'sem-comanda', mensagem: 'Nenhuma conta aberta nesta mesa.' };
  const t = totalComanda(c, doc.config);
  const v = Math.round(Math.min(t.falta, Number(valor) > 0 ? Number(valor) : t.falta) * 100) / 100;
  if (v < MINIMO) return { erro: 'valor', mensagem: 'O valor mínimo para pagar pelo tablet é R$ 1,00.' };

  const agora = Date.now();
  const aberto = (doc.checkouts || []).find((x) => x.comandaId === c.id && x.status === 'aberto' && Math.abs(x.valor - v) < 0.005
    && (x.validoAte ? x.validoAte - agora > 5 * 60000 : agora - x.criadoEm < 20 * 60000));
  if (aberto) return { pedido: aberto.id, url: aberto.url, valor: aberto.valor, comanda: c.numero };

  const pedido = ('B24-' + c.numero + '-' + uid('').slice(1)).toUpperCase();
  const base = urlPublica(req);
  const mesaNome = (doc.mesasSalao || []).find((m) => m.id === c.mesaId)?.nome || 'Mesa';
  const corpo = {
    handle: handle(),
    order_nsu: pedido,
    items: [{ quantity: 1, price: Math.round(v * 100), description: `Consumo ${mesaNome} - comanda ${c.numero}`.slice(0, 120) }],
    redirect_url: base + '/api/infinitepay/retorno',
    webhook_url: base + '/api/infinitepay/webhook',
  };
  let validoAte = null;
  if (chaveApi()) {
    const min = Number(process.env.INFINITEPAY_VALIDADE_MIN || 30);
    validoAte = agora + min * 60000;
    corpo.options = { single_payment: true, require_delivery_address: false, payment_methods_enabled: ['credit_card', 'pix'], valid_until: new Date(validoAte).toISOString() };
  }
  const r = await chamar('/links', corpo);
  const url = acharUrl(r.dados);
  if (r.status >= 300 || !url) {
    console.error('InfinitePay /links', r.status, JSON.stringify(r.dados));
    const desab = JSON.stringify(r.dados || '').includes('external_checkout_not_enabled');
    return { erro: 'infinitepay', status: r.status, mensagem: desab ? 'Ative "Checkout integrado" no app da InfinitePay.' : 'A InfinitePay não criou o link (' + r.status + ').', detalhe: r.dados };
  }
  await mudar((d) => A.checkoutCriado(d, { pedido, comandaId: c.id, valor: v, url, validoAte }), 'infinitepay');
  return { pedido, url, valor: v, comanda: c.numero };
}

// ------------------------------------------------------------------ conferir e dar baixa
// Usado pelo webhook e pelo retorno do navegador. Nunca confia no aviso: pergunta à InfinitePay.
export async function confirmar({ pedido, transacao, slug, metodo, parcelas, recibo }, origem) {
  if (!configurado()) return { ok: false, motivo: 'nao-configurado' };
  if (!pedido || !transacao || !slug) return { ok: false, motivo: 'dados-incompletos' };
  const { doc } = await ler();
  const ck = (doc.checkouts || []).find((x) => x.id === pedido);
  if (!ck) return { ok: false, motivo: 'pedido-desconhecido' };
  if (ck.status === 'pago') return { ok: true, repetido: true, quitada: true, mesaId: ck.mesaId };

  const r = await chamar('/payment_check', { handle: handle(), order_nsu: pedido, transaction_nsu: transacao, slug });
  const p = r.dados || {};
  if (r.status >= 300 || !p.success || !p.paid) {
    console.error('InfinitePay /payment_check', r.status, JSON.stringify(p));
    return { ok: false, motivo: 'nao-pago', status: r.status };
  }
  // o valor cobrado tem que ser o do link (paid_amount pode ser maior quando o cliente paga os juros do parcelado)
  if (Number(p.amount) !== Math.round(ck.valor * 100)) {
    console.error('InfinitePay valor diferente', pedido, p.amount, ck.valor);
    return { ok: false, motivo: 'valor-diferente' };
  }
  const res = await mudar((d) => A.checkoutPago(d, pedido, {
    transacao, slug, recibo: recibo || '',
    metodo: p.capture_method || metodo || '', parcelas: Number(p.installments || parcelas || 1),
    valorPago: p.paid_amount != null ? Number(p.paid_amount) / 100 : null,
  }), origem);
  return { ...(res.resultado || {}), mesaId: ck.mesaId };
}
