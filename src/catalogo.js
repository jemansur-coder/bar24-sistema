// Catálogo real do Bar 24 Horas: produtos e preços copiados do sistema antigo (Gourmet by Linked) em 03/12/2026.
// Jogos (ficha de sinuca, ronda, pife) ficam no módulo de Jogos/Sinuca, não aqui.
// Para mudar preço depois, use a tela Produtos; esta lista só é aplicada uma vez (ver aplicarCatalogo).

export const CATALOGO_VERSAO = '2026-12-04';

// [categoria, destino, [[nome, preço], ...]]
export const CATALOGO = [
  ["Lanches", 'cozinha', [["X Tudo", 25], ["X Bacon", 20], ["X Duplo", 17], ["X Egg", 18], ["X Frango", 25], ["X Montanha", 30], ["X Picanha", 30], ["X Salada", 17]]],
  ["Porções", 'cozinha', [["Aipim Frito", 30], ["Batata Frita", 25], ["Coração", 55], ["Filé de Frango", 60], ["Frango à Passarinho", 50], ["Gurjão de Peixe", 70], ["Isca de Carne de Sol", 70], ["Isca de Contra Filé", 65], ["Linguiça Calabresa", 40], ["Linguiça Fina", 45]]],
  ["Pratos", 'cozinha', [["Prato do Dia", 35], ["Calabresa Acebolada", 30], ["Contra Filé", 40], ["Contra Filé à Parmegiana", 35], ["Frango à Milanesa", 35], ["Frango à Parmegiana", 35], ["Frango Grelhado", 35], ["Peixe", 35], ["Picanha Peça", 350]]],
  ["Sugestão do Chef", 'cozinha', [["Macarrão à Bolonhesa", 35], ["Strogonoff de Frango", 35], ["Strogonoff de Carne", 35], ["Sobrecoxa Assada", 35], ["Feijoada", 35], ["Costela", 35], ["Carne Assada", 35], ["Churrasquinho Misto", 35], ["Baião de Dois", 35]]],
  ["Adicionais", 'cozinha', [["Adicional Contra Filé", 10], ["Adicional Peixe", 8], ["Adicional Frango", 8], ["Adicional Ovo", 5], ["Adicional Picanha", 15]]],
  ["Doces", 'bar', [["Halls Menta", 4], ["Halls Cereja", 4], ["Halls Morango", 4], ["Halls Extra Forte", 4], ["Trident Menta", 6], ["Trident Melancia", 6], ["Trident Hortelã", 6]]],
  ["Chocolates", 'bar', [["Kinder Bueno", 15], ["Kinder Bueno White", 15], ["Baton ao Leite", 6], ["Baton Branco", 6], ["Bis Xtra ao Leite", 10], ["Bis Xtra Branco", 10], ["Prestígio", 8], ["Choquito", 8], ["KitKat Branco", 10], ["KitKat ao Leite", 10]]],
  ["Bebidas sem álcool", 'bar', [["Água com Gás", 5], ["Água 1,5 L", 10], ["Água Mineral", 5], ["Água Tônica", 8], ["Coca-Cola", 8], ["Coca-Cola Zero", 8], ["Fanta Laranja", 8], ["Fanta Uva", 8], ["Gatorade", 10], ["Gelo de Coco", 5], ["Gelo de Morango", 5], ["Guaraná Antarctica", 8], ["Guaraná Antarctica Zero", 8], ["H2O", 10], ["H2O Limoneto", 10], ["Red Bull", 14], ["Red Bull Tropical", 14], ["Red Bull Frutas Vermelhas", 14], ["Sprite", 8]]],
  ["Cervejas", 'bar', [["Antarctica 473 ml", 10], ["Brahma 473 ml", 10], ["Coronita Extra", 10], ["Heineken", 10], ["Heineken Zero", 10], ["Ice Smirnoff", 10], ["Império Gold 210 ml", 10], ["Michelob Ultra", 10], ["Skol Beats", 10], ["Stella Artois", 10], ["Stella Artois Gold", 10], ["Chopp Brahma", 12], ["Chopp Heineken", 12]]],
  ["Cachaça", 'bar', [["Família Nush Gold 500 ml", 299.9], ["Ginebra Bols 1 L", 160], ["Vale da Canastra 720 ml", 160], ["Cachaça 1 L", 50]]],
  ["Whisky", 'bar', [["Chivas Regal 750 ml", 299.9], ["Capuccina 720 ml", 360], ["Buchanan's 1 L", 300], ["Jack Daniel's Apple 700 ml", 250], ["Jack Daniel's 700 ml", 250], ["Royal Salute 700 ml", 1000], ["Gold Label 750 ml", 375], ["Ardbeg 750 ml", 599.9], ["Glenmorangie 750 ml", 900], ["Glenfiddich 750 ml", 899.9], ["Macallan 700 ml", 899.9], ["Old Parr 1 L", 249.9]]],
  ["Espumante", 'bar', [["Casa Perini Aquarela 750 ml", 75], ["Casa Perini Charmat Brut 750 ml", 75], ["Thera 750 ml", 300], ["Chandon 750 ml", 300], ["Becerat 750 ml", 260]]],
  ["Licor", 'bar', [["Licor 43 700 ml", 249.9], ["Balena 750 ml", 250], ["Sheridan's 700 ml", 400], ["Dom Luiz 750 ml", 160], ["Frangelico 700 ml", 249.9]]],
  ["Vodka", 'bar', [["Idealista 700 ml", 600], ["Absolut 1 L", 160]]],
  ["Gin", 'bar', [["Beefeater Blackberry 750 ml", 160], ["Beefeater London Dry Gin 750 ml", 160], ["Beefeater Pink Strawberry 750 ml", 160], ["Tanqueray London Dry Gin 700 ml", 149.9], ["Tanqueray Dark Berry 700 ml", 149.9], ["Gin Mare 700 ml", 160], ["Bombay Sapphire 750 ml", 160]]],
  ["Doses", 'bar', [["Dose Beefeater Gin", 40], ["Dose Tanqueray", 40], ["Dose Licor 43", 40], ["Dose Idealista", 10], ["Dose Jack Daniel's Apple", 40], ["Dose Jack Daniel's", 40], ["Dose Gold Label", 30], ["Dose Double Black", 50], ["Dose Old Parr", 20], ["Dose Cachaça Matuta", 10], ["Dose Cachaça Mineira", 5]]],
];

