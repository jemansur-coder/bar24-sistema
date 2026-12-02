import { useEffect, useRef, useState } from 'react';
import { A, useStore } from './store.jsx';
import { anunciosNoAr } from './anunciosDados.js';
import logoMindNext from './assets/mindnext.png';

// logos que vêm junto com o sistema (o anúncio guarda só a chave, assim o endereço da imagem
// continua certo depois de uma nova versão do site)
export const LOGOS_FIXOS = { mindnext: logoMindNext };
import { Logo } from './ui.jsx';
import { QR } from './qr.jsx';

// Vitrine do tablet da mesa: quando o tablet fica parado, a tela se divide entre
// o carrossel de anúncios das empresas parceiras e o atalho grande para o cardápio do bar.
// Depois de algumas voltas no carrossel a tela descansa (escura) para poupar bateria.

const iniciais = (nome) => (nome || '?').split(/\s+/).filter((p) => /[A-Za-zÀ-ú0-9]/.test(p[0])).slice(0, 2).map((p) => p[0].toUpperCase()).join('');
// letra preta ou branca sobre a cor de destaque, o que der mais contraste
const tintaSobre = (hex) => { const m = /^#?([0-9a-f]{6})$/i.exec(hex || ''); if (!m) return '#fff'; const n = parseInt(m[1], 16); const l = (0.299 * (n >> 16) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255)) / 255; return l > 0.62 ? '#111214' : '#FFFFFF'; };
export const logoDoAnuncio = (a) => (a.logo ? LOGOS_FIXOS[a.logo] || a.logo : '');

// Um anúncio. Ocupa o espaço que tiver (os tamanhos de letra acompanham a caixa),
// então o mesmo componente serve para o tablet e para a prévia na tela do dono.
export function SlideAnuncio({ a, onToque, comQR = true }) {
  const logo = logoDoAnuncio(a);
  const estilo = { '--an-fundo': a.fundo, '--an-tit': a.corTitulo, '--an-txt': a.corTexto, '--an-dest': a.destaque, '--an-dest2': a.destaque2 || a.corTitulo, '--an-cta-tinta': tintaSobre(a.destaque), fontFamily: `'${a.fonte || 'Space Grotesk'}', Inter, sans-serif` };
  return (
    <div className="an-caixa">
      <button type="button" className={'an-slide' + (a.imagem ? ' arte' : '')} style={a.imagem ? { backgroundImage: `url(${a.imagem})` } : estilo} onClick={onToque} aria-label={'Anúncio de ' + (a.empresa || 'empresa parceira') + '. Toque para ver o contato.'}>
        <span className="an-tag">Anúncio</span>
        {!a.imagem && <>
          <span className="an-deco um" aria-hidden="true" /><span className="an-deco dois" aria-hidden="true" />
          <span className="an-topo">
            {logo ? <img className="an-logo" src={logo} alt={a.empresa} /> : <><span className="an-mono">{iniciais(a.empresa)}</span><span className="an-empresa">{a.empresa}</span></>}
          </span>
          <span className="an-meio">
            {a.selo && <span className="an-selo">{a.selo}</span>}
            <span className="an-tit">{a.titulo}</span>
            {a.texto && <span className="an-txt">{a.texto}</span>}
          </span>
          <span className="an-pe">
            <span className="col" style={{ gap: '1.2cqh', alignItems: 'flex-start' }}>
              {a.cta && <span className="an-cta">{a.cta} <span aria-hidden="true">→</span></span>}
              {a.contato && <span className="an-contato">{a.contato}</span>}
            </span>
            {comQR && a.link && <span className="an-qr"><QR texto={a.link} tamanho={120} escuro="#0D0D0D" titulo={'QR Code de ' + a.empresa} /></span>}
          </span>
        </>}
      </button>
    </div>
  );
}

// Detalhe aberto quando o cliente toca no anúncio: QR grande para chamar a empresa pelo celular.
function DetalheAnuncio({ a, onClose }) {
  useEffect(() => { const t = setTimeout(onClose, 30000); return () => clearTimeout(t); }, []);
  const logo = logoDoAnuncio(a);
  return (
    <div className="overlay" onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div className="modal an-detalhe" role="dialog" aria-modal="true" aria-label={'Contato de ' + a.empresa}>
        <div className="row between">
          {logo ? <img src={logo} alt={a.empresa} style={{ height: 44, maxWidth: 220, objectFit: 'contain' }} /> : <b className="display" style={{ fontSize: 22 }}>{a.empresa}</b>}
          <button type="button" className="btn sm ghost" onClick={onClose} aria-label="Fechar">✕</button>
        </div>
        <b className="display" style={{ fontSize: 24, lineHeight: 1.2 }}>{a.titulo}</b>
        {a.link && <div className="row" style={{ justifyContent: 'center' }}><QR texto={a.link} tamanho={220} titulo={'QR Code de ' + a.empresa} /></div>}
        <span style={{ textAlign: 'center' }}>{a.link ? 'Aponte a câmera do seu celular para falar com a empresa.' : ''}</span>
        {a.contato && <b style={{ textAlign: 'center', fontSize: 18 }}>{a.contato}</b>}
        <button type="button" className="btn big" onClick={onClose}>Voltar</button>
      </div>
    </div>
  );
}

// Carrossel: passa os anúncios no ar, conta exibições e avisa quando completou as voltas.
function Carrossel({ ads, cfg, contar, onFim, reinicio }) {
  const { act } = useStore();
  const [i, setI] = useState(0);
  const [aberto, setAberto] = useState(null);
  const vistos = useRef(0);
  const n = ads.length;
  const atual = ads[i % Math.max(1, n)];
  useEffect(() => { vistos.current = 0; }, [reinicio]);
  useEffect(() => {
    if (!atual || aberto) return undefined;
    if (contar) act((d) => A.contarAnuncio(d, atual.id, 0));
    vistos.current += 1;
    const t = setTimeout(() => {
      if (vistos.current >= n * cfg.voltas) { vistos.current = 0; onFim(); return; }
      setI((x) => (x + 1) % n);
    }, cfg.segPorAnuncio * 1000);
    return () => clearTimeout(t);
  }, [i, aberto, n]);
  const tocar = (a) => { if (contar) act((d) => A.contarAnuncio(d, a.id, 1)); setAberto(a); };
  return (
    <div className="carrossel" aria-roledescription="carrossel" aria-label="Anúncios de parceiros">
      {ads.map((a, k) => (
        <div key={a.id} className={'car-item' + (k === i % n ? ' on' : '')} aria-hidden={k !== i % n}>
          <SlideAnuncio a={a} onToque={() => tocar(a)} />
        </div>
      ))}
      {n > 1 && (
        <div className="car-pontos">
          {ads.map((a, k) => (
            <button key={a.id + (k === i ? '-on-' + i : '')} type="button" className={'car-ponto' + (k === i % n ? ' on' : '')} style={{ '--dur': cfg.segPorAnuncio + 's' }} onClick={() => setI(k)} aria-label={'Mostrar anúncio ' + (k + 1) + ' de ' + n}><span /></button>
          ))}
        </div>
      )}
      {aberto && <DetalheAnuncio a={aberto} onClose={() => setAberto(null)} />}
    </div>
  );
}

// A tela dividida. "casa" é o painel do bar (cardápio, garçom, conta) passado pelo Cliente.jsx.
export function Vitrine({ casa, onFim, contar }) {
  const { s } = useStore();
  const cfg = s.config.anuncios;
  const ads = anunciosNoAr(s);
  const [reinicio, setReinicio] = useState(0);
  // sem anúncios: só o painel do bar, e a tela descansa depois de ~30 s
  useEffect(() => {
    if (ads.length) return undefined;
    const t = setTimeout(onFim, Math.max(30, cfg.segPorAnuncio * cfg.voltas) * 1000);
    return () => clearTimeout(t);
  }, [ads.length, reinicio]);
  return (
    <div className={'vitrine' + (ads.length ? '' : ' so-casa')} onPointerDown={() => setReinicio((r) => r + 1)}>
      {ads.length > 0 && <section className="vit-ads"><Carrossel ads={ads} cfg={cfg} contar={contar} onFim={onFim} reinicio={reinicio} /></section>}
      <aside className="vit-casa">{casa}</aside>
    </div>
  );
}

// Tela descansando: quase preta, com o logo mudando de lugar devagar (não marca a tela).
export function Repouso({ onAcordar }) {
  const [pos, setPos] = useState(0);
  useEffect(() => { const t = setInterval(() => setPos((p) => (p + 1) % 5), 20000); return () => clearInterval(t); }, []);
  // no Fully Kiosk o brilho da tela também baixa
  useEffect(() => {
    const f = window.fully; if (!f) return undefined;
    let antes = null;
    try { antes = f.getScreenBrightness(); f.setScreenBrightness(6); } catch (e) { /* sem API */ }
    return () => { try { f.setScreenBrightness(antes || 160); } catch (e) { /* sem API */ } };
  }, []);
  const lugares = [['50%', '50%'], ['28%', '30%'], ['72%', '68%'], ['30%', '72%'], ['70%', '28%']];
  return (
    <button type="button" className="repouso" onClick={onAcordar} aria-label="Tela em descanso. Toque para ver o cardápio.">
      <span className="rep-marca" style={{ left: lugares[pos][0], top: lugares[pos][1] }}>
        <Logo size={44} />
        <span>Toque na tela para pedir</span>
      </span>
    </button>
  );
}
