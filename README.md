# Bar 24 Horas · sistema (protótipo funcional)

Sistema de gestão do Bar 24 Horas: frente de caixa, garçom na maquininha (POS), cozinha (KDS), bar, mapa do salão, tablets fixos nas mesas, jogos (**sinuca por ficha** e cartas por tempo) com telas de parede, estoque com controle anti-furto, fornecedores, clientes e fiado, financeiro/notas, turno de caixa, relatório diário e usuários com PIN. Tema claro e escuro.

Stack: **React 19 + Vite 6**, sem roteador externo (rotas por `#hash`), sem backend: os dados ficam no `localStorage` do navegador.

## Como rodar

Requisitos: Node.js 18 ou mais novo.

```bash
npm install
npm run dev        # http://localhost:5173
npm run build      # gera dist/ (site estático)
npm run preview    # serve o dist/ em http://localhost:4173
```

Publicar: qualquer hospedagem estática (Vercel detecta Vite sozinho: build `npm run build`, saída `dist`; já existe `vercel.json`).

Primeiro acesso: a tela pede "Quem está usando?" e o PIN. Os usuários e PINs de teste estão em `src/seed.js` (troque antes de usar de verdade). Para voltar aos dados de exemplo: **Usuários → Restaurar dados de exemplo**, ou limpe o `localStorage` (chave `bar24-dados-v1`).

## O que mudou nesta versão

### 0. Anúncios no tablet da mesa (vitrine)

O tablet fixo da mesa (`#mesa-<id>?quiosque=1`) agora alterna entre três modos:

| Modo | Quando | O que aparece |
|---|---|---|
| **Vitrine** | ao ligar o tablet e depois de **10 s** sem tocar na tela | tela dividida: carrossel de anúncios de empresas parceiras (deitado: à esquerda; em pé: em cima) e o painel do bar com o botão grande **Ver cardápio e pedir**, Chamar garçom, Minha conta e o andamento dos pedidos |
| **Uso** | o cliente tocou em Ver cardápio / Minha conta | sistema da mesa em tela cheia, como antes. Não volta para a vitrine com uma janela aberta (ex.: Pix) ou com alguém digitando. O carrinho fica guardado |
| **Descanso** | depois de **2 voltas** no carrossel sem ninguém mexer | tela preta com o logo pequeno mudando de lugar; no Fully Kiosk o brilho também baixa (`fully.setScreenBrightness`). Um toque e volta a vitrine. O carrinho esquecido é limpo |

- Cada anúncio tem QR Code (ex.: WhatsApp do anunciante). Tocar no anúncio abre o QR grande e conta um "toque".
- Ordem inicial do carrossel: **Clínica CPX** e **Mercadinho CPX** (empresas dos donos), intercaladas com a **MindNext** ("Transforme sua ideia em sistema", paleta e logo da MindNext) em 2º, e um parceiro de exemplo em 4º. Contatos e logos da Clínica e do Mercadinho ainda são provisórios.
- **Gestão → Anúncios do tablet** (`#anuncios`, dono e gerente): cadastro com prévia ao vivo (modelo com cores prontas ou arte pronta 16:10 enviada pela empresa), valor por mês, data de término, ordem do carrossel, pausar, e os números para cobrar o anunciante (exibições e toques por dia, últimos 30 dias). Também ficam lá os tempos: segundos parado, segundos por anúncio e voltas antes de descansar.
- `?vitrine=1` força a vitrine fora do quiosque (para mostrar no computador). Só o tablet em quiosque conta exibições.

Código: `src/anuncios.jsx` (carrossel, slide, descanso), `src/anunciosDados.js` (anúncios de exemplo, configuração, cálculos), `src/pages/Anuncios.jsx` (gestão), `src/pages/Cliente.jsx` (`ClienteMesa`: modos e tempo parado), ações `A.salvarAnuncio / excluirAnuncio / moverAnuncio / configAnuncios / contarAnuncio` em `src/store.jsx`. Dados em `s.anuncios` e `s.config.anuncios`.

### 1. Sinuca cobrada POR FICHA, com controle separado por mesa (o mais importante)

Sinuca **não é por tempo**. Cada ficha vale uma partida (preço em `config.precoFicha`, padrão R$ 2,00, editável pelo dono/gerente na tela Jogos). Cada mesa de sinuca tem o próprio controle:

| O que o sistema guarda por mesa | Onde |
|---|---|
| Fichas **vendidas**, fichas **usadas** (partidas liberadas) e **saldo** (pagas e ainda não jogadas) | `mesa.sessao.fichas / usadas`, `saldoFichas()` |
| Cada lançamento: quantidade, valor, como foi cobrado (comanda, dinheiro, cartão, Pix), NSU da maquininha, quem lançou | `mesa.sessao.lanc[]` |
| Horário de cada partida (dá o tempo médio por partida e a ocupação) | `mesa.sessao.partidas[]` |
| Sessões encerradas (histórico por mesa) | `s.historicoSinuca[]` |
| Conferência do cofre da mesa (contagem cega) | `s.conferenciasFichas[]` |