// categorias do cardápio, na ordem do sistema antigo
export const CATEGORIAS = CATALOGO.map((c) => c[0]);
// categorias que vão para a cozinha (as demais saem pelo bar)
export const CATEGORIAS_COZINHA = CATALOGO.filter((c) => c[1] === 'cozinha').map((c) => c[0]);

// categorias que têm produto ativo, na ordem acima; categoria criada à mão aparece no fim
export function categoriasDe(produtos) {
  const usadas = new Set((produtos || []).filter((p) => p.ativo !== false).map((p) => p.cat));
  return [...CATEGORIAS.filter((c) => usadas.has(c)), ...[...usadas].filter((c) => c && !CATEGORIAS.includes(c))];
}

export const chaveNome = (t) => String(t || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z0-9]+/g, '');
const slug = (t) => String(t || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');

// Troca o cardápio pelo catálogo real, uma única vez por versão:
// produto com o mesmo nome (sem ligar para acento/maiúscula) é atualizado e mantém id, foto e ficha técnica;
// produto novo entra com id fixo "c-<nome>" (igual em todos os aparelhos);
// produto que não está na lista fica inativo (nada é apagado, comandas e histórico ficam como estão).
export function aplicarCatalogo(s) {
  if (!s || !Array.isArray(s.produtos)) return false;
  s.config = s.config || {};
  if (s.config.catalogo === CATALOGO_VERSAO) return false;
  const usados = new Set();
  const ordem = [];
  for (const [cat, destino, itens] of CATALOGO) {
    for (const [nome, preco] of itens) {
      let p = s.produtos.find((x) => !usados.has(x.id) && chaveNome(x.nome) === chaveNome(nome));
      if (p) Object.assign(p, { nome, cat, preco, destino, ativo: true });
      else {
        p = { id: 'c-' + slug(nome), nome, cat, preco, destino, ficha: [], ativo: true, descricao: '' };
        s.produtos.push(p);
      }
      usados.add(p.id); ordem.push(p.id);
    }
  }
  s.produtos.forEach((p) => { if (!usados.has(p.id)) p.ativo = false; });
  // mesma ordem do catálogo; os inativos ficam no fim
  const pos = new Map(ordem.map((id, k) => [id, k]));
  s.produtos.sort((a, b) => (pos.has(a.id) ? pos.get(a.id) : 1e6) - (pos.has(b.id) ? pos.get(b.id) : 1e6));
  s.config.catalogo = CATALOGO_VERSAO;
  return true;
}
