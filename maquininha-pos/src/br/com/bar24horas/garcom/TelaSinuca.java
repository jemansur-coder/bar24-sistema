package br.com.bar24horas.garcom;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Sinuca por ficha na maquininha (mesmas regras do sistema: cada ficha é uma partida).
 * O garçom vê o saldo de cada mesa, libera a próxima partida e vende fichas na comanda.
 * Para cobrar na hora, as fichas vão para uma comanda só da sinuca e ele cobra nela, no fluxo normal da maquininha.
 * Estorno de ficha só no caixa, com o gerente.
 */
final class TelaSinuca implements MainActivity.Tela {
    private final MainActivity m;
    private final LinearLayout raiz;
    private final LinearLayout conteudo;
    private JSONObject jogos = new JSONObject();
    private JSONArray comandas = new JSONArray();
    private String assinatura = "";
    private int respostas = 0;

    TelaSinuca(MainActivity m) {
        this.m = m;
        raiz = Ui.col();
        LinearLayout topo = Ui.linha();
        topo.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(10));
        topo.setBackgroundColor(Ui.BG2);
        TextView voltar = Ui.botaoPequeno("‹ Comandas", Ui.NORMAL);
        voltar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { TelaSinuca.this.m.irComandas(); } });
        topo.addView(voltar);
        topo.addView(Ui.espaco(12));
        topo.addView(Ui.texto("Sinuca", 20, Ui.TEXT, true), Ui.lpPeso(1));
        raiz.addView(topo);
        ScrollView s = new ScrollView(m);
        conteudo = Ui.col();
        conteudo.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(24));
        s.addView(conteudo);
        raiz.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        conteudo.addView(Ui.texto("Carregando…", 15, Ui.MUTED, false));
        atualizar();
    }

    public View view() { return raiz; }
    public boolean voltar() { m.irComandas(); return true; }

    public void atualizar() {
        respostas = 0;
        m.api.get("/jogos", new Api.Resposta() {
            public void ok(Object r) { jogos = Api.obj(r); if (++respostas == 2) montar(); }
            public void erro(Api.Erro e) { if (++respostas == 2) montar(); }
        });
        m.api.get("/comandas", new Api.Resposta() {
            public void ok(Object r) { comandas = Api.lista(r); if (++respostas == 2) montar(); }
            public void erro(Api.Erro e) { if (++respostas == 2) montar(); }
        });
    }

    private long preco() { return jogos.optLong("preco_ficha_centavos", 200); }

    private void montar() {
        String nova = jogos.toString() + comandas.length();
        if (nova.equals(assinatura)) return;
        assinatura = nova;
        conteudo.removeAllViews();
        JSONArray mesas = jogos.optJSONArray("mesas");
        int n = 0;
        if (mesas != null) for (int i = 0; i < mesas.length(); i++) {
            JSONObject me = mesas.optJSONObject(i);
            if (!"sinuca".equals(me.optString("tipo"))) continue;
            conteudo.addView(cartao(me), Ui.margem(n++ == 0 ? 0 : 10));
        }
        if (n == 0) conteudo.addView(Ui.texto("O bar não tem mesa de sinuca cadastrada.", 15, Ui.MUTED, false));
        conteudo.addView(Ui.pequeno("Cada ficha vale uma partida (" + Ui.brl(preco()) + "). Estorno de ficha só no caixa, com o gerente.", Ui.MUTED), Ui.margem(14));

        // fila de espera
        JSONArray fila = jogos.optJSONArray("fila");
        if (fila != null && fila.length() > 0) {
            conteudo.addView(Ui.secao("Fila"));
            int k = 0;
            for (int i = 0; i < fila.length(); i++) {
                JSONObject f = fila.optJSONObject(i);
                if (!"sinuca".equals(f.optString("tipo"))) continue;
                boolean chamado = "chamado".equals(f.optString("status"));
                conteudo.addView(Ui.texto((++k) + "º " + f.optString("nome") + (chamado ? " · chamado para " + nomeMesa(f.optString("mesa_jogo_id")) : ""), 15, chamado ? Ui.OK_TEXT : Ui.TEXT, chamado));
            }
        }
    }

    private String nomeMesa(String id) {
        JSONArray mesas = jogos.optJSONArray("mesas");
        if (mesas != null) for (int i = 0; i < mesas.length(); i++) if (id.equals(mesas.optJSONObject(i).optString("id"))) return mesas.optJSONObject(i).optString("nome");
        return "";
    }

    private View cartao(final JSONObject me) {
        final JSONObject se = me.optJSONObject("sessao");
        final int saldo = se == null ? 0 : se.optInt("saldo");
        LinearLayout c = Ui.card(se == null ? Ui.LINE : saldo == 0 ? Ui.WARN : Ui.OK);
        LinearLayout t = Ui.linha();
        t.addView(Ui.texto(me.optString("nome"), 20, Ui.TEXT, true), Ui.lpPeso(1));
        t.addView(Ui.texto(se == null ? "LIVRE" : saldo == 0 ? "ÚLTIMA FICHA" : "EM JOGO", 13, se == null ? Ui.MUTED : saldo == 0 ? Ui.WARN : Ui.OK_TEXT, true));
        c.addView(t);
        if (se != null) {
            c.addView(Ui.texto("Ficha " + se.optInt("usadas") + "/" + se.optInt("fichas") + " · saldo " + saldo, 24, Ui.TEXT, true));
            String sub = (se.isNull("comanda_num") ? "Sem comanda vinculada" : "Comanda " + se.optString("comanda_num"))
                    + (se.isNull("partida_em") ? "" : " · partida há " + minutos(se.optLong("partida_em")));
            c.addView(Ui.pequeno(sub, Ui.MUTED));
            if (!se.isNull("jogador_fila")) c.addView(Ui.pequeno("Da fila: " + se.optString("jogador_fila"), Ui.MUTED));
        } else {
            c.addView(Ui.pequeno("Disponível", Ui.MUTED));
        }
        LinearLayout l = Ui.linha();
        if (se != null && saldo > 0) {
            TextView p = Ui.botao("Próxima partida", Ui.PRIMARIO);
            p.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Ui.habilitar(v, false);
                    m.api.post("/jogos/" + me.optString("id") + "/partida", null, new Api.Resposta() {
                        public void ok(Object r) { m.aviso(me.optString("nome") + ": partida " + (se.optInt("usadas") + 1) + " liberada. Restam " + (saldo - 1) + ".", false); assinatura = ""; atualizar(); }
                        public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); assinatura = ""; atualizar(); }
                    });
                }
            });
            l.addView(p, Ui.lpPeso(1));
            l.addView(Ui.espaco(8));
        }
        TextView vender = Ui.botao(se == null ? "Abrir com fichas" : "Vender fichas", se != null && saldo > 0 ? Ui.NORMAL : Ui.PRIMARIO);
        vender.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { vender(me, se); } });
        l.addView(vender, Ui.lpPeso(1));
        c.addView(l, Ui.margem(10));
        if (se != null && !se.isNull("comanda_id")) {
            TextView ver = Ui.botaoPequeno("Abrir a comanda " + se.optString("comanda_num"), Ui.FANTASMA);
            ver.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.irComanda(se.optString("comanda_id")); } });
            c.addView(ver, Ui.margem(6));
        }
        return c;
    }

    private static String minutos(long ms) {
        long min = Math.max(0, (System.currentTimeMillis() - ms) / 60000);
        return min < 60 ? min + " min" : (min / 60) + "h" + String.format(java.util.Locale.ROOT, "%02d", min % 60);
    }

    // ------------------------------------------------------------ vender fichas
    private void vender(final JSONObject me, final JSONObject se) {
        final String eu = m.api.usuario().optString("id");
        // opções: comanda já vinculada, minhas comandas, as outras, ou uma comanda nova só da sinuca
        final List<String> ids = new ArrayList<String>();
        List<String> nomes = new ArrayList<String>();
        String vinc = se == null || se.isNull("comanda_id") ? "" : se.optString("comanda_id");
        if (!vinc.isEmpty()) { ids.add(vinc); nomes.add("Comanda " + se.optString("comanda_num") + " (já vinculada)"); }
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < comandas.length(); i++) {
                JSONObject x = comandas.optJSONObject(i);
                boolean minha = eu.equals(x.optString("garcom_id"));
                if ((pass == 0) != minha || x.optString("id").equals(vinc)) continue;
                ids.add(x.optString("id"));
                nomes.add("Comanda " + x.optInt("numero") + " · " + (x.isNull("mesa_nome") ? "balcão" : x.optString("mesa_nome"))
                        + (x.isNull("rotulo") || x.optString("rotulo").isEmpty() ? "" : " · " + x.optString("rotulo")) + (minha ? "" : " · " + x.optString("garcom")));
            }
        }
        ids.add("");
        nomes.add("Nova comanda só da " + me.optString("nome") + " (para cobrar na hora)");

        LinearLayout b = Ui.col();
        b.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(8));
        b.addView(Ui.pequeno("Quantas fichas? (" + Ui.brl(preco()) + " cada · cada ficha é uma partida)", Ui.MUTED));
        final int[] qtd = {1};
        final TextView n = Ui.texto("1", 28, Ui.TEXT, true);
        n.setGravity(Gravity.CENTER);
        final TextView total = Ui.texto("Total " + Ui.brl(preco()), 17, Ui.ACCENT, true);
        LinearLayout pl = Ui.linha();
        TextView menos = Ui.botao("−", Ui.NORMAL);
        TextView mais = Ui.botao("+", Ui.NORMAL);
        final Runnable mostrarQtd = new Runnable() { public void run() { n.setText(String.valueOf(qtd[0])); total.setText("Total " + Ui.brl(preco() * qtd[0])); } };
        menos.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qtd[0] = Math.max(1, qtd[0] - 1); mostrarQtd.run(); } });
        mais.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qtd[0] = Math.min(50, qtd[0] + 1); mostrarQtd.run(); } });
        pl.addView(menos);
        pl.addView(n, Ui.lp(Ui.dp(70), Ui.dp(48)));
        pl.addView(mais);
        b.addView(pl, Ui.margem(6));
        LinearLayout atalhos = Ui.linha();
        int[] rapidos = {1, 2, 3, 5, 10};
        for (final int q : rapidos) {
            TextView ch = Ui.botaoPequeno(String.valueOf(q), Ui.NORMAL);
            ch.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { qtd[0] = q; mostrarQtd.run(); } });
            atalhos.addView(ch);
            atalhos.addView(Ui.espaco(6));
        }
        b.addView(atalhos, Ui.margem(8));
        b.addView(Ui.pequeno("Lançar na", Ui.MUTED), Ui.margem(14));
        final Spinner onde = new Spinner(m);
        ArrayAdapter<String> a = new ArrayAdapter<String>(m, android.R.layout.simple_spinner_item, nomes);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        onde.setAdapter(a);
        b.addView(onde);
        b.addView(total, Ui.margem(14));
        ScrollView rolar = new ScrollView(m);
        rolar.addView(b);
        final AlertDialog d = new AlertDialog.Builder(m, Dialogos.TEMA).setTitle((se == null ? "Abrir " : "Fichas · ") + me.optString("nome")).setView(rolar).setNegativeButton("Cancelar", null).create();
        TextView ok = Ui.botao("Lançar fichas", Ui.PRIMARIO);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(final View v) {
                Ui.habilitar(v, false);
                final String cid = ids.get(onde.getSelectedItemPosition());
                if (!cid.isEmpty()) { lancar(me, se, qtd[0], cid, false, d); return; }
                // comanda nova só da sinuca: sem 10% (como ficha paga na hora) e só aceita fichas
                m.api.post("/jogos/" + me.optString("id") + "/comanda", null, new Api.Resposta() {
                    public void ok(Object o) { lancar(me, se, qtd[0], Api.obj(o).optString("id"), true, d); }
                    public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); d.dismiss(); }
                });
            }
        });
        b.addView(ok, Ui.margem(16));
        d.show();
    }

    private void lancar(final JSONObject me, JSONObject se, final int qtd, final String comandaId, final boolean nova, final AlertDialog d) {
        try {
            JSONObject corpo = new JSONObject();
            String caminho;
            if (se == null) {
                caminho = "/jogos/" + me.optString("id") + "/iniciar";
                corpo.put("jogo", "ficha");
                corpo.put("jogadores", qtd);
                corpo.put("comanda_id", comandaId);
            } else {
                caminho = "/jogos/" + me.optString("id") + "/fichas";
                corpo.put("qtd", qtd);
                corpo.put("comanda_id", comandaId);
                // mesa sem saldo: a primeira ficha nova já libera a partida
                corpo.put("iniciar", se.optInt("saldo") == 0);
            }
            m.api.post(caminho, corpo, new Api.Resposta() {
                public void ok(Object r) {
                    d.dismiss();
                    assinatura = "";
                    atualizar();
                    if (!nova) { m.aviso(qtd + " ficha(s) lançada(s) na " + me.optString("nome") + ".", false); return; }
                    new AlertDialog.Builder(m, Dialogos.TEMA).setTitle(qtd + " ficha(s) · " + me.optString("nome"))
                            .setMessage("As fichas estão numa comanda só da sinuca. Cobrar agora?")
                            .setPositiveButton("Cobrar agora", new android.content.DialogInterface.OnClickListener() {
                                public void onClick(android.content.DialogInterface x, int i) { m.irComanda(comandaId); }
                            })
                            .setNegativeButton("Depois", null).show();
                }
                public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); d.dismiss(); assinatura = ""; atualizar(); }
            });
        } catch (Exception e) { d.dismiss(); }
    }
}
