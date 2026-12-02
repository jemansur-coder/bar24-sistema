# App nativo do garçom para a maquininha GetNet

Versão **sem WebView** do app do garçom, feita para passar na certificação da Get Store. As telas são nativas (Java) e todos os dados vêm do servidor do sistema (`/api/garcom`, `/api/acao`, `/api/login`), então caixa, cozinha e tablets das mesas veem tudo na hora.

| | |
|---|---|
| Pacote | `br.com.bar24horas.garcom.getnet` |
| Versão | 1.0.0 (versionCode 1). A cada envio à Get Store, aumente o `versionCode` em `app/build.gradle`. |
| Android | minSdk 22, targetSdk 30 (roda em 7.1, 10, 11 e 13) |
| Permissões | só `INTERNET` e `ACCESS_NETWORK_STATE` |
| Assinatura | v1 + v2 |

## Telas

1. **Configuração** (primeira abertura): endereço do sistema, chave do bar e modo teste. Botão **Fale Conosco**.
2. **Entrar**: PIN do garçom (o mesmo do sistema).
3. **Comandas**: avisos de mesa chamando (**Atender**) e de pedido pronto (**Entreguei na mesa**), botão **Nova comanda**, filtro *Minhas / Todas abertas*.
4. **Nova comanda**: nome opcional + escolha da mesa. Abre direto o cardápio.
5. **Comanda**: itens com situação (não enviado, na cozinha, pronto, entregue), +/− nos não enviados, **Enviar pedido**, **Cobrar**, **Imprimir conferência**.
6. **Cardápio**: categorias e produtos (esgotados bloqueados), botão + para lançar.
7. **Cobrar**: valor (permite dividir) e Crédito / Débito / Pix. Abre o pagamento da GetNet (`getnet://pagamento/v3/payment`). Aprovado: lança no caixa e fecha a comanda se ficou quitada.
8. **Fale Conosco**: contatos de suporte, versão, nº de série, Android.

**Modo teste** (ligado por padrão): a cobrança é aprovada sem abrir a GetNet, para testar fora da maquininha.

## O que falta da GetNet

- **SDK de Hardware** (`.aar`, portal GetNet → Downloads, com login): copie para `app/libs/` e complete `GetnetSdk.java` (impressão e nº de série). Sem ele, "Imprimir conferência" mostra a prévia na tela.
- Conferir os nomes dos campos do deep link de pagamento (`Getnet.java`) com a documentação do portal.

## Gerar o APK

- Android Studio: abrir a pasta `android-getnet/` → *Build → Generate Signed APK* (marque V1 e V2).
- Linha de comando: `cd android-getnet && ./gradlew assembleRelease`.
- Sem Android SDK (Ubuntu): `android-getnet/build-apk-sem-android-studio.sh [chave.keystore] [senha]`.
- GitHub Actions: workflow *APKs*, artefato `bar24-garcom-getnet-apk`.
