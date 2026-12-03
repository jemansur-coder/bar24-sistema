import { useEffect, useMemo, useRef, useState } from 'react';
import { brl, cardapioPublico, urlApi, useStore } from '../store.jsx';
import { FotoProduto } from '../fotos.jsx';
import { QR } from '../qr.jsx';
import logo from '../assets/logo24-horiz-positiva.png';
import logoNeg from '../assets/logo24-horiz-negativa.png';
import selo from '../assets/logo24-selo.png';

// Cardápio PÚBLICO, só leitura, aberto pelo QR Code colado na mesa: bar24.mindnext.com.br/cardapio
// (também #cardapio). Com ?mesa=m3 mostra o nome da mesa no topo.
// Lê do servidor por /api/cardapio (não precisa da chave do bar); sem servidor, usa os dados deste aparelho.

const ENDERECO_CARDAPIO = 'https://bar24-sistema.vercel.app/cardapio';

function parametro(nome) {
  const m = (window.location.search + window.location.hash).match(new RegExp('[?&]' + nome + '=([^&#]+)'));
  return m ? decodeURIComponent(m[1]) : '';
}

// o cliente abre no celular: tema claro por padrão (o botão troca e fica guardado só para o cardápio)
function useTemaCardapio() {
  const [tema, setTema] = useState(() => { try { return localStorage.getItem('bar24-tema-cardapio') || 'light'; } catch (e) { return 'light'; } });
  useEffect(() => { document.documentElement.dataset.tema = tema; }, [tema]);
  const alternar = () => {
    const t = tema === 'dark' ? 'light' : 'dark';
    try { localStorage.setItem('bar24-tema-cardapio', t); } catch (e) { /* ignora */ }
    setTema(t);
  };
  return [tema, alternar];
}

function useCardapio() {
  const { s } = useStore();
  const local = useMemo(() => cardapioPublico(s), [s]);
  const [remoto, setRemoto] = useState(null);
  useEffect(() => {
    const api = urlApi();
    if (!api) return undefined;
    let vivo = true;
    const buscar = () => fetch(api + '/cardapio').then((r) => (r.ok ? r.json() : null)).then((d) => { if (vivo && d && Array.isArray(d.produtos)) setRemoto(d); }).catch(() => {});
    buscar();
    const t = setInterval(buscar, 60000); // esgotados e preços atualizam sozinhos
    return () => { vivo = false; clearInterval(t); };
  }, []);
  return remoto || local;
}

export default function CardapioPublico() {
  const [tema, alternar] = useTemaCardapio();
  const dados = useCardapio();
  const mesaId = parametro('mesa');
  const mesa = dados.mesas?.find((m) => m.id === mesaId);
  const [busca, setBusca] = useState('');
  const [ativa, setAtiva] = useState(dados.categorias[0] || '');
  const secoes = useRef({});

  useEffect(() => { document.title = 'Cardápio · Bar 24 Horas'; }, []);

  const termo = busca.trim().toLowerCase();
  const filtrados = termo ? dados.produtos.filter((p) => (p.nome + ' ' + p.descricao + ' ' + p.cat).toLowerCase().includes(termo)) : dados.produtos;
  const cats = dados.categorias.filter((c) => filtrados.some((p) => p.cat === c));

  // destaca a categoria visível enquanto rola
  useEffect(() => {
    const on = () => {
      let atual = cats[0];
      for (const c of cats) { const el = secoes.current[c]; if (el && el.getBoundingClientRect().top < 140) atual = c; }
      if (atual && atual !== ativa) setAtiva(atual);
    };
    window.addEventListener('scroll', on, { passive: true });
    return () => window.removeEventListener('scroll', on);
  });

  const irPara = (c) => {
    setAtiva(c);
    const el = secoes.current[c];
    if (el) window.scrollTo({ top: el.getBoundingClientRect().top + window.scrollY - 120, behavior: 'smooth' });
  };

  return (
    <div className="cardapio-pub">
      <header className="cp-topo">
        <img src={tema === 'dark' ? logoNeg : logo} alt="Bar 24 Horas" className="cp-logo" />
        <div className="col grow" style={{ gap: 0, minWidth: 0 }}>
          <b className="display" style={{ fontSize: 22 }}>Cardápio</b>
          <span className="small muted">{mesa ? mesa.nome + ' · ' : ''}Aberto 24 horas</span>
        </div>
        <button type="button" className="btn sm ghost" onClick={alternar} aria-label="Trocar tema claro/escuro">{tema === 'dark' ? 'Claro' : 'Escuro'}</button>
      </header>

      <div className="cp-barra">
        <input className="input" type="search" placeholder="Buscar no cardápio" aria-label="Buscar no cardápio" value={busca} onChange={(e) => setBusca(e.target.value)} />
        <nav className="row cp-cats" aria-label="Categorias">
          {cats.map((c) => <button key={c} type="button" className={'chip' + (ativa === c ? ' on' : '')} onClick={() => irPara(c)}>{c}</button>)}
        </nav>
      </div>

      {cats.length === 0 && <p className="muted" style={{ padding: '24px 0' }}>Nada encontrado para "{busca}".</p>}
      {cats.map((c) => (
        <section key={c} ref={(el) => { secoes.current[c] = el; }} className="cp-secao">
          <h2>{c}</h2>
          {filtrados.filter((p) => p.cat === c).map((p) => (
            <div key={p.id} className={'cp-item' + (p.esgotado ? ' esgotado' : '')}>
              <FotoProduto produto={p} tamanho={84} raio={14} style={p.esgotado ? { filter: 'grayscale(1)', opacity: 0.55 } : undefined} />
              <div className="col grow" style={{ gap: 3, minWidth: 0 }}>
                <b>{p.nome}</b>
                {p.descricao && <span className="small muted">{p.descricao}</span>}
                <div className="row" style={{ gap: 8 }}>
                  <span className="display cp-preco">{brl(p.preco)}</span>
                  {p.esgotado && <span className="cp-tag">Esgotado</span>}
                </div>
              </div>
            </div>
          ))}
        </section>
      ))}

      <footer className="cp-rodape small muted">
        Para pedir, chame o garçom ou use o tablet da mesa.<br />Preços em reais. Bar 24 Horas.
      </footer>
    </div>
  );
}

