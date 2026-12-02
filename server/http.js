// Ajudas comuns das rotas da API (formato das funções da Vercel: handler(req, res)).
export async function corpo(req) {
  if (req.body && typeof req.body === 'object') return req.body;
  if (typeof req.body === 'string') { try { return JSON.parse(req.body); } catch (e) { return {}; } }
  const partes = [];
  for await (const p of req) partes.push(p);
  try { return JSON.parse(Buffer.concat(partes).toString('utf8') || '{}'); } catch (e) { return {}; }
}

export function responder(res, status, dados) {
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.end(JSON.stringify(dados));
}

// Chave do bar: se a variável BAR24_CHAVE existir no servidor, todo aparelho precisa enviá-la
// (cabeçalho "x-bar24-chave"). Sem a variável, a API fica aberta (só para testes).
export function autorizado(req, res) {
  // na Vercel sem banco ligado não há onde guardar: os aparelhos continuam no modo local
  if (process.env.VERCEL && !process.env.DATABASE_URL && !process.env.POSTGRES_URL && !process.env.STORAGE_URL) {
    responder(res, 503, { erro: 'sem-banco', mensagem: 'Banco de dados ainda não configurado na Vercel.' });
    return false;
  }
  const chave = process.env.BAR24_CHAVE;
  if (!chave) return true;
  const recebida = req.headers['x-bar24-chave'] || '';
  if (recebida === chave) return true;
  responder(res, 401, { erro: 'chave', mensagem: 'Este aparelho ainda não foi conectado ao bar (chave inválida).' });
  return false;
}

export function permitirCors(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, x-bar24-chave');
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
  if (req.method === 'OPTIONS') { res.statusCode = 204; res.end(); return true; }
  return false;
}
