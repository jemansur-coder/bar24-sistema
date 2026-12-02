// Diferenças (patch) entre duas versões do estado do bar, para sincronizar aparelhos pelo servidor.
//
// Um caminho é uma lista de passos. Em listas de objetos com "id" o passo é { id } (e não a posição),
// então dois aparelhos que mexem em comandas diferentes ao mesmo tempo não se atrapalham.
// Operações:
//   { op: 'set', path, value }          troca o valor no caminho
//   { op: 'del', path }                 remove a chave / o item da lista
//   { op: 'add', path, value }          acrescenta um item (com id) no fim da lista do caminho
//   { op: 'ord', path, ids }            reordena a lista de itens com id
const ehObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
const comId = (arr) => arr.length > 0 && arr.every((x) => ehObj(x) && x.id != null);
const igual = (a, b) => a === b || JSON.stringify(a) === JSON.stringify(b);

export function diff(a, b, path = [], ops = []) {
  if (igual(a, b)) return ops;
  if (ehObj(a) && ehObj(b)) {
    for (const k of Object.keys(a)) if (!(k in b)) ops.push({ op: 'del', path: [...path, k] });
    for (const k of Object.keys(b)) {
      if (!(k in a)) ops.push({ op: 'set', path: [...path, k], value: b[k] });
      else diff(a[k], b[k], [...path, k], ops);
    }
    return ops;
  }
  if (Array.isArray(a) && Array.isArray(b) && (comId(a) || a.length === 0) && comId(b)) {
    const idsB = new Set(b.map((x) => x.id));
    const idsA = new Set(a.map((x) => x.id));
    for (const x of a) if (!idsB.has(x.id)) ops.push({ op: 'del', path: [...path, { id: x.id }] });
    for (const x of b) {
      if (!idsA.has(x.id)) ops.push({ op: 'add', path, value: x });
      else diff(a.find((y) => y.id === x.id), x, [...path, { id: x.id }], ops);
    }
    const ordA = a.filter((x) => idsB.has(x.id)).map((x) => x.id);
    const ordB = b.filter((x) => idsA.has(x.id)).map((x) => x.id);
    if (!igual(ordA, ordB)) ops.push({ op: 'ord', path, ids: b.map((x) => x.id) });
    return ops;
  }
  ops.push({ op: 'set', path, value: b === undefined ? null : b });
  return ops;
}

function passo(alvo, p) {
  if (alvo == null) return undefined;
  if (ehObj(p)) return Array.isArray(alvo) ? alvo.find((x) => x && x.id === p.id) : undefined;
  return alvo[p];
}

// Aplica as operações em "doc" (altera o próprio objeto). Operações cujo caminho já não existe
// (ex.: a comanda foi fechada em outro aparelho) são ignoradas.
export function aplicar(doc, ops) {
  for (const o of ops) {
    if (o.path.length === 0) { if (o.op === 'set' && ehObj(o.value)) { Object.keys(doc).forEach((k) => delete doc[k]); Object.assign(doc, o.value); } continue; }
    const pai = o.path.slice(0, -1).reduce(passo, doc);
    const ult = o.path[o.path.length - 1];
    if (o.op === 'add') {
      const lista = o.path.reduce(passo, doc);
      if (Array.isArray(lista)) { const k = lista.findIndex((x) => x && x.id === o.value.id); if (k >= 0) lista[k] = o.value; else lista.push(o.value); }
      else if (pai != null && !ehObj(ult)) pai[ult] = [o.value];
      continue;
    }
    if (o.op === 'ord') {
      const lista = o.path.reduce(passo, doc);
      if (!Array.isArray(lista)) continue;
      const pos = new Map(o.ids.map((id, k) => [id, k]));
      lista.sort((x, y) => (pos.has(x.id) ? pos.get(x.id) : 1e9) - (pos.has(y.id) ? pos.get(y.id) : 1e9));
      continue;
    }
    if (pai == null) continue;
    if (ehObj(ult)) {
      if (!Array.isArray(pai)) continue;
      const k = pai.findIndex((x) => x && x.id === ult.id);
      if (o.op === 'del') { if (k >= 0) pai.splice(k, 1); } else if (k >= 0) pai[k] = o.value; else pai.push(o.value);
    } else if (o.op === 'del') { if (Array.isArray(pai)) pai.splice(Number(ult), 1); else delete pai[ult]; }
    else pai[ult] = o.value;
  }
  return doc;
}