// Cartões para imprimir e colocar nas mesas (#imprimir-cardapio). Um QR por mesa, 4 por folha A4.
export function CartoesCardapio() {
  const dados = useCardapio();
  const [base, setBase] = useState(ENDERECO_CARDAPIO);
  const [porMesa, setPorMesa] = useState(true);
  useEffect(() => { document.documentElement.dataset.tema = 'light'; document.title = 'QR Codes do cardápio · Bar 24 Horas'; }, []);
  const mesas = (dados.mesas || []).filter((m) => m.id !== 'balcao');
  const cartoes = porMesa ? mesas.map((m) => ({ id: m.id, titulo: m.nome, link: base + '?mesa=' + m.id })) : [1, 2, 3, 4].map((n) => ({ id: 'c' + n, titulo: '', link: base }));
  return (
    <div className="cartoes-pagina">
      <div className="card col nao-imprimir" style={{ maxWidth: 760, margin: '16px auto', gap: 10 }}>
        <h1 style={{ margin: 0 }}>QR Codes do cardápio</h1>
        <span className="muted">Cada cartão leva o cliente ao cardápio no celular. Imprima em papel firme (A4, 4 cartões por folha) e coloque em display de acrílico na mesa.</span>
        <label className="col small" style={{ gap: 4 }}>Endereço do cardápio
          <input className="input" value={base} onChange={(e) => setBase(e.target.value.trim())} />
        </label>
        <label className="row small" style={{ gap: 8 }}><input type="checkbox" checked={porMesa} onChange={(e) => setPorMesa(e.target.checked)} /> Um cartão por mesa (mostra o nome da mesa no cardápio)</label>
        <div className="row"><button type="button" className="btn primary" onClick={() => window.print()}>Imprimir / salvar PDF</button><a className="btn" href="#qrcodes">Voltar</a></div>
      </div>
      <div className="cartoes">
        {cartoes.map((c) => (
          <div key={c.id} className="cartao">
            <img src={logo} alt="Bar 24 Horas" className="cartao-logo" />
            <div className="cartao-titulo">Cardápio digital</div>
            <div className="cartao-sub">Aponte a câmera do celular</div>
            <div className="cartao-qr"><QR texto={c.link} tamanho={230} logo={selo} titulo={'QR Code do cardápio' + (c.titulo ? ' · ' + c.titulo : '')} /></div>
            {c.titulo && <div className="cartao-mesa">{c.titulo}</div>}
            <div className="cartao-url">{c.link.replace(/^https?:\/\//, '').replace(/\?.*$/, '')}</div>
          </div>
        ))}
      </div>
    </div>
  );
}