Regras:
- **Lançado na conta:** escolhendo "Na comanda", as fichas entram como uma linha `Ficha sinuca · Sinuca N` (quantidade × preço) e as próximas fichas daquela mesa vão para a mesma comanda. Pago na hora, vira um pagamento com `mesaJogoId`.
- **Próxima partida** consome 1 ficha do saldo. Ao vender fichas para uma mesa sem partida, a primeira já começa.
- **Estorno** só do saldo não jogado e só com PIN de gerente/dono, com motivo. Desfaz o lançamento (tira da comanda ou registra devolução) e gera alerta para o dono. A linha da ficha não pode ser cancelada pela comanda, só pelo estorno da mesa.
- **Encerrar a mesa:** o saldo não estornado conta como jogado (o sistema avisa antes) e a sessão vai para o histórico.
- **Conferência do cofre:** o caixa conta as fichas do cofre da mesa sem ver o esperado; o sistema compara com as partidas registradas desde a última conferência. Ficha a mais = partida jogada sem lançamento → alerta.
- **Painel "Controle de fichas por mesa · hoje"** (tela Jogos): vendidas, estornadas, partidas, receita (comanda × na hora), média por partida, saldo agora, cofre, fichas por funcionário e sessões do dia com filtro por mesa. O **relatório do dia** (e o texto de WhatsApp) traz a sinuca por mesa e os alertas.
- **Tela da parede** (`#parede-sinuca-1`): "Ficha 2 de 5", fichas restantes, tempo da partida atual, aviso de última ficha.

Código: regras e cálculos em `src/sinuca.js`; ações em `src/store.jsx` (`A.venderFichas`, `A.novaPartida`, `A.estornarFichas`, `A.vincularComanda`, `A.encerrarJogo`, `A.conferirCofre`); telas em `src/pages/SinucaControle.jsx` (usadas em Jogos e no Garçom).

### 2. Garçom na maquininha (POS Smart Android)
- Tela do garçom (`#garcom`) ajustada para tela pequena (~360 px): cardápio em 3 colunas, barra fixa com total e "Enviar pedido".
- Nova aba **Sinuca** no garçom: liberar partida e vender fichas (na comanda ou cobrando na maquininha).
- **Ponto único de integração de pagamento:** `src/integracoes/pagamento.js` (função `cobrar()`), hoje **simulado**. A empresa da maquininha ainda não foi definida; quando for, só esse arquivo muda (o arquivo explica as opções: SDK Android via app casca/WebView, integração pela nuvem com webhook, Pix por API). O botão `src/integracoes/BotaoPOS.jsx` é usado no caixa e na sinuca, e o NSU fica gravado no pagamento.

### 3. Tablets fixos nas mesas (modo quiosque)
- Cada tablet abre `#mesa-<id>?quiosque=1` (ex.: no Fully Kiosk). Nesse modo some o link para o sistema, a tela volta ao cardápio após 2 min parada e o navegador é mantido aceso (Wake Lock). O endereço de cada mesa aparece em **Mesas e QR Codes**.
- Pedido feito no tablet de mesa com comanda aberta vai direto: pratos para a cozinha, bebidas para o bar (do PR anterior).

### 4. Equipe e PIN
- Gilmar (Dono) e Ingrid (Gerente) cadastrados. Ordem da tela de PIN: **Dono, Gerente, Garçom, Cozinha** (depois Caixa e Estoquista).
- Autorização de gerente reaproveitável: `usePinGestor()` em `src/sessao.jsx`.

### Já existia (PR anterior)
Pedido do tablet direto para cozinha/bar, caixa emite a conta e avisa o garçom, estoque anti-furto, turno de caixa com contagem cega, mapa do salão (trocar/juntar/transferir), fila de jogos por QR, telas de parede.

### Pagamento pelo tablet da mesa (InfinitePay)

Versão do APK **Bar 24 Mesa Pay** (`android/`, sabor `mesapay`, pacote `br.com.bar24horas.mesa.infinitepay`): na aba *Minha conta* o cliente toca em **Pagar minha conta** (ou paga só a parte dele) e paga com **Pix ou cartão de crédito** no checkout da InfinitePay, aqui no tablet ou pelo QR Code no próprio celular. Débito e aproximação não existem no checkout online: para eles, o garçom leva a maquininha.

