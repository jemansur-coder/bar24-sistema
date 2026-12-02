import { useRef, useState } from 'react';
import { A, brl, useStore } from '../store.jsx';
import { Modal } from '../ui.jsx';
import { SlideAnuncio, logoDoAnuncio } from '../anuncios.jsx';
import { FONTES_ANUNCIO, anuncioVencido, anunciosNoAr, diaHoje, novoAnuncio, somaStats } from '../anunciosDados.js';

// Gestão dos anúncios que passam no tablet da mesa. O dono vende o espaço para empresas
// parceiras (valor por mês) e acompanha quantas vezes cada anúncio apareceu e foi tocado.

// reduz a imagem enviada antes de salvar (o sistema guarda tudo no aparelho)
function reduzir(arquivo, maxLado, tipo) {
  return new Promise((ok, erro) => {
    const leitor = new FileReader();
    leitor.onerror = erro;
    leitor.onload = () => {
      const img = new Image();
      img.onerror = erro;
      img.onload = () => {
        const f = Math.min(1, maxLado / Math.max(img.width, img.height));
        const c = document.createElement('canvas');
        c.width = Math.round(img.width * f); c.height = Math.round(img.height * f);
        c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
        ok(c.toDataURL(tipo, 0.84));
      };
      img.src = leitor.result;
    };
    leitor.readAsDataURL(arquivo);
  });
}

const PALETAS = [
  ['Noite', 'linear-gradient(160deg, #1B1C20 0%, #2A2C31 100%)', '#FFFFFF', '#D4D4D8', '#FFC21A'],
  ['Claro', 'linear-gradient(135deg, #FFFFFF 0%, #F1F3F7 100%)', '#111214', '#52525B', '#E0661B'],
  ['Azul', 'linear-gradient(160deg, #0B3D66 0%, #0E5E9C 100%)', '#FFFFFF', '#CFE6FA', '#7FD3FF'],
  ['Vinho', 'linear-gradient(160deg, #B3261E 0%, #7A1A14 100%)', '#FFFFFF', '#FFD9D4', '#FFC21A'],
  ['Verde', 'linear-gradient(160deg, #0F5132 0%, #1F7A4D 100%)', '#FFFFFF', '#D3F0E0', '#FFD45C'],
  ['Dourado', 'linear-gradient(160deg, #141414 0%, #2A2418 100%)', '#F5E6C4', '#C9BFA8', '#D4A23A'],
];

