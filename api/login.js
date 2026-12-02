// POST /api/login { pin }  -> { usuario: { id, nome, papel } }   (para apps nativos; o PIN nunca volta)
import { ler } from '../server/armazem.js';
import { autorizado, corpo, permitirCors, responder } from '../server/http.js';

export default async function handler(req, res) {
  if (permitirCors(req, res) || !autorizado(req, res)) return;
  if (req.method !== 'POST') return responder(res, 405, { erro: 'metodo' });
  const b = await corpo(req);
  const { doc } = await ler();
  const u = (doc.usuarios || []).find((x) => x.ativo && String(x.pin) === String(b.pin || ''));
  if (!u) return responder(res, 401, { erro: 'pin', mensagem: 'PIN não encontrado' });
  return responder(res, 200, { usuario: { id: u.id, nome: u.nome, papel: u.papel } });
}
