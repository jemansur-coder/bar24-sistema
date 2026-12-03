// GET /api/cardapio -> cardápio público (só leitura), usado pela página /cardapio que o cliente abre pelo QR Code.
// Não exige a chave do bar: devolve apenas os produtos ativos (nome, categoria, preço, descrição, foto, esgotado).
import { ler } from '../server/armazem.js';
import { permitirCors, responder } from '../server/http.js';
import { cardapioPublico } from '../src/logica.js';

export default async function handler(req, res) {
  if (permitirCors(req, res)) return;
  if (req.method !== 'GET') return responder(res, 405, { erro: 'metodo' });
  if (process.env.VERCEL && !process.env.DATABASE_URL && !process.env.POSTGRES_URL && !process.env.STORAGE_URL) {
    return responder(res, 503, { erro: 'sem-banco' });
  }
  try {
    const { versao, doc } = await ler();
    return responder(res, 200, { versao, ...cardapioPublico(doc) });
  } catch (e) {
    return responder(res, 500, { erro: 'servidor', mensagem: String(e && e.message || e) });
  }
}
