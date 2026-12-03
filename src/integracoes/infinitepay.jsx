import { useEffect, useState } from 'react';
import { brl, cabecalhos, urlApi, useStore } from '../store.jsx';
import { Modal } from '../ui.jsx';
import { QR } from '../qr.jsx';

// Pagamento da conta pelo tablet da mesa com o checkout da InfinitePay (Pix ou cartão de crédito).
// O tablet pede o link ao servidor (/api/infinitepay/link), que guarda a chave da InfinitePay.
// A baixa na comanda e no financeiro é feita pelo servidor quando a InfinitePay confirma (webhook);
// o tablet só acompanha o estado sincronizado (s.checkouts) para mostrar "Pagamento aprovado".
//
// Liga quando a página é aberta com ?pagar=infinitepay (o APK "Bar 24 Mesa InfinitePay" já abre assim).
export const pagaInfinitePay = () => {
  try { return /pagar=infinitepay/i.test(window.location.search + window.location.hash); } catch (e) { return false; }
};

const temCheckoutNativo = () => { try { return typeof window.Android?.abrirCheckout === 'function'; } catch (e) { return false; } };

export function PagarInfinitePay({ comanda, valor, mesaNome, onClose }) {
  const { s } = useStore();
  const [link, setLink] = useState(null);
  const [erro, setErro] = useState('');
  const ck = link && (s.checkouts || []).find((x) => x.id === link.pedido);
  const pago = ck?.status === 'pago';

  useEffect(() => {
    let vivo = true;
    const api = urlApi();
    if (!api) { setErro('Este tablet não está ligado ao servidor do bar. Chame o garçom para pagar.'); return undefined; }
    fetch(api + '/infinitepay/link', { method: 'POST', headers: cabecalhos(), body: JSON.stringify({ mesaId: comanda.mesaId, comandaId: comanda.id, valor }) })
      .then((r) => r.json().catch(() => ({ erro: 'resposta', mensagem: 'Resposta inválida do servidor (' + r.status + ').' })))
      .then((r) => { if (!vivo) return; if (r.erro || !r.url) setErro(r.mensagem || 'Não foi possível gerar o pagamento.'); else setLink(r); })
      .catch(() => vivo && setErro('Sem conexão com o servidor. Tente de novo ou chame o garçom.'));
    return () => { vivo = false; };
  }, [comanda.id, valor]);

  // aprovado: fecha o checkout aberto por cima (app) e mostra a confirmação
  useEffect(() => { if (pago) { try { window.Android?.fecharCheckout?.(); } catch (e) { /* ignora */ } } }, [pago]);

  const abrirAqui = () => {
    if (temCheckoutNativo()) window.Android.abrirCheckout(link.url);
    else window.open(link.url, '_blank', 'noopener');
  };

  if (pago) return (
    <Modal titulo="Pagamento aprovado!" onClose={onClose}>
      <div className="col" style={{ alignItems: 'center', textAlign: 'center', gap: 8 }}>
        <div aria-hidden="true" style={{ width: 72, height: 72, borderRadius: '50%', background: 'var(--ok)', color: '#fff', fontSize: 40, display: 'grid', placeItems: 'center' }}>✓</div>
        <b className="display ok" style={{ fontSize: 22 }}>{brl(ck.valor)} recebido {ck.metodo === 'pix' ? 'no Pix' : 'no cartão de crédito'}</b>
        <span>{mesaNome} · Comanda {comanda.numero} {comanda.status === 'fechada' || !s.comandas.some((c) => c.id === comanda.id && c.status === 'aberta') ? 'encerrada' : 'atualizada'}</span>
        <span className="small muted">Obrigado! O caixa já recebeu o pagamento.</span>
      </div>
      <button type="button" className="btn primary big" onClick={onClose}>Concluir</button>
    </Modal>
  );

  return (
    <Modal titulo={'Pagar ' + brl(valor)} onClose={onClose}>
      {erro && (
        <div className="col" style={{ gap: 10 }}>
          <b className="bad">{erro}</b>
          <button type="button" className="btn" onClick={onClose}>Voltar</button>
        </div>
      )}
      {!erro && !link && <div className="empty">Gerando o pagamento seguro…</div>}
      {!erro && link && (
        <div className="col" style={{ gap: 14 }}>
          <button type="button" className="btn primary big" onClick={abrirAqui}>Pagar aqui no tablet</button>
          <div className="row" style={{ gap: 14, alignItems: 'center' }}>
            <QR texto={link.url} tamanho={150} titulo="QR Code para pagar no celular" />
            <span>Ou aponte a câmera do <b>seu celular</b> para pagar por lá.</span>
          </div>
          <span className="small muted">Pix ou cartão de crédito (à vista ou parcelado), no ambiente seguro da InfinitePay. Para débito ou aproximação, peça a maquininha ao garçom.</span>
          <div className="row" style={{ gap: 8, alignItems: 'center' }}>
            <span className="dot" aria-hidden="true" style={{ width: 10, height: 10, borderRadius: '50%', background: 'var(--accent, #f5a524)', animation: 'pulse 1.4s infinite' }} />
            <span className="small">Aguardando a confirmação do pagamento…</span>
          </div>
        </div>
      )}
    </Modal>
  );
}
