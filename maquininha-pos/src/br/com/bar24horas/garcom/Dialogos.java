package br.com.bar24horas.garcom;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Janelas da maquininha: abrir comanda, recusar pedido do tablet, PIN do gerente, cancelar item e cobrar. */
final class Dialogos {
    private Dialogos() {}

    static final int TEMA = android.R.style.Theme_Material_Dialog_Alert;

    private static LinearLayout caixa(MainActivity m) {
        LinearLayout b = Ui.col();
        b.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(8));
        return b;
    }

    private static ScrollView rolar(MainActivity m, View v) {
        ScrollView s = new ScrollView(m);
        s.addView(v);
        return s;
    }

    private static Spinner seletor(MainActivity m, List<String> nomes) {
        Spinner s = new Spinner(m);
        ArrayAdapter<String> a = new ArrayAdapter<String>(m, android.R.layout.simple_spinner_item, nomes);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        return s;
    }

    // ------------------------------------------------------------ nova comanda
    static void novaComanda(final MainActivity m, final JSONArray comandas) {
        m.api.get("/mesas", new Api.Resposta() {
            public void ok(Object r) { novaComanda(m, comandas, Api.lista(r)); }
            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
        });
    }

    private static void novaComanda(final MainActivity m, JSONArray comandas, JSONArray mesas) {
        final List<String> ids = new ArrayList<String>();
        List<String> nomes = new ArrayList<String>();
        ids.add("");
        nomes.add("Sem mesa (balcão)");
        for (int i = 0; i < mesas.length(); i++) {
            JSONObject me = mesas.optJSONObject(i);
            boolean ocupada = false;
            for (int k = 0; k < comandas.length(); k++) if (me.optString("id").equals(comandas.optJSONObject(k).optString("mesa_id"))) ocupada = true;
            if (ocupada) continue;
            ids.add(me.optString("id"));
            nomes.add(me.optString("nome"));
        }
        LinearLayout b = caixa(m);
        b.addView(Ui.pequeno("Mesa (liga a comanda ao tablet da mesa)", Ui.MUTED));
        final Spinner mesa = seletor(m, nomes);
        b.addView(mesa);
        b.addView(Ui.pequeno("Nome da comanda (opcional)", Ui.MUTED), Ui.margem(12));
        final EditText rotulo = Ui.campo("Ex.: Aniversário do João", false);
        b.addView(rotulo);
        b.addView(Ui.pequeno("Pessoas", Ui.MUTED), Ui.margem(12));
        final int[] pessoas = {1};
        LinearLayout pl = Ui.linha();
        TextView menos = Ui.botao("−", Ui.NORMAL);
        final TextView n = Ui.texto("1", 22, Ui.TEXT, true);
        n.setGravity(android.view.Gravity.CENTER);
        TextView mais = Ui.botao("+", Ui.NORMAL);
        menos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pessoas[0] = Math.max(1, pessoas[0] - 1); n.setText(String.valueOf(pessoas[0])); } });
        mais.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pessoas[0] = Math.min(50, pessoas[0] + 1); n.setText(String.valueOf(pessoas[0])); } });
        pl.addView(menos);
        pl.addView(n, Ui.lp(Ui.dp(60), Ui.dp(48)));
        pl.addView(mais);
        b.addView(pl);
        final AlertDialog d = new AlertDialog.Builder(m, TEMA).setTitle("Nova comanda").setView(rolar(m, b)).setNegativeButton("Cancelar", null).create();
        TextView abrir = Ui.botao("Abrir comanda", Ui.PRIMARIO);
        abrir.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Ui.habilitar(v, false);
                try {
                    JSONObject corpo = new JSONObject();
                    String mid = ids.get(mesa.getSelectedItemPosition());
                    if (!mid.isEmpty()) corpo.put("mesa_id", mid);
                    corpo.put("pessoas", pessoas[0]);
                    String r = rotulo.getText().toString().trim();
                    if (!r.isEmpty()) corpo.put("rotulo", r);
                    m.api.post("/comandas", corpo, new Api.Resposta() {
                        public void ok(Object o) { d.dismiss(); m.irComanda(Api.obj(o).optString("id")); }
                        public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); d.dismiss(); }
                    });
                } catch (Exception e) { d.dismiss(); }
            }
        });
        b.addView(abrir, Ui.margem(16));
        d.show();
    }

    // ------------------------------------------------------------ recusar pedido do tablet
    static void recusarTablet(final MainActivity m, final JSONObject p, final MainActivity.Tela tela) {
        final String[] motivos = {"Peça direto comigo", "Acabou esse produto", "Pedido repetido"};
        new AlertDialog.Builder(m, TEMA).setTitle("Recusar pedido · " + p.optString("mesa_nome"))
                .setItems(motivos, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int i) {
                        try {
                            JSONObject corpo = new JSONObject();
                            corpo.put("motivo", motivos[i]);
                            m.api.post("/pedidos-tablet/" + p.optString("envio_id") + "/recusar", corpo, new Api.Resposta() {
                                public void ok(Object r) { m.aviso("Pedido recusado. A mesa vê o motivo no tablet.", false); tela.atualizar(); }
                                public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
                            });
                        } catch (Exception e) { /* nada */ }
                    }
                }).setNegativeButton("Voltar", null).show();
    }

    // ------------------------------------------------------------ PIN do gerente
    interface Autorizado { void com(JSONObject autorizacao, String motivo, AlertDialog janela, TextView erro); }

    static void pedirGerente(final MainActivity m, String titulo, String explicacao, String motivoPadrao, final boolean exigeMotivo, final Autorizado depois) {
        if (m.gestores.length() == 0) { m.aviso("Nenhum gerente cadastrado para autorizar.", true); return; }
        LinearLayout b = caixa(m);
        b.addView(Ui.texto(explicacao, 14, Ui.MUTED, false));
        b.addView(Ui.pequeno("Motivo", Ui.MUTED), Ui.margem(10));
        final EditText motivo = Ui.campo("Ex.: cliente pediu", false);
        motivo.setText(motivoPadrao);
        b.addView(motivo);
        b.addView(Ui.pequeno("Quem autoriza", Ui.MUTED), Ui.margem(10));
        List<String> nomes = new ArrayList<String>();
        for (int i = 0; i < m.gestores.length(); i++) nomes.add(m.gestores.optJSONObject(i).optString("nome") + " (" + m.gestores.optJSONObject(i).optString("papel") + ")");
        final Spinner quem = seletor(m, nomes);
        b.addView(quem);
        final TextView erro = Ui.faixa("", Ui.BAD);
        erro.setVisibility(View.GONE);
        b.addView(erro, Ui.margem(8));
        final AlertDialog[] d = new AlertDialog[1];
        Teclado t = new Teclado(m, "Autorizar", new Teclado.Ok() {
            public void pin(String pin) {
                if (exigeMotivo && motivo.getText().toString().trim().length() < 3) { erro.setText("Escreva o motivo."); erro.setVisibility(View.VISIBLE); return; }
                try {
                    JSONObject aut = new JSONObject();
                    aut.put("usuario_id", m.gestores.optJSONObject(quem.getSelectedItemPosition()).optString("id"));
                    aut.put("pin", pin);
                    depois.com(aut, motivo.getText().toString().trim(), d[0], erro);
                } catch (Exception e) { /* nada */ }
            }
        });
        b.addView(t, Ui.margem(8));
        d[0] = new AlertDialog.Builder(m, TEMA).setTitle(titulo).setView(rolar(m, b)).setNegativeButton("Cancelar", null).create();
        d[0].show();
    }

    static void autorizarTaxa(final MainActivity m, final TelaComanda tela, final String comandaId, final JSONObject dados, String titulo) {
        pedirGerente(m, titulo, "É direito do cliente, mas mexe no valor da conta: precisa do PIN de um gerente ou do dono, e fica registrado.",
                "Cliente pediu", false, new Autorizado() {
                    public void com(JSONObject aut, String motivo, final AlertDialog janela, final TextView erro) {
                        try {
                            JSONObject corpo = new JSONObject(dados.toString());
                            corpo.put("autorizacao", aut);
                            if (!motivo.isEmpty()) corpo.put("motivo", motivo);
                            m.api.post("/comandas/" + comandaId + "/taxas", corpo, new Api.Resposta() {
                                public void ok(Object r) { janela.dismiss(); m.aviso("Conta atualizada.", false); tela.recarregar(Api.obj(r)); }
                                public void erro(Api.Erro e) { erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
                            });
                        } catch (Exception e) { /* nada */ }
                    }
                });
    }

    // ------------------------------------------------------------ cancelar item
    static void cancelarItem(final MainActivity m, final TelaComanda tela, final String comandaId, final JSONObject item) {
        final String caminho = "/comandas/" + comandaId + "/itens/" + item.optString("id") + "/cancelar";
        if ("pendente".equals(item.optString("status"))) {
            m.api.post(caminho, null, new Api.Resposta() {
                public void ok(Object r) { tela.recarregar(Api.obj(r)); }
                public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
            });
            return;
        }
        pedirGerente(m, "Cancelar " + item.optInt("qtd") + "× " + item.optString("nome"),
                "O item já foi para " + ("cozinha".equals(item.optString("destino")) ? "a cozinha" : "o bar") + ". Precisa do PIN de um gerente ou do dono, e fica registrado.",
                "", true, new Autorizado() {
                    public void com(JSONObject aut, String motivo, final AlertDialog janela, final TextView erro) {
                        try {
                            JSONObject corpo = new JSONObject();
                            corpo.put("motivo", motivo);
                            corpo.put("autorizacao", aut);
                            m.api.post(caminho, corpo, new Api.Resposta() {
                                public void ok(Object r) { janela.dismiss(); m.aviso("Item cancelado e registrado.", false); tela.recarregar(Api.obj(r)); }
                                public void erro(Api.Erro e) { erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
                            });
                        } catch (Exception e) { /* nada */ }
                    }
                });
    }

    // ------------------------------------------------------------ cobrar
    static void cobrar(final MainActivity m, final TelaComanda tela, final JSONObject c) {
        final JSONObject t = c.optJSONObject("totais");
        if (t == null) return;
        final long falta = t.optLong("falta");
        String papel = m.api.usuario().optString("papel");
        // 01/12: o garçom também recebe em dinheiro (fica com ele até entregar ao caixa)
        final boolean dinheiro = "Caixa".equals(papel) || "Gerente".equals(papel) || "Dono".equals(papel) || "Garçom".equals(papel);
        final boolean garcom = "Garçom".equals(papel);

        LinearLayout b = caixa(m);
        b.addView(Ui.par("Itens", Ui.brl(t.optLong("subtotal")), Ui.MUTED, false));
        if (t.optLong("servico") > 0) b.addView(Ui.par("Serviço " + t.optInt("servico_percent") + "% (opcional)", Ui.brl(t.optLong("servico")), Ui.MUTED, false));
        if (t.optLong("couvert") > 0) b.addView(Ui.par("Couvert artístico", Ui.brl(t.optLong("couvert")), Ui.MUTED, false));
        if (t.optLong("pago") > 0) b.addView(Ui.par("Já pago", "−" + Ui.brl(t.optLong("pago")), Ui.OK_TEXT, false));
        b.addView(Ui.par("Falta", Ui.brl(falta), Ui.ACCENT, true));

        b.addView(Ui.pequeno("Valor deste pagamento (pode dividir)", Ui.MUTED), Ui.margem(12));
        final EditText valor = Ui.campo("0,00", false);
        valor.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        valor.setText(Ui.reais(falta));
        b.addView(valor);
        LinearLayout div = Ui.linha();
        String[] partes = {"Tudo", "÷2", "÷3", "÷4"};
        for (int i = 0; i < partes.length; i++) {
            final int por = i + 1;
            TextView p = Ui.botaoPequeno(partes[i], Ui.FANTASMA);
            p.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { valor.setText(Ui.reais((falta + por - 1) / por)); }
            });
            div.addView(p, Ui.lpPeso(1));
            if (i < partes.length - 1) div.addView(Ui.espaco(6));
        }
        b.addView(div, Ui.margem(6));

        final String[] metodo = {m.pos.pronta() ? "credito" : dinheiro ? "dinheiro" : "credito"};
        final List<TextView> botoes = new ArrayList<TextView>();
        final String[][] opcoes = dinheiro
                ? new String[][]{{"credito", "Crédito"}, {"debito", "Débito"}, {"pix", "Pix"}, {"dinheiro", "Dinheiro"}}
                : new String[][]{{"credito", "Crédito"}, {"debito", "Débito"}, {"pix", "Pix"}};
        final LinearLayout dinheiroBox = Ui.col();
        final EditText recebido = Ui.campo("Valor recebido (para o troco)", false);
        recebido.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final TextView troco = Ui.texto("", 16, Ui.TEXT, true);
        dinheiroBox.addView(recebido, Ui.margem(8));
        dinheiroBox.addView(troco, Ui.margem(4));
        TextWatcher calc = new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            public void onTextChanged(CharSequence a, int x, int y, int z) { }
            public void afterTextChanged(Editable e) {
                long v = Math.min(falta, Ui.centavos(valor.getText().toString()));
                long r = Ui.centavos(recebido.getText().toString());
                troco.setText(r > 0 && v > 0 ? "Troco: " + Ui.brl(Math.max(0, r - v)) : "");
            }
        };
        recebido.addTextChangedListener(calc);
        valor.addTextChangedListener(calc);

        LinearLayout met = Ui.linha();
        for (int i = 0; i < opcoes.length; i++) {
            final String k = opcoes[i][0];
            final TextView mb = Ui.botaoPequeno(opcoes[i][1], k.equals(metodo[0]) ? Ui.PRIMARIO : Ui.NORMAL);
            mb.setTag(k);
            botoes.add(mb);
            mb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    metodo[0] = k;
                    for (TextView o : botoes) Ui.estilo(o, k.equals(o.getTag()) ? Ui.PRIMARIO : Ui.NORMAL);
                    dinheiroBox.setVisibility("dinheiro".equals(k) ? View.VISIBLE : View.GONE);
                }
            });
            met.addView(mb, Ui.lpPeso(1));
            if (i < opcoes.length - 1) met.addView(Ui.espaco(6));
        }
        b.addView(Ui.pequeno("Forma de pagamento", Ui.MUTED), Ui.margem(12));
        b.addView(met, Ui.margem(4));
        dinheiroBox.setVisibility("dinheiro".equals(metodo[0]) ? View.VISIBLE : View.GONE);
        b.addView(dinheiroBox);
        if (!m.pos.pronta()) b.addView(Ui.faixa("O app de Pagamento não foi encontrado neste aparelho: cartão e Pix só funcionam na maquininha do bar.", Ui.BAD), Ui.margem(8));
        // nota fiscal: fica registrada como pendente em Financeiro e notas (com o CPF, se o cliente quiser)
        final boolean[] nota = { !c.isNull("nota_pedida_em") };
        final TextView notaBtn = Ui.chip("Emitir nota fiscal (NFC-e)", nota[0]);
        final EditText cpf = Ui.campo("CPF na nota (opcional)", true);
        cpf.setText(c.optString("nota_cpf", ""));
        cpf.setVisibility(nota[0] ? View.VISIBLE : View.GONE);
        notaBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                nota[0] = !nota[0];
                Ui.estilo(notaBtn, nota[0] ? Ui.PRIMARIO : Ui.NORMAL);
                cpf.setVisibility(nota[0] ? View.VISIBLE : View.GONE);
            }
        });
        Ui.estilo(notaBtn, nota[0] ? Ui.PRIMARIO : Ui.NORMAL);
        b.addView(notaBtn, Ui.margem(12));
        b.addView(cpf, Ui.margem(6));
        final TextView erro = Ui.faixa("", Ui.BAD);
        erro.setVisibility(View.GONE);
        b.addView(erro, Ui.margem(8));

        final AlertDialog d = new AlertDialog.Builder(m, TEMA).setTitle("Cobrar · Comanda " + c.optInt("numero")).setView(rolar(m, b)).setNegativeButton("Voltar", null).create();
        final TextView ok = Ui.botao("Cobrar", Ui.SUCESSO);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final long v1 = Ui.centavos(valor.getText().toString());
                if (v1 <= 0) { erro.setText("Valor inválido."); erro.setVisibility(View.VISIBLE); return; }
                if (v1 > falta && !"dinheiro".equals(metodo[0])) { erro.setText("O valor passa do que falta (" + Ui.brl(falta) + ")."); erro.setVisibility(View.VISIBLE); return; }
                String doc = cpf.getText().toString().replaceAll("[^0-9]", "");
                if (nota[0] && !doc.isEmpty() && doc.length() != 11 && doc.length() != 14) { erro.setText("CPF com 11 números (ou CNPJ com 14)."); erro.setVisibility(View.VISIBLE); return; }
                Ui.habilitar(ok, false);
                if (nota[0]) {
                    try {
                        JSONObject cn = new JSONObject();
                        if (!doc.isEmpty()) cn.put("cpf", doc);
                        m.api.post("/comandas/" + c.optString("id") + "/nota", cn, new Api.Resposta() {
                            public void ok(Object r) { }
                            public void erro(Api.Erro e) { m.aviso("Nota: " + e.getMessage(), true); }
                        });
                    } catch (Exception e) { /* nada */ }
                }
                if ("dinheiro".equals(metodo[0])) { pagarDinheiro(m, tela, c, Math.min(v1, falta), Ui.centavos(recebido.getText().toString()), d, erro, ok); return; }
                // confere no servidor, logo antes de abrir o pagamento, se ainda falta esse valor (outro aparelho pode ter cobrado)
                m.api.get("/comandas/" + c.optString("id"), new Api.Resposta() {
                    public void ok(Object r) {
                        JSONObject atual = Api.obj(r);
                        long faltaAgora = atual.optJSONObject("totais") == null ? 0 : atual.optJSONObject("totais").optLong("falta");
                        if (!"aberta".equals(atual.optString("status")) || faltaAgora < v1) {
                            Ui.habilitar(ok, true);
                            erro.setText("A conta mudou: agora falta " + Ui.brl(faltaAgora) + ". Confira antes de cobrar.");
                            erro.setVisibility(View.VISIBLE);
                            tela.recarregar(atual);
                            return;
                        }
                        d.dismiss();
                        m.pos.cobrar(atual, metodo[0], v1);
                    }
                    public void erro(Api.Erro e) { Ui.habilitar(ok, true); erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
                });
            }
        });
        b.addView(ok, Ui.margem(12));
        d.show();
    }

    private static void pagarDinheiro(final MainActivity m, final TelaComanda tela, JSONObject c, final long valor, final long recebido,
                                      final AlertDialog d, final TextView erro, final TextView ok) {
        try {
            JSONObject corpo = new JSONObject();
            corpo.put("metodo", "dinheiro");
            corpo.put("valor_centavos", valor);
            corpo.put("chave", Api.novaChave());
            m.api.post("/comandas/" + c.optString("id") + "/pagamentos", corpo, new Api.Resposta() {
                public void ok(Object r) {
                    d.dismiss();
                    long tr = recebido > valor ? recebido - valor : 0;
                    JSONObject cm = Api.obj(r).optJSONObject("comanda");
                    if (tr > 0) m.alerta("Troco", "Devolva " + Ui.brl(tr) + " ao cliente.");
                    m.aviso("Garçom".equals(m.api.usuario().optString("papel")) ? "Dinheiro registrado: entregue " + Ui.brl(valor) + " ao caixa." : "Dinheiro registrado.", false);
                    tela.aoPagar(cm);
                }
                public void erro(Api.Erro e) { Ui.habilitar(ok, true); erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
            });
        } catch (Exception e) { Ui.habilitar(ok, true); }
    }

    // ------------------------------------------------------------ pré-conta (impressora da maquininha, 32 colunas)
    static String preConta(JSONObject c) {
        StringBuilder s = new StringBuilder();
        s.append(centro("24 HORAS BAR")).append('\n');
        s.append(centro("PRE-CONTA - NAO E DOCUMENTO FISCAL")).append('\n');
        s.append(linha('-')).append('\n');
        s.append("Comanda ").append(c.optInt("numero"));
        if (!c.isNull("mesa_nome")) s.append(" - ").append(c.optString("mesa_nome"));
        s.append('\n');
        s.append(new SimpleDateFormat("dd/MM/yyyy HH:mm", new Locale("pt", "BR")).format(new Date())).append('\n');
        s.append(linha('-')).append('\n');
        JSONArray it = c.optJSONArray("itens");
        for (int i = 0; it != null && i < it.length(); i++) {
            JSONObject x = it.optJSONObject(i);
            String st = x.optString("status");
            if ("cancelado".equals(st) || "recusado".equals(st) || "aguardando".equals(st)) continue;
            s.append(colunas(x.optInt("qtd") + "x " + x.optString("nome"), Ui.reais(x.optLong("preco_centavos") * x.optInt("qtd")))).append('\n');
        }
        JSONObject t = c.optJSONObject("totais");
        if (t == null) t = new JSONObject();
        s.append(linha('-')).append('\n');
        s.append(colunas("Consumo", Ui.reais(t.optLong("subtotal")))).append('\n');
        if (t.optLong("servico") > 0) s.append(colunas("Servico " + t.optInt("servico_percent") + "% (opcional)", Ui.reais(t.optLong("servico")))).append('\n');
        if (t.optLong("couvert") > 0) s.append(colunas("Couvert " + c.optInt("pessoas") + "x" + Ui.reais(t.optLong("couvert_por_pessoa")), Ui.reais(t.optLong("couvert")))).append('\n');
        s.append(colunas("TOTAL", "R$ " + Ui.reais(t.optLong("total")))).append('\n');
        if (t.optLong("pago") > 0) {
            s.append(colunas("Ja pago", Ui.reais(t.optLong("pago")))).append('\n');
            s.append(colunas("FALTA", "R$ " + Ui.reais(t.optLong("falta")))).append('\n');
        }
        if (c.optInt("pessoas") > 1) s.append(colunas("Por pessoa (" + c.optInt("pessoas") + ")", Ui.reais((t.optLong("falta") + c.optInt("pessoas") - 1) / c.optInt("pessoas")))).append('\n');
        s.append(linha('-')).append('\n');
        s.append("A taxa de servico e opcional.\n\n\n");
        return s.toString();
    }

    private static final int COLS = 32;
    private static String linha(char ch) { StringBuilder s = new StringBuilder(); for (int i = 0; i < COLS; i++) s.append(ch); return s.toString(); }
    private static String centro(String t) {
        if (t.length() >= COLS) return t.substring(0, COLS);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < (COLS - t.length()) / 2; i++) s.append(' ');
        return s.append(t).toString();
    }
    private static String colunas(String a, String b) {
        int max = COLS - b.length() - 1;
        if (a.length() > max) a = a.substring(0, Math.max(0, max));
        StringBuilder s = new StringBuilder(a);
        while (s.length() + b.length() < COLS) s.append(' ');
        return s.append(b).toString();
    }

    // ------------------------------------------------------------ monte do seu jeito (lanches e pratos)
    interface Montado { void com(JSONArray retirar, JSONArray adicionais, int qtd); }

    static boolean temOpcoes(JSONObject p) {
        JSONArray r = p.optJSONArray("retiraveis"), a = p.optJSONArray("adicionais");
        return (r != null && r.length() > 0) || (a != null && a.length() > 0);
    }

    /** Tirar ingrediente não muda o preço; cada adicional soma o preço do cadastro (o servidor confere). */
    static void montar(final MainActivity m, final JSONObject p, final Montado pronto) {
        // ingredientes: lista de {nome, insumo_id} (versões antigas mandavam só o nome)
        final JSONArray ret = new JSONArray();
        JSONArray r0 = p.optJSONArray("retiraveis");
        for (int i = 0; r0 != null && i < r0.length(); i++) ret.put(r0.optJSONObject(i) != null ? r0.optJSONObject(i).optString("nome") : r0.optString(i));
        final JSONArray ads = p.optJSONArray("adicionais") == null ? new JSONArray() : p.optJSONArray("adicionais");
        final boolean[] tira = new boolean[ret.length()];
        final int[] qa = new int[ads.length()];
        final int[] qtd = { 1 };
        LinearLayout b = caixa(m);
        final TextView total = Ui.texto("", 17, Ui.ACCENT, true);
        final Runnable conta = new Runnable() { public void run() {
            long v = p.optLong("preco_centavos");
            for (int i = 0; i < ads.length(); i++) v += qa[i] * ads.optJSONObject(i).optLong("preco_centavos");
            total.setText((qtd[0] > 1 ? qtd[0] + " × " + Ui.brl(v) + " = " : "") + Ui.brl(v * qtd[0]));
        } };
        if (ads.length() > 0) {
            b.addView(Ui.secao("Deseja adicionar algum ingrediente?"));
            b.addView(Ui.pequeno("Até 3 de cada. Cada um soma no preço.", Ui.MUTED));
            for (int i = 0; i < ads.length(); i++) {
                final int k = i;
                LinearLayout l = Ui.linha();
                TextView nome = Ui.texto("Adicionar: " + ads.optJSONObject(i).optString("nome") + "\n+ " + Ui.brl(ads.optJSONObject(i).optLong("preco_centavos")), 15, Ui.TEXT, false);
                l.addView(nome, Ui.lpPeso(1));
                final TextView n = Ui.texto("0", 18, Ui.TEXT, true);
                n.setGravity(android.view.Gravity.CENTER);
                TextView menos = Ui.botaoPequeno("−", Ui.NORMAL), mais = Ui.botaoPequeno("+", Ui.NORMAL);
                menos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qa[k] = Math.max(0, qa[k] - 1); n.setText(String.valueOf(qa[k])); conta.run(); } });
                mais.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qa[k] = Math.min(3, qa[k] + 1); n.setText(String.valueOf(qa[k])); conta.run(); } });
                l.addView(menos);
                l.addView(n, Ui.lp(Ui.dp(40), Ui.dp(40)));
                l.addView(mais);
                b.addView(l, Ui.margem(6));
            }
        }
        if (ret.length() > 0) {
            b.addView(Ui.secao("Deseja retirar algum ingrediente?"));
            b.addView(Ui.pequeno("Toque para tirar. O preço continua o mesmo.", Ui.MUTED));
            for (int i = 0; i < ret.length(); i++) {
                final int k = i;
                final TextView t = Ui.chip("Retirar: " + ret.optString(i), true);
                t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    tira[k] = !tira[k];
                    t.setText(tira[k] ? "SEM " + ret.optString(k).toUpperCase() : "Retirar: " + ret.optString(k));
                    Ui.estilo(t, tira[k] ? Ui.PERIGO : Ui.NORMAL);
                } });
                Ui.estilo(t, Ui.NORMAL);
                b.addView(t, Ui.margem(6));
            }
        }
        b.addView(Ui.secao("Quantidade"));
        LinearLayout pl = Ui.linha();
        TextView menos = Ui.botao("−", Ui.NORMAL);
        final TextView n = Ui.texto("1", 22, Ui.TEXT, true);
        n.setGravity(android.view.Gravity.CENTER);
        TextView mais = Ui.botao("+", Ui.NORMAL);
        menos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qtd[0] = Math.max(1, qtd[0] - 1); n.setText(String.valueOf(qtd[0])); conta.run(); } });
        mais.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qtd[0] = Math.min(10, qtd[0] + 1); n.setText(String.valueOf(qtd[0])); conta.run(); } });
        pl.addView(menos);
        pl.addView(n, Ui.lp(Ui.dp(60), Ui.dp(48)));
        pl.addView(mais);
        b.addView(pl);
        b.addView(total, Ui.margem(12));
        conta.run();
        final AlertDialog d = new AlertDialog.Builder(m, TEMA).setTitle("Monte do seu jeito · " + p.optString("nome")).setView(rolar(m, b)).setNegativeButton("Cancelar", null).create();
        TextView ok = Ui.botao("Adicionar", Ui.PRIMARIO);
        ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            JSONArray r = new JSONArray(), a = new JSONArray();
            for (int i = 0; i < ret.length(); i++) if (tira[i]) r.put(ret.optString(i));
            for (int i = 0; i < ads.length(); i++) for (int j = 0; j < qa[i]; j++) a.put(ads.optJSONObject(i).optString("nome"));
            d.dismiss();
            pronto.com(r, a, qtd[0]);
        } });
        b.addView(ok, Ui.margem(16));
        d.show();
    }
}
