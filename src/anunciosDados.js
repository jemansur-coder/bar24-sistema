import logoMindNext from './assets/mindnext.png';

// Anúncios de empresas parceiras que passam no tablet da mesa quando ele fica parado.
// O dono cadastra e cobra por mês (tela Gestão → Anúncios do tablet).

// logos que vêm junto com o sistema (o anúncio guarda só a chave, assim o endereço da imagem
// continua certo depois de uma nova versão do site)
export const LOGOS_FIXOS = { mindnext: logoMindNext };

export const CONFIG_ANUNCIOS = {
  ligado: true,
  ociosoSeg: 10,      // segundos sem tocar na tela até voltar para a vitrine com anúncios
  segPorAnuncio: 8,   // quanto tempo cada anúncio fica na tela
  voltas: 2,          // voltas completas no carrossel antes de a tela descansar
};

export const FONTES_ANUNCIO = [['Space Grotesk', 'Moderna'], ['Montserrat', 'Forte'], ['Inter', 'Simples']];

export const ANUNCIOS_EXEMPLO = [
  {
    id: 'an-clinica-cpx',
    empresa: 'Clínica CPX',
    titulo: 'Cuide da sua saúde aqui pertinho.',
    texto: 'Consultas e exames com hora marcada. Clínica da mesma família do Bar 24 Horas.',
    selo: 'Saúde e bem-estar',
    cta: 'Agende sua consulta',
    contato: 'Informações no caixa do bar',
    link: '',
    logo: '',
    imagem: '',
    fonte: 'Montserrat',
    fundo: 'linear-gradient(150deg, #FFFFFF 0%, #EEF7F6 55%, #CFEDEA 100%)',
    corTitulo: '#0B4F4A',
    corTexto: '#3E5B58',
    destaque: '#0E8C7F',
    destaque2: '#46B3A8',
    ativo: true,
    valorMensal: 0,
    ate: '',
    parceiroDaCasa: true,
  },
  {
    id: 'an-mindnext',
    empresa: 'MindNext',
    titulo: 'Transforme sua ideia em sistema.',
    texto: 'Sites, aplicativos, sistemas e inteligência artificial sob medida. Este cardápio digital do bar foi feito pela MindNext.',
    selo: 'Tecnologia que transforma ideias em realidade',
    cta: 'Faça contato',
    contato: 'WhatsApp (21) 98363-9670',
    link: 'https://wa.me/5521983639670?text=' + encodeURIComponent('Olá! Vi o anúncio da MindNext no tablet do Bar 24 Horas e quero transformar minha ideia em sistema.'),
    logo: 'mindnext',
    imagem: '',
    fonte: 'Montserrat',
    fundo: 'linear-gradient(135deg, #FFFFFF 0%, #F5F7FB 55%, #DCE8FA 100%)',
    corTitulo: '#0D2A5C',
    corTexto: '#46536A',
    destaque: '#F26A1B',
    destaque2: '#1E8FE1',
    ativo: true,
    valorMensal: 0,
    ate: '',
    parceiroDaCasa: true,
  },
  {
    id: 'an-mercadinho-cpx',
    empresa: 'Mercadinho CPX',
    titulo: 'Esqueceu alguma coisa? O mercadinho resolve.',
    texto: 'Bebidas, gelo, mercearia e limpeza a poucos passos do bar. Também da família CPX.',
    selo: 'Mercearia do bairro',
    cta: 'Passe lá na saída',
    contato: 'Informações no caixa do bar',
    link: '',
    logo: '',
    imagem: '',
    fonte: 'Space Grotesk',
    fundo: 'linear-gradient(160deg, #1F7A3A 0%, #0F5126 100%)',
    corTitulo: '#FFFFFF',
    corTexto: '#D6F2DE',
    destaque: '#FFC21A',
    destaque2: '#FFFFFF',
    ativo: true,
    valorMensal: 0,
    ate: '',
    parceiroDaCasa: true,
  },
  {
    id: 'an-barbearia',
    empresa: 'Barbearia Navalha',
    titulo: 'Corte + barba por R$ 45 às terças.',
    texto: 'Mostre este anúncio e ganhe uma cerveja long neck na próxima visita ao bar.',
    selo: 'A duas quadras daqui',
    cta: 'Agende seu horário',
    contato: '@navalha.exemplo',
    link: 'https://instagram.com/',
    logo: '',
    imagem: '',
    fonte: 'Montserrat',
    fundo: 'linear-gradient(160deg, #141414 0%, #2A2418 100%)',
    corTitulo: '#F5E6C4',
    corTexto: '#C9BFA8',
    destaque: '#D4A23A',
    destaque2: '#F5E6C4',
    ativo: true,
    valorMensal: 120,
    ate: '',
    exemplo: true,
  },
];

export const novoAnuncio = () => ({
  id: 'an-' + Math.random().toString(36).slice(2, 9),
  empresa: '', titulo: '', texto: '', selo: '', cta: 'Fale com a gente', contato: '', link: '',
  logo: '', imagem: '', fonte: 'Space Grotesk',
  fundo: 'linear-gradient(160deg, #1B1C20 0%, #2A2C31 100%)', corTitulo: '#FFFFFF', corTexto: '#D4D4D8', destaque: '#FFC21A', destaque2: '#FFFFFF',
  ativo: true, valorMensal: 100, ate: '',
});

export const diaHoje = (ts = Date.now()) => { const d = new Date(ts); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); };

// anúncios que podem aparecer agora (ligados e dentro da vigência)
export const anuncioVencido = (a, hoje = diaHoje()) => !!a.ate && a.ate < hoje;
export const anunciosNoAr = (s) => (s.config.anuncios?.ligado === false ? [] : (s.anuncios || []).filter((a) => a.ativo && !anuncioVencido(a)));

// exibições e toques por dia: a.stats = { 'AAAA-MM-DD': [exibicoes, toques] }
export function somaStats(a, dias = 30, ate = Date.now()) {
  let ex = 0; let to = 0;
  for (let k = 0; k < dias; k++) { const v = a.stats?.[diaHoje(ate - k * 86400000)]; if (v) { ex += v[0]; to += v[1]; } }
  return [ex, to];
}

// números de exemplo dos últimos 14 dias, para a tela do dono não começar vazia
export function anunciosComHistorico(now = Date.now()) {
  return ANUNCIOS_EXEMPLO.map((a, k) => {
    const stats = {};
    for (let d = 0; d <= 14; d++) { const ex = Math.round((120 + ((d * 37 + k * 53) % 90)) * (d ? 1 : 0.4)); stats[diaHoje(now - d * 86400000)] = [ex, Math.round(ex * (0.02 + k * 0.006))]; }
    return { ...a, stats };
  });
}