Como funciona ([documentação oficial](https://www.infinitepay.io/checkout-documentacao)):

1. O tablet chama `POST /api/infinitepay/link` com a mesa. O servidor calcula o valor pela comanda e cria o link em `POST https://api.checkout.infinitepay.io/links` com `order_nsu` = `B24-<comanda>-<código>`, `redirect_url` = `/api/infinitepay/retorno` e `webhook_url` = `/api/infinitepay/webhook`.
2. Quando o cliente paga, a InfinitePay chama o webhook. O servidor **não confia no aviso**: confere em `POST /payment_check` (handle + order_nsu + transaction_nsu + slug) e o valor tem que ser o do link.
3. Confirmado, `A.checkoutPago` lança o pagamento no financeiro (Pix ou Cartão, com o NSU), fecha a comanda se ficou quitada e o tablet mostra **Pagamento aprovado**. Avisos repetidos não lançam duas vezes.

**Configurar na Vercel** (*Settings → Environment Variables*, depois *Redeploy*). A chave fica só no servidor, nunca no APK:

| Variável | O que é |
|---|---|
| `INFINITEPAY_HANDLE` | InfiniteTag da conta que recebe, sem o `$` (obrigatória) |
| `INFINITEPAY_API_KEY` | chave `inchk_...` do app InfinitePay (recomendada: link de uso único, validade de 30 min e Pix ligado) |
| `BAR24_URL_PUBLICA` | opcional, ex.: `https://bar24-sistema.vercel.app` (padrão: o endereço que recebeu o pedido) |

No app InfinitePay, ative **Checkout integrado**. A InfinitePay não tem ambiente de teste: faça uma compra real de **R$ 1,00** (comanda com um item de R$ 1,00) e estorne pelo app.

## Estrutura

```
src/
  main.jsx            layout, menu por papel, alertas/toasts e rotas
  store.jsx           estado global (localStorage) e TODAS as ações (objeto A)
  sinuca.js           regras e relatórios da sinuca por ficha
  seed.js             dados de exemplo, usuários, cardápio, mesas
  anuncios.jsx        vitrine do tablet da mesa (carrossel de anúncios e descanso)
  sessao.jsx          login por PIN, permissões por papel, usePinGestor
  integracoes/        pagamento.js (maquininha/Pix) e BotaoPOS.jsx
  pages/              uma tela por arquivo (Caixa, Garcom, Jogos, SinucaControle, Parede, Cliente...)
```

## Rotas

Equipe: `#` dashboard · `#caixa` · `#salao` · `#turno` · `#garcom` · `#cozinha` · `#jogos` · `#parede` · `#qrcodes` · `#produtos` · `#anuncios` · `#estoque` · `#fornecedores` · `#clientes` · `#financeiro` · `#relatorio` · `#usuarios`
Cliente / aparelhos fixos: `#mesa-<id>` (QR e tablet da mesa, `?quiosque=1` no tablet) · `#fila` · `#parede-<mesa>` (TV de cada mesa de jogo, ex.: `#parede-sinuca-1`)

## Para produção (próximos passos)

- **Backend + banco** (ex.: Supabase/Postgres ou API própria) com tempo real entre caixa, cozinha, garçons, tablets e TVs. Hoje cada navegador tem seus dados; a sincronização é só entre abas do mesmo navegador. As ações de `store.jsx` (objeto `A`) são o contrato natural para virar endpoints.
- **Maquininha:** implementar `src/integracoes/pagamento.js` com o SDK da adquirente escolhida.
- **Fiscal:** NFC-e/NF-e (hoje simulado). **Pix** com confirmação automática por webhook.
- **Segurança:** PIN validado no servidor, PINs de teste removidos, log de auditoria no banco.
- **Offline** no app do garçom e impressora térmica (conta e pedidos).
- Relatório noturno automático para o dono (WhatsApp/e-mail).

## Servidor (dados compartilhados entre aparelhos)

Caixa, cozinha, garçom e tablets das mesas usam o mesmo banco quando o sistema está publicado com servidor:

- `api/estado.js`: `GET /api/estado?desde=N` devolve só as mudanças depois da versão N (ou o estado inteiro); `POST /api/estado` recebe as mudanças feitas numa tela.
- `api/acao.js`: `POST /api/acao { acao, args, operador }` executa no servidor uma regra do sistema (`A.*` de `src/logica.js`). É a porta dos apps nativos (maquininha).
- `api/login.js`: `POST /api/login { pin }` para apps nativos.
- Regras em `src/logica.js` (as mesmas no navegador e no servidor); sincronização em `src/sync/patch.js`.

**Configurar na Vercel:** em *Storage → Create Database → Postgres (Neon)* ligue o banco ao projeto (cria `DATABASE_URL`/`POSTGRES_URL`). As tabelas são criadas sozinhas no primeiro acesso. Opcional: variável `BAR24_CHAVE` com uma senha; cada aparelho é conectado abrindo uma vez o link do sistema com `?chave=SENHA`.

Sem banco configurado o sistema continua funcionando como antes (dados no navegador). Para testar na rede local sem Vercel: `npm run build && npm run servidor` (grava em `.dados/`).
