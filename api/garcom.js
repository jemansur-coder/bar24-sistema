// GET /api/garcom?garcom=Nome  -> resumo leve para o app nativo do garçom (sem PINs nem dados de clientes)
import { ler } from '../server/armazem.js';
import { estadoSalao, prontosParaLevar, totalComanda } from '../src/logica.js';
import { autorizado, permitirCors, responder } from '../server/http.js';

export default async function handler(req, res) {
  if (permitirCors(req, res) || !autorizado(req, res)) return;
  try {
    const garcom = new URL(req.url, 'http://x').searchParams.get('garcom') || '';
    const { versao, doc: s } = await ler();
    const mesa = (id) => (s.mesasSalao || []).find((m) => m.id === id);
    const comandas = s.comandas.filter((c) => c.status === 'aberta').map((c) => {
      const t = totalComanda(c, s.config);
      return {
        id: c.id, numero: c.numero, mesaId: c.mesaId, mesa: mesa(c.mesaId)?.nome || '', garcom: c.garcom, abertaEm: c.abertaEm,
        contaPedida: !!c.contaPedida, servico: !!c.servico,
        itens: c.itens.map((i) => ({ id: i.id, nome: i.nome, qtd: i.qtd, preco: i.preco, obs: i.obs || '', status: i.status, destino: i.destino })),
        sub: t.sub, serv: t.serv, total: t.total, pago: t.pago, falta: t.falta,
      };
    });
    const produtos = s.produtos.filter((p) => p.ativo !== false && !p.porFicha && p.cat).map((p) => ({ id: p.id, nome: p.nome, cat: p.cat, preco: p.preco, destino: p.destino, esgotado: !!p.esgotado }));
    const mesas = (s.mesasSalao || []).map((m) => ({ id: m.id, nome: m.nome, estado: estadoSalao(s, m).estado || '' }));
    const prontos = prontosParaLevar(s, garcom || null).map((p) => ({ comandaId: p.c.id, numero: p.c.numero, mesa: mesa(p.c.mesaId)?.nome || '', envio: p.envio, origem: p.origem, itens: p.itens.map((i) => i.qtd + 'x ' + i.nome) }));
    const chamados = (s.chamados || []).filter((c) => !c.atendido).map((c) => ({ id: c.id, mesa: mesa(c.mesaId)?.nome || '', motivo: c.motivo, ts: c.ts }));
    return responder(res, 200, { versao, bar: s.config?.nome || 'Bar 24 Horas', servicoPct: s.config?.servico ?? 10, comandas, produtos, mesas, prontos, chamados });
  } catch (e) {
    return responder(res, 500, { erro: 'servidor', mensagem: String(e && e.message || e) });
  }
}