function EditarAnuncio({ inicial, onClose }) {
  const { act } = useStore();
  const [a, setA] = useState(inicial);
  const [erro, setErro] = useState('');
  const logoRef = useRef(null); const arteRef = useRef(null);
  const set = (k) => (e) => setA({ ...a, [k]: e.target.type === 'number' ? parseFloat(e.target.value) || 0 : e.target.value });
  const subir = async (e, campo) => {
    const f = e.target.files?.[0]; e.target.value = ''; if (!f) return;
    try { setA({ ...a, [campo]: await reduzir(f, campo === 'logo' ? 480 : 1280, campo === 'logo' ? 'image/png' : 'image/jpeg') }); setErro(''); } catch (err) { setErro('Não deu para ler essa imagem. Tente um JPG ou PNG.'); }
  };
  const pronto = a.empresa.trim() && (a.imagem || a.titulo.trim());
  const salvar = () => { act((d) => A.salvarAnuncio(d, { ...a, empresa: a.empresa.trim(), titulo: a.titulo.trim() })); onClose(); };
  return (
    <Modal titulo={inicial.empresa ? 'Editar anúncio' : 'Novo anúncio'} onClose={onClose} largura={980}>
      <div className="grid an-editor" style={{ gridTemplateColumns: 'minmax(0, 1fr) minmax(0, 1.1fr)', alignItems: 'start' }}>
        <div className="col">
          <label className="field">Empresa<input className="input" value={a.empresa} onChange={set('empresa')} placeholder="Nome do anunciante" /></label>
          <label className="field">Frase principal<input className="input" value={a.titulo} onChange={set('titulo')} placeholder="Ex.: Corte + barba por R$ 45 às terças." /></label>
          <label className="field">Texto<textarea className="input" rows={2} style={{ height: "auto", padding: 10 }} value={a.texto} onChange={set("texto")} /></label>
          <div className="grid" style={{ gridTemplateColumns: '1fr 1fr', gap: 12 }}>
            <label className="field">Faixa acima da frase<input className="input" value={a.selo} onChange={set('selo')} placeholder="Ex.: Oficina parceira" /></label>
            <label className="field">Botão<input className="input" value={a.cta} onChange={set('cta')} /></label>
            <label className="field">Contato que aparece<input className="input" value={a.contato} onChange={set('contato')} placeholder="WhatsApp, @instagram" /></label>
            <label className="field">Link do QR Code<input className="input" value={a.link} onChange={set('link')} placeholder="https://wa.me/55..." /></label>
          </div>
          <div className="col" style={{ gap: 6 }}>
            <span className="small muted">Cores</span>
            <div className="row wrap" style={{ gap: 8 }}>
              {PALETAS.map(([nome, fundo, tit, txt, dest]) => (
                <button key={nome} type="button" className={'chip' + (a.fundo === fundo ? ' on' : '')} style={{ background: fundo, color: tit, borderColor: dest }} onClick={() => setA({ ...a, fundo, corTitulo: tit, corTexto: txt, destaque: dest, destaque2: tit })}>{nome}</button>
              ))}
              <label className="row small" style={{ gap: 6 }}>Destaque<input type="color" value={a.destaque} onChange={set('destaque')} aria-label="Cor de destaque" /></label>
            </div>
          </div>
          <div className="grid" style={{ gridTemplateColumns: '1fr 1fr 1fr', gap: 12 }}>
            <label className="field">Letra<select className="input" value={a.fonte} onChange={set('fonte')}>{FONTES_ANUNCIO.map(([f, l]) => <option key={f} value={f}>{l}</option>)}</select></label>
            <label className="field">Valor por mês<input className="input" type="number" min="0" step="10" value={a.valorMensal} onChange={set('valorMensal')} /></label>
            <label className="field">No ar até<input className="input" type="date" value={a.ate} onChange={set('ate')} /></label>
          </div>
          <div className="row wrap" style={{ gap: 8 }}>
            <input ref={logoRef} type="file" accept="image/*" hidden onChange={(e) => subir(e, 'logo')} />
            <input ref={arteRef} type="file" accept="image/*" hidden onChange={(e) => subir(e, 'imagem')} />
            <button type="button" className="btn sm" onClick={() => logoRef.current?.click()}>{a.logo ? 'Trocar logo' : 'Enviar logo'}</button>
            {a.logo && <button type="button" className="btn sm ghost" onClick={() => setA({ ...a, logo: '' })}>Tirar logo</button>}
            <button type="button" className="btn sm" onClick={() => arteRef.current?.click()}>{a.imagem ? 'Trocar arte pronta' : 'Usar arte pronta (imagem)'}</button>
            {a.imagem && <button type="button" className="btn sm ghost" onClick={() => setA({ ...a, imagem: '' })}>Voltar ao modelo</button>}
          </div>
          <span className="small muted">Arte pronta: a empresa manda a imagem do anúncio no formato deitado (16:10, ex.: 1280 × 800) e ela ocupa o espaço todo.</span>
          {erro && <span className="bad small">{erro}</span>}
        </div>
        <div className="col" style={{ position: 'sticky', top: 0 }}>
          <span className="small muted">Prévia no tablet</span>
          <div className="an-previa"><SlideAnuncio a={a} /></div>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn" onClick={onClose}>Cancelar</button>
            <button type="button" className="btn primary" disabled={!pronto} onClick={salvar}>Salvar anúncio</button>
          </div>
        </div>
      </div>
    </Modal>
  );
}

