// Onde o estado do bar fica guardado no servidor.
// - Com DATABASE_URL (ou POSTGRES_URL): banco Postgres (Neon/Vercel Postgres, Supabase, etc.).
// - Sem banco configurado: arquivo .dados/estado.json (só para desenvolvimento local).
//
// Tabelas: bar24_estado (1 linha com o documento inteiro e a versão) e bar24_ops (histórico de
// mudanças por versão, usado pelos aparelhos para buscar só o que mudou).
import fs from 'node:fs';
import path from 'node:path';
import pg from 'pg';
import { migrar, seed } from '../src/logica.js';
import { aplicarCatalogo, CATALOGO_VERSAO } from '../src/catalogo.js';
import { diff } from '../src/sync/patch.js';

const URL_BANCO = process.env.DATABASE_URL || process.env.POSTGRES_URL || process.env.STORAGE_URL || '';
const GUARDAR_OPS = 2000; // versões mantidas no histórico

let pool = null;
let pronto = null;
function banco() {
  if (!pool) {
    const local = /localhost|127\.0\.0\.1/.test(URL_BANCO);
    pool = new pg.Pool({ connectionString: URL_BANCO, ssl: local ? false : { rejectUnauthorized: false }, max: 3 });
    pronto = pool.query(`
      CREATE TABLE IF NOT EXISTS bar24_estado (id int PRIMARY KEY, versao bigint NOT NULL, doc jsonb NOT NULL, atualizado timestamptz NOT NULL DEFAULT now());
      CREATE TABLE IF NOT EXISTS bar24_ops (versao bigint PRIMARY KEY, ops jsonb NOT NULL, origem text, ts timestamptz NOT NULL DEFAULT now());`);
  }
  return pronto.then(() => pool);
}

function novoDoc() { return migrar(seed()); }

// ---------------------------------------------------------------- arquivo (desenvolvimento)
const PASTA = process.env.BAR24_DADOS || path.resolve('.dados');
const ARQ = path.join(PASTA, 'estado.json');
let mem = null;
function lerArquivo() {
  if (mem) return mem;
  try { mem = JSON.parse(fs.readFileSync(ARQ, 'utf8')); } catch (e) { mem = { versao: 1, doc: novoDoc(), ops: [] }; }
  const antes = structuredClone(mem.doc);
  if (aplicarCatalogo(mem.doc)) { mem.versao += 1; mem.ops.push({ versao: mem.versao, ops: diff(antes, mem.doc), origem: 'catalogo' }); salvarArquivo(); }
  return mem;
}
function salvarArquivo() { fs.mkdirSync(PASTA, { recursive: true }); fs.writeFileSync(ARQ, JSON.stringify(mem)); }

// ---------------------------------------------------------------- API
export const usandoBanco = () => !!URL_BANCO;

export async function ler() {
  if (!URL_BANCO) { const m = lerArquivo(); return { versao: m.versao, doc: m.doc }; }
  const db = await banco();
  const r = await db.query('SELECT versao, doc FROM bar24_estado WHERE id = 1');
  if (r.rows.length && r.rows[0].doc?.config?.catalogo !== CATALOGO_VERSAO) { await gravarCatalogo(db); return ler(); }
  if (r.rows.length) return { versao: Number(r.rows[0].versao), doc: r.rows[0].doc };
  const doc = novoDoc();
  await db.query('INSERT INTO bar24_estado (id, versao, doc) VALUES (1, 1, $1) ON CONFLICT (id) DO NOTHING', [JSON.stringify(doc)]);
  return ler();
}

// Aplica o catálogo real no estado salvo (uma vez) e registra as mudanças para os aparelhos.
async function gravarCatalogo(db) {
  const c = await db.connect();
  try {
    await c.query('BEGIN');
    const r = await c.query('SELECT versao, doc FROM bar24_estado WHERE id = 1 FOR UPDATE');
    const doc = r.rows[0].doc;
    const antes = structuredClone(doc);
    if (aplicarCatalogo(doc)) {
      const versao = Number(r.rows[0].versao) + 1;
      await c.query('UPDATE bar24_estado SET versao = $1, doc = $2, atualizado = now() WHERE id = 1', [versao, JSON.stringify(doc)]);
      await c.query('INSERT INTO bar24_ops (versao, ops, origem) VALUES ($1, $2, $3)', [versao, JSON.stringify(diff(antes, doc)), 'catalogo']);
    }
    await c.query('COMMIT');
  } catch (e) {
    await c.query('ROLLBACK').catch(() => {});
    throw e;
  } finally {
    c.release();
  }
}

// Mudanças depois da versão "desde". null = histórico não alcança (o aparelho deve baixar tudo).
export async function opsDesde(desde) {
  if (!URL_BANCO) {
    const m = lerArquivo();
    const lista = m.ops.filter((o) => o.versao > desde);
    if (desde < m.versao && (!lista.length || lista[0].versao !== desde + 1)) return null;
    return lista;
  }
  const db = await banco();
  const r = await db.query('SELECT versao, ops, origem FROM bar24_ops WHERE versao > $1 ORDER BY versao', [desde]);
  const lista = r.rows.map((x) => ({ versao: Number(x.versao), ops: x.ops, origem: x.origem }));
  const atual = await db.query('SELECT versao FROM bar24_estado WHERE id = 1');
  const v = atual.rows.length ? Number(atual.rows[0].versao) : 0;
  if (desde < v && (!lista.length || lista[0].versao !== desde + 1)) return null;
  return lista;
}

// Altera o estado de forma atômica: "fn(doc)" muda o documento e devolve { ops, resultado }.
export async function alterar(fn, origem = '') {
  if (!URL_BANCO) {
    const m = lerArquivo();
    const { ops, resultado } = fn(m.doc);
    if (ops.length) {
      m.versao += 1;
      m.ops.push({ versao: m.versao, ops, origem });
      if (m.ops.length > GUARDAR_OPS) m.ops.splice(0, m.ops.length - GUARDAR_OPS);
      salvarArquivo();
    }
    return { versao: m.versao, resultado };
  }
  await ler(); // garante a linha inicial
  const db = await banco();
  const c = await db.connect();
  try {
    await c.query('BEGIN');
    const r = await c.query('SELECT versao, doc FROM bar24_estado WHERE id = 1 FOR UPDATE');
    const doc = r.rows[0].doc;
    let versao = Number(r.rows[0].versao);
    const { ops, resultado } = fn(doc);
    if (ops.length) {
      versao += 1;
      await c.query('UPDATE bar24_estado SET versao = $1, doc = $2, atualizado = now() WHERE id = 1', [versao, JSON.stringify(doc)]);
      await c.query('INSERT INTO bar24_ops (versao, ops, origem) VALUES ($1, $2, $3)', [versao, JSON.stringify(ops), origem]);
      if (versao % 100 === 0) await c.query('DELETE FROM bar24_ops WHERE versao < $1', [versao - GUARDAR_OPS]);
    }
    await c.query('COMMIT');
    return { versao, resultado };
  } catch (e) {
    await c.query('ROLLBACK').catch(() => {});
    throw e;
  } finally {
    c.release();
  }
}

// Recomeça do zero (dados de exemplo). Usado pelo botão "Restaurar dados de exemplo".
export async function reiniciar(origem = '') {
  const doc = novoDoc();
  return alterar((atual) => {
    Object.keys(atual).forEach((k) => delete atual[k]);
    Object.assign(atual, doc);
    return { ops: [{ op: 'set', path: [], value: doc }], resultado: true };
  }, origem);
}
