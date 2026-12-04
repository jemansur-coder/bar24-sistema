package br.com.bar24horas.garcom;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Comanda aberta (protótipo: cardápio + "Pedido" + barra fixa embaixo).
 * Cada toque num produto soma 1 na mesma linha; "Enviar pedido" manda bebidas ao bar e pratos à cozinha.
 */
final class TelaComanda implements MainActivity.Tela {
    static final String[] OBS = {"Sem cebola", "Bem passado", "Bem gelada", "Com copo", "Gelo e limão", "Sem sal"};
    static final int[] CORES = {0xFF5A2A1E, 0xFF5A4A1E, 0xFF1E3A5A, 0xFF2A5A3A, 0xFF4A2A5A, 0xFF5A2A4A, 0xFF2A4A5A};

    private final MainActivity m;
    private final String id;
    private JSONObject c;
    private String assinatura = "";
    private boolean ocupado = false;

    private final LinearLayout raiz;
    private final TextView titulo, subtitulo;
    private final LinearLayout chips, grade, obsBox, pedidoBox;
    private final EditText codigo, busca;
    private final TextView barraTotal, barraInfo, barraEnviar;
    private String categoria = null;
    private final Map<String, TextView> selos = new HashMap<String, TextView>();

    TelaComanda(MainActivity m, String id) {
        this.m = m;
        this.id = id;
        raiz = Ui.col();

        LinearLayout topo = Ui.linha();
        topo.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        topo.setBackgroundColor(Ui.BG2);
        TextView voltar = Ui.botaoPequeno("←", Ui.NORMAL);
        voltar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { voltar(); } });
        topo.addView(voltar);
        LinearLayout tt = Ui.col();
        tt.setPadding(Ui.dp(12), 0, 0, 0);
        titulo = Ui.texto("Comanda", 20, Ui.TEXT, true);
        subtitulo = Ui.pequeno("", Ui.MUTED);
        Ui.limitar(subtitulo, 2);
        tt.addView(titulo);
        tt.addView(subtitulo);
        topo.addView(tt, Ui.lpPeso(1));
        raiz.addView(topo);

        ScrollView s = new ScrollView(m);
        LinearLayout corpo = Ui.col();
        corpo.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(20));
        s.addView(corpo);
        raiz.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // código rápido: "41" = 1 unidade, "41*3" = 3 unidades
        LinearLayout cod = Ui.linha();
        codigo = Ui.campo("Código (41 ou 41*3)", false);
        codigo.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        codigo.setImeOptions(EditorInfo.IME_ACTION_DONE);
        codigo.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, KeyEvent e) { porCodigo(); return true; }
        });
        cod.addView(codigo, Ui.lpPeso(1));
        cod.addView(Ui.espaco(8));
        TextView lancar = Ui.botao("Lançar", Ui.PRIMARIO);
        lancar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { porCodigo(); } });
        cod.addView(lancar);
        corpo.addView(cod);

        busca = Ui.campo("Buscar pelo nome", false);
        busca.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int x, int d) { }
            public void onTextChanged(CharSequence a, int b, int x, int d) { }
            public void afterTextChanged(Editable e) { montarGrade(); }
        });
        corpo.addView(busca, Ui.margem(8));
        chips = Ui.linha();
        corpo.addView(Ui.rolarLado(chips), Ui.margem(8));
        grade = Ui.col();
        corpo.addView(grade, Ui.margem(8));
        obsBox = Ui.col();
        corpo.addView(obsBox, Ui.margem(8));
        pedidoBox = Ui.card(0);
        corpo.addView(pedidoBox, Ui.margem(12));

        // barra fixa: total e enviar sem precisar rolar
        LinearLayout barra = Ui.linha();
        barra.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        barra.setBackgroundColor(Ui.BG2);
        LinearLayout bt = Ui.col();
        barraInfo = Ui.pequeno("Total", Ui.MUTED);
        barraTotal = Ui.texto(Ui.brl(0), 20, Ui.TEXT, true);
        bt.addView(barraInfo);
        bt.addView(barraTotal);
        barra.addView(bt, Ui.lpPeso(1));
        barraEnviar = Ui.botao("Enviar pedido", Ui.PRIMARIO);
        barraEnviar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { enviar(); } });
        barra.addView(barraEnviar);
        raiz.addView(barra);

        montarCategorias();
        montarGrade();
        atualizar();
    }

    public View view() { return raiz; }

    public boolean voltar() { m.irComandas(); return true; }

    public void atualizar() {
        m.carregarCardapio(false);
        m.api.get("/comandas/" + id, new Api.Resposta() {
            public void ok(Object r) { aplicar(Api.obj(r)); }
            public void erro(Api.Erro e) { if (e.status == 404) { m.aviso("Comanda não encontrada.", true); m.irComandas(); } }
        });
    }

    void cardapioMudou() { montarCategorias(); montarGrade(); }

    void aoPagar(JSONObject comanda) {
        if (comanda == null) { atualizar(); return; }
        if (!"aberta".equals(comanda.optString("status"))) { m.irComandas(); return; }
        aplicar(comanda);
    }

    private void aplicar(JSONObject nova) {
        if (nova == null || !nova.has("id")) return;
        if (!"aberta".equals(nova.optString("status"))) {
            m.aviso("Comanda " + nova.optInt("numero") + " fechada.", false);
            m.irComandas();
            return;
        }
        c = nova;
        String a = nova.toString();
        if (a.equals(assinatura)) return;
        assinatura = a;
        titulo.setText("Comanda " + c.optInt("numero"));
        subtitulo.setText((c.isNull("mesa_nome") ? "Balcão" : c.optString("mesa_nome")) + " · "
                + (c.isNull("rotulo") || c.optString("rotulo").isEmpty() ? "" : c.optString("rotulo") + " · ")
                + c.optInt("pessoas") + " pessoa(s) · há " + Ui.desde(c.optString("aberta_em")) + " · " + c.optString("garcom"));
        atualizarSelos();
        montarObs();
        montarPedido();
    }

    // ------------------------------------------------------------ cardápio
    private List<String> categorias() {
        List<String> l = new ArrayList<String>();
        for (int i = 0; i < m.cardapio.length(); i++) {
            String cat = m.cardapio.optJSONObject(i).optString("categoria");
            if (!l.contains(cat)) l.add(cat);
        }
        return l;
    }

    private void montarCategorias() {
        chips.removeAllViews();
        List<String> cats = categorias();
        if (categoria == null || !cats.contains(categoria)) categoria = cats.isEmpty() ? null : cats.get(0);
        for (final String cat : cats) {
            TextView ch = Ui.chip(cat, cat.equals(categoria));
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { categoria = cat; busca.setText(""); montarCategorias(); montarGrade(); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = Ui.dp(6);
            chips.addView(ch, p);
        }
    }

    private void montarGrade() {
        grade.removeAllViews();
        selos.clear();
        String q = busca.getText().toString().trim().toLowerCase();
        List<JSONObject> lista = new ArrayList<JSONObject>();
        for (int i = 0; i < m.cardapio.length(); i++) {
            JSONObject p = m.cardapio.optJSONObject(i);
            boolean ok = q.isEmpty() ? p.optString("categoria").equals(categoria)
                    : p.optString("nome").toLowerCase().contains(q) || String.valueOf(p.optInt("codigo")).equals(q);
            if (ok) lista.add(p);
        }
        if (lista.isEmpty()) { grade.addView(Ui.texto(m.cardapio.length() == 0 ? "Carregando cardápio…" : "Nada encontrado.", 15, Ui.MUTED, false)); return; }
        LinearLayout row = null;
        for (int i = 0; i < lista.size(); i++) {
            if (i % 3 == 0) { row = Ui.linha(); row.setGravity(Gravity.TOP); grade.addView(row, Ui.margem(i == 0 ? 0 : 6)); }
            LinearLayout.LayoutParams p = Ui.lpPeso(1);
            p.setMargins(Ui.dp(3), 0, Ui.dp(3), 0);
            row.addView(produto(lista.get(i)), p);
        }
        int sobra = lista.size() % 3;
        if (sobra > 0) for (int k = sobra; k < 3; k++) { LinearLayout.LayoutParams p = Ui.lpPeso(1); p.setMargins(Ui.dp(3), 0, Ui.dp(3), 0); row.addView(new View(m), p); }
        atualizarSelos();
    }

    private View produto(final JSONObject p) {
        FrameLayout f = new FrameLayout(m);
        LinearLayout t = Ui.col();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(Ui.dp(6), Ui.dp(8), Ui.dp(6), Ui.dp(8));
        t.setBackground(Ui.fundo(Ui.CARD, 14, 1, Ui.LINE));
        boolean esgotado = p.optBoolean("esgotado");
        FrameLayout img = new FrameLayout(m);
        int cor = CORES[Math.abs(p.optString("categoria").hashCode()) % CORES.length];
        img.setBackground(Ui.fundo(cor, 10, 0, 0));
        TextView ini = Ui.texto(p.optString("nome").substring(0, Math.min(2, p.optString("nome").length())), 16, 0xCCFFFFFF, true);
        ini.setGravity(Gravity.CENTER);
        img.addView(ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!p.isNull("foto_versao") && p.optInt("foto_versao") > 0) {
            ImageView iv = new ImageView(m);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            iv.setBackground(Ui.fundo(cor, 10, 0, 0));
            img.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            m.fotos.carregar(iv, p.optString("id"), p.optInt("foto_versao"));
        }
        t.addView(img, Ui.lp(Ui.dp(44), Ui.dp(44)));
        TextView nome = Ui.texto(p.optString("nome"), 13, Ui.TEXT, true);
        nome.setGravity(Gravity.CENTER);
        Ui.limitar(nome, 2);
        t.addView(nome, Ui.margem(4));
        TextView cod = Ui.pequeno("cód. " + p.optInt("codigo"), Ui.MUTED);
        cod.setTextSize(11);
        cod.setGravity(Gravity.CENTER);
        t.addView(cod);
        TextView preco = Ui.texto(Ui.brl(p.optLong("preco_centavos")), 13, Ui.ACCENT, true);
        preco.setGravity(Gravity.CENTER);
        t.addView(preco);
        f.addView(t);
        TextView selo = Ui.texto(esgotado ? "Esgotado" : "", 12, esgotado ? Ui.TEXT : Ui.INK, true);
        selo.setPadding(Ui.dp(7), Ui.dp(1), Ui.dp(7), Ui.dp(1));
        selo.setBackground(Ui.fundo(esgotado ? Ui.BAD : Ui.ACCENT, 10, 0, 0));
        selo.setVisibility(esgotado ? View.VISIBLE : View.GONE);
        f.addView(selo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));
        if (!esgotado) selos.put(p.optString("id"), selo);
        if (esgotado) f.setAlpha(0.5f);
        else {
            f.setClickable(true);
            f.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (Dialogos.temOpcoes(p)) Dialogos.montar(m, p, new Dialogos.Montado() { public void com(JSONArray r, JSONArray a, int q) { adicionar(p.optString("id"), q, r, a); } });
                else adicionar(p.optString("id"), 1);
            } });
        }
        return f;
    }

    /** Quantidade ainda não enviada de cada produto, no selo amarelo do canto. */
    private void atualizarSelos() {
        Map<String, Integer> q = new HashMap<String, Integer>();
        if (c != null) {
            JSONArray it = c.optJSONArray("itens");
            for (int i = 0; it != null && i < it.length(); i++) {
                JSONObject x = it.optJSONObject(i);
                if ("pendente".equals(x.optString("status"))) {
                    Integer a = q.get(x.optString("produto_id"));
                    q.put(x.optString("produto_id"), (a == null ? 0 : a) + x.optInt("qtd"));
                }
            }
        }
        for (Map.Entry<String, TextView> e : selos.entrySet()) {
            Integer n = q.get(e.getKey());
            e.getValue().setText(n == null ? "" : String.valueOf(n));
            e.getValue().setVisibility(n == null ? View.GONE : View.VISIBLE);
        }
    }

    private void porCodigo() {
        String t = codigo.getText().toString().trim().toLowerCase().replace(" ", "");
        if (t.isEmpty()) return;
        String[] partes = t.split("[*x]");
        try {
            int cod = Integer.parseInt(partes[0]);
            int qtd = partes.length > 1 ? Integer.parseInt(partes[1]) : 1;
            JSONObject achado = null;
            for (int i = 0; i < m.cardapio.length(); i++) if (m.cardapio.optJSONObject(i).optInt("codigo") == cod) achado = m.cardapio.optJSONObject(i);
            if (achado == null) { m.aviso("Código " + cod + " não existe.", true); return; }
            if (achado.optBoolean("esgotado")) { m.aviso(achado.optString("nome") + " está esgotado.", true); return; }
            codigo.setText("");
            final String pid = achado.optString("id");
            if (Dialogos.temOpcoes(achado) && partes.length == 1) Dialogos.montar(m, achado, new Dialogos.Montado() { public void com(JSONArray r, JSONArray a, int q) { adicionar(pid, q, r, a); } });
            else adicionar(pid, Math.max(1, Math.min(50, qtd)));
        } catch (NumberFormatException e) {
            m.aviso("Use o código e, se quiser, a quantidade: 41 ou 41*3", true);
        }
    }

    // ------------------------------------------------------------ ações
    private void adicionar(String produtoId, int qtd) { adicionar(produtoId, qtd, null, null); }

    private void adicionar(String produtoId, int qtd, JSONArray retirar, JSONArray adicionais) {
        try {
            JSONObject it = new JSONObject();
            it.put("produto_id", produtoId);
            it.put("qtd", qtd);
            if (retirar != null && retirar.length() > 0) it.put("retirar", retirar);
            if (adicionais != null && adicionais.length() > 0) it.put("adicionais", adicionais);
            JSONObject corpo = new JSONObject();
            corpo.put("itens", new JSONArray().put(it));
            corpo.put("enviar", false);
            corpo.put("chave", Api.novaChave()); // se a internet falhar no meio, o servidor não lança duas vezes
            m.api.post("/comandas/" + id + "/itens", corpo, new Api.Resposta() {
                public void ok(Object r) { JSONObject o = Api.obj(r); aplicar(o.has("comanda") ? o.optJSONObject("comanda") : o); }
                public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
            });
        } catch (Exception e) { /* nada */ }
    }

    private JSONObject ultimoPendente() {
        JSONObject u = null;
        JSONArray it = c == null ? null : c.optJSONArray("itens");
        for (int i = 0; it != null && i < it.length(); i++) if ("pendente".equals(it.optJSONObject(i).optString("status"))) u = it.optJSONObject(i);
        return u;
    }

    private int pendentes() {
        int n = 0;
        JSONArray it = c == null ? null : c.optJSONArray("itens");
        for (int i = 0; it != null && i < it.length(); i++) if ("pendente".equals(it.optJSONObject(i).optString("status"))) n += it.optJSONObject(i).optInt("qtd");
        return n;
    }

    private void montarObs() {
        obsBox.removeAllViews();
        final JSONObject u = ultimoPendente();
        if (u == null) return;
        obsBox.addView(Ui.pequeno("Observação rápida para \"" + u.optString("nome") + "\"", Ui.MUTED));
        LinearLayout l = Ui.linha();
        for (final String o : OBS) {
            boolean on = o.equals(u.optString("obs"));
            TextView b = Ui.botaoPequeno(o, on ? Ui.PRIMARIO : Ui.NORMAL);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        JSONObject corpo = new JSONObject();
                        corpo.put("obs", o.equals(u.optString("obs")) ? "" : o);
                        m.api.post("/comandas/" + id + "/itens/" + u.optString("id") + "/obs", corpo, new Api.Resposta() {
                            public void ok(Object r) { aplicar(Api.obj(r)); }
                            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
                        });
                    } catch (Exception e) { /* nada */ }
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = Ui.dp(6);
            l.addView(b, p);
        }
        obsBox.addView(Ui.rolarLado(l), Ui.margem(6));
    }

    private void enviar() {
        if (ocupado || pendentes() == 0) return;
        ocupado = true;
        Ui.habilitar(barraEnviar, false);
        m.api.post("/comandas/" + id + "/enviar", null, new Api.Resposta() {
            public void ok(Object r) {
                ocupado = false;
                JSONObject o = Api.obj(r);
                m.aviso(o.optInt("enviados") + " item(ns) enviados. Você recebe um aviso quando ficarem prontos.", false);
                aplicar(o.optJSONObject("comanda"));
            }
            public void erro(Api.Erro e) { ocupado = false; m.aviso(e.getMessage(), true); montarPedido(); }
        });
    }

    private void pedirConta() {
        try {
            JSONObject corpo = new JSONObject();
            corpo.put("pedida", !c.optBoolean("conta_pedida"));
            m.api.post("/comandas/" + id + "/pedir-conta", corpo, new Api.Resposta() {
                public void ok(Object r) { atualizar(); }
                public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
            });
        } catch (Exception e) { /* nada */ }
    }

    void taxas(JSONObject dados, boolean baixa, String titulo) {
        String papel = m.api.usuario().optString("papel");
        if (baixa && !"Gerente".equals(papel) && !"Dono".equals(papel)) { Dialogos.autorizarTaxa(m, this, id, dados, titulo); return; }
        mandarTaxas(dados);
    }

    void mandarTaxas(JSONObject dados) {
        m.api.post("/comandas/" + id + "/taxas", dados, new Api.Resposta() {
            public void ok(Object r) { m.aviso("Conta atualizada.", false); aplicar(Api.obj(r)); }
            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
        });
    }

    // ------------------------------------------------------------ pedido e conta
    private void montarPedido() {
        pedidoBox.removeAllViews();
        if (c == null) return;
        pedidoBox.addView(Ui.texto("Pedido", 18, Ui.TEXT, true));
        JSONArray it = c.optJSONArray("itens");
        int visiveis = 0;
        for (int i = 0; it != null && i < it.length(); i++) {
            JSONObject x = it.optJSONObject(i);
            if ("recusado".equals(x.optString("status"))) continue;
            visiveis++;
            pedidoBox.addView(item(x), Ui.margem(6));
        }
        if (visiveis == 0) pedidoBox.addView(Ui.texto("Comanda vazia. Toque nos produtos para adicionar.", 14, Ui.MUTED, false), Ui.margem(6));

        JSONObject t = c.optJSONObject("totais");
        if (t == null) t = new JSONObject();
        View linha = new View(m);
        linha.setBackgroundColor(Ui.LINE);
        pedidoBox.addView(linha, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(1)));
        pedidoBox.addView(Ui.par("Itens", Ui.brl(t.optLong("subtotal")), Ui.MUTED, false), Ui.margem(6));
        final boolean servico = t.optBoolean("servico_cobrado", true);
        LinearLayout sv = Ui.par("Taxa de serviço " + t.optInt("servico_percent", 10) + "% (opcional)", servico ? Ui.brl(t.optLong("servico")) : "retirada", Ui.MUTED, false);
        TextView tirar = Ui.botaoPequeno(servico ? "Tirar" : "Cobrar", Ui.FANTASMA);
        tirar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { taxas(json("servico", !servico), servico, "Tirar a taxa de serviço"); }
        });
        sv.addView(tirar, 1);
        pedidoBox.addView(sv);
        if (t.optLong("couvert_por_pessoa") > 0) {
            final boolean couvert = t.optBoolean("couvert_cobrado");
            final int pessoas = c.optInt("pessoas", 1);
            LinearLayout cv = Ui.par("Couvert " + pessoas + " × " + Ui.brl(t.optLong("couvert_por_pessoa")), couvert ? Ui.brl(t.optLong("couvert")) : "retirado", Ui.MUTED, false);
            pedidoBox.addView(cv);
            LinearLayout b = Ui.linha();
            TextView menos = Ui.botaoPequeno("− pessoa", Ui.FANTASMA);
            menos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (pessoas > 1) taxas(json("pessoas", pessoas - 1), couvert, "Diminuir pessoas do couvert"); } });
            TextView mais = Ui.botaoPequeno("+ pessoa", Ui.FANTASMA);
            mais.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { taxas(json("pessoas", pessoas + 1), false, ""); } });
            TextView tc = Ui.botaoPequeno(couvert ? "Tirar couvert" : "Cobrar couvert", Ui.FANTASMA);
            tc.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { taxas(json("couvert", !couvert), couvert, "Tirar o couvert"); } });
            b.addView(menos); b.addView(Ui.espaco(6)); b.addView(mais); b.addView(Ui.espaco(6)); b.addView(tc);
            pedidoBox.addView(Ui.rolarLado(b), Ui.margem(4));
        }
        if (t.optLong("pago") > 0) pedidoBox.addView(Ui.par("Já pago", "−" + Ui.brl(t.optLong("pago")), Ui.OK_TEXT, false));
        pedidoBox.addView(Ui.par(t.optLong("pago") > 0 ? "Falta pagar" : "Total", Ui.brl(t.optLong("falta")), Ui.ACCENT, true), Ui.margem(4));

        final int n = pendentes();
        TextView env = Ui.botao("Enviar pedido" + (n > 0 ? " (" + n + ")" : ""), Ui.PRIMARIO);
        Ui.habilitar(env, n > 0 && !ocupado);
        env.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { enviar(); } });
        pedidoBox.addView(env, Ui.margem(10));

        LinearLayout l = Ui.linha();
        TextView conta = Ui.botao(c.optBoolean("conta_pedida") ? "Cancelar conta" : "Pedir a conta", Ui.NORMAL);
        conta.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pedirConta(); } });
        l.addView(conta, Ui.lpPeso(1));
        l.addView(Ui.espaco(8));
        TextView pre = Ui.botao("Pré-conta", Ui.NORMAL);
        pre.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.pos.imprimir(Dialogos.preConta(c)); } });
        l.addView(pre, Ui.lpPeso(1));
        pedidoBox.addView(l, Ui.margem(8));

        final long falta = t.optLong("falta");
        TextView cobrar = Ui.botao(falta > 0 ? "Cobrar " + Ui.brl(falta) : "Conta paga", Ui.SUCESSO);
        Ui.habilitar(cobrar, n == 0 && falta > 0);
        cobrar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Dialogos.cobrar(m, TelaComanda.this, c); } });
        pedidoBox.addView(cobrar, Ui.margem(8));
        if (n > 0 && falta > 0) pedidoBox.addView(Ui.pequeno("Envie os itens antes de cobrar.", Ui.MUTED));

        barraInfo.setText(n > 0 ? n + " item(ns) a enviar" : t.optLong("pago") > 0 ? "Falta pagar" : "Total");
        barraTotal.setText(Ui.brl(n > 0 || t.optLong("pago") == 0 ? t.optLong("total") : falta));
        Ui.habilitar(barraEnviar, n > 0 && !ocupado);
    }

    private static final String[][] STATUS = {
        {"pendente", "Pendente de envio"}, {"aguardando", "Tablet: aguardando confirmação"}, {"enviado", "Na fila"},
        {"preparo", "Em preparo"}, {"pronto", "Pronto · levar à mesa"}, {"entregue", "Entregue"}, {"cancelado", "Cancelado"},
    };

    private View item(final JSONObject x) {
        LinearLayout l = Ui.linha();
        l.setGravity(Gravity.TOP);
        LinearLayout tx = Ui.col();
        String st = x.optString("status");
        boolean cancelado = "cancelado".equals(st);
        TextView nome = Ui.texto(x.optInt("qtd") + "× " + x.optString("nome") + ("tablet".equals(x.optString("via")) ? " · tablet" : ""), 15, Ui.TEXT, false);
        if (cancelado) nome.setPaintFlags(nome.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        tx.addView(nome);
        if (!x.optString("obs").isEmpty()) tx.addView(Ui.pequeno(x.optString("obs"), Ui.ACCENT));
        String rotulo = st;
        for (String[] s : STATUS) if (s[0].equals(st)) rotulo = s[1];
        if ("enviado".equals(st)) rotulo = "bar".equals(x.optString("destino")) ? "Aguardando o bar" : "Na fila da cozinha";
        int cor = "pendente".equals(st) || "aguardando".equals(st) ? Ui.ACCENT : "pronto".equals(st) ? Ui.OK_TEXT : cancelado ? Ui.BAD_TEXT : Ui.MUTED;
        tx.addView(Ui.texto(rotulo, 12, cor, true));
        l.addView(tx, Ui.lpPeso(1));
        l.addView(Ui.texto(Ui.brl(x.optLong("preco_centavos") * x.optInt("qtd")), 14, Ui.TEXT, false));
        if (!cancelado && !"aguardando".equals(st)) {
            l.addView(Ui.espaco(6));
            TextView x2 = Ui.botaoPequeno("✕", Ui.FANTASMA);
            x2.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Dialogos.cancelarItem(m, TelaComanda.this, id, x); } });
            l.addView(x2);
        }
        if (cancelado) l.setAlpha(0.55f);
        return l;
    }

    void recarregar(JSONObject nova) { if (nova != null && nova.has("id")) aplicar(nova); else atualizar(); }

    private static JSONObject json(String k, Object v) {
        JSONObject o = new JSONObject();
        try { o.put(k, v); } catch (Exception e) { /* nada */ }
        return o;
    }
}