export default function Anuncios() {
  const { s, act } = useStore();
  const [ed, setEd] = useState(null);
  const [apagar, setApagar] = useState(null);
  const cfg = s.config.anuncios;
  const hoje = diaHoje();
  const noAr = anunciosNoAr(s);
  const receita = noAr.reduce((t, a) => t + (a.valorMensal || 0), 0);
  const exHoje = s.anuncios.reduce((t, a) => t + (a.stats?.[hoje]?.[0] || 0), 0);
  const [ex30, to30] = s.anuncios.reduce(([e, t], a) => { const [x, y] = somaStats(a, 30); return [e + x, t + y]; }, [0, 0]);
  const setCfg = (k, v) => act((d) => A.configAnuncios(d, { [k]: v }));
  const primeiraMesa = s.mesasSalao.find((m) => m.id !== 'balcao') || s.mesasSalao[0];
  return (
    <>
      <div className="topbar">
        <div className="col" style={{ gap: 4 }}>
          <h1>Anúncios do tablet</h1>
          <span className="muted">Quando o tablet da mesa fica parado, a tela se divide entre estes anúncios e o botão do cardápio.</span>
        </div>
        <div className="row wrap">
          <a className="btn" href={'#mesa-' + primeiraMesa.id + '?vitrine=1'} target="_blank" rel="noreferrer">Ver no tablet da mesa</a>
          <button type="button" className="btn primary" onClick={() => setEd(novoAnuncio())}>Novo anúncio</button>
        </div>
      </div>

      <div className="kpis">
        <div className="card kpi"><div className="label">Anúncios no ar</div><div className="value">{noAr.length}</div><div className="small muted">de {s.anuncios.length} cadastrados</div></div>
        <div className="card kpi"><div className="label">Receita de anúncios</div><div className="value">{brl(receita)}</div><div className="small muted">por mês, anúncios no ar</div></div>
        <div className="card kpi"><div className="label">Exibições hoje</div><div className="value">{exHoje.toLocaleString('pt-BR')}</div><div className="small muted">{ex30.toLocaleString('pt-BR')} nos últimos 30 dias</div></div>
        <div className="card kpi"><div className="label">Toques nos anúncios</div><div className="value">{to30.toLocaleString('pt-BR')}</div><div className="small muted">últimos 30 dias · {ex30 ? ((to30 / ex30) * 100).toFixed(1).replace('.', ',') : '0'}% das exibições</div></div>
      </div>

      <div className="card col">
        <div className="row between wrap">
          <h2>Como o tablet se comporta</h2>
          <label className="row" style={{ gap: 8 }}><input type="checkbox" checked={cfg.ligado} onChange={(e) => setCfg('ligado', e.target.checked)} /> Mostrar anúncios</label>
        </div>
        <div className="grid" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 12 }}>
          <label className="field">Parado por quantos segundos até voltar à vitrine<input className="input" type="number" min="5" max="300" value={cfg.ociosoSeg} onChange={(e) => setCfg('ociosoSeg', Math.max(5, parseInt(e.target.value, 10) || 10))} /></label>
          <label className="field">Segundos de cada anúncio<input className="input" type="number" min="4" max="60" value={cfg.segPorAnuncio} onChange={(e) => setCfg('segPorAnuncio', Math.max(4, parseInt(e.target.value, 10) || 8))} /></label>
          <label className="field">Voltas antes de a tela descansar<select className="input" value={cfg.voltas} onChange={(e) => setCfg('voltas', parseInt(e.target.value, 10))}>{[1, 2, 3].map((v) => <option key={v} value={v}>{v} {v > 1 ? 'voltas' : 'volta'}</option>)}</select></label>
        </div>
        <span className="small muted">Ciclo: o cliente usa o tablet em tela cheia → parado {cfg.ociosoSeg} s → vitrine (anúncios + cardápio) por {cfg.voltas} {cfg.voltas > 1 ? 'voltas' : 'volta'} ({Math.round((noAr.length * cfg.segPorAnuncio * cfg.voltas) / 6) / 10} min) → tela escura para poupar bateria → um toque e volta a vitrine.</span>
      </div>

      <div className="card col" style={{ gap: 0 }}>
        <h2 style={{ marginBottom: 8 }}>Ordem do carrossel</h2>
        {s.anuncios.map((a, k) => {
          const [e30, t30] = somaStats(a, 30);
          const venc = anuncioVencido(a, hoje);
          return (
            <div key={a.id} className="list-item" style={{ gap: 14, alignItems: "center", flexWrap: "wrap" }}>
              <div className="an-mini"><SlideAnuncio a={a} comQR={false} /></div>
              <div className="col grow" style={{ gap: 2, minWidth: 180 }}>
                <div className="row" style={{ gap: 8 }}>
                  <b>{k + 1}. {a.empresa}</b>
                  {venc ? <span className="pill off">Vencido</span> : a.ativo ? <span className="pill ok">No ar</span> : <span className="pill off">Pausado</span>}
                  {a.exemplo && <span className="pill off">Exemplo</span>}
                </div>
                <span className="small muted">{a.parceiroDaCasa ? (a.id === 'an-mindnext' ? 'Parceiro do sistema' : 'Empresa da casa') : brl(a.valorMensal) + '/mês'}{a.ate ? ' · até ' + a.ate.split('-').reverse().join('/') : ''}{!logoDoAnuncio(a) && !a.imagem ? ' · sem logo' : ''}</span>
                <span className="small muted">{e30.toLocaleString('pt-BR')} exibições e {t30} toques em 30 dias</span>
              </div>
              <div className="row" style={{ gap: 6 }}>
                <button type="button" className="btn sm ghost" disabled={k === 0} onClick={() => act((d) => A.moverAnuncio(d, a.id, -1))} aria-label={'Subir ' + a.empresa}>↑</button>
                <button type="button" className="btn sm ghost" disabled={k === s.anuncios.length - 1} onClick={() => act((d) => A.moverAnuncio(d, a.id, 1))} aria-label={'Descer ' + a.empresa}>↓</button>
                <button type="button" className="btn sm" onClick={() => act((d) => A.salvarAnuncio(d, { id: a.id, empresa: a.empresa, ativo: !a.ativo }))}>{a.ativo ? 'Pausar' : 'Pôr no ar'}</button>
                <button type="button" className="btn sm" onClick={() => setEd(a)}>Editar</button>
                <button type="button" className="btn sm ghost" onClick={() => setApagar(a)} aria-label={'Excluir ' + a.empresa}>Excluir</button>
              </div>
            </div>
          );
        })}
        {!s.anuncios.length && <div className="empty">Nenhum anúncio. O tablet mostra só o cardápio quando fica parado.</div>}
      </div>

      {ed && <EditarAnuncio inicial={ed} onClose={() => setEd(null)} />}
      {apagar && (
        <Modal titulo="Excluir anúncio?" onClose={() => setApagar(null)}>
          <span>O anúncio de <b>{apagar.empresa}</b> sai do tablet e os números dele são apagados.</span>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn" onClick={() => setApagar(null)}>Cancelar</button>
            <button type="button" className="btn danger" onClick={() => { act((d) => A.excluirAnuncio(d, apagar.id)); setApagar(null); }}>Excluir</button>
          </div>
        </Modal>
      )}
    </>
  );
}
