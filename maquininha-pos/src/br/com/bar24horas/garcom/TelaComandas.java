package br.com.bar24horas.garcom;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/** Tela inicial do garçom (protótipo: "Comandas"). */
final class TelaComandas implements MainActivity.Tela {
    private final MainActivity m;
    private final LinearLayout raiz;
    private final LinearLayout conteudo;
    private final TextView online;
    private JSONArray comandas = new JSONArray(), tablet = new JSONArray(), chamados = new JSONArray(), prontos = new JSONArray(), emPreparo = new JSONArray(), daMesa = new JSONArray();
    private final java.util.HashSet<String> cientes = new java.util.HashSet<String>();
    private int mesasSinuca = 0; // sem mesa de sinuca cadastrada, o botão não aparece
    private JSONArray jogos = new JSONArray();
    private long comigo = 0; // dinheiro com o garçom (a entregar ao caixa) // mesas de jogo (alertas de tempo e de última ficha)
    private long difRelogio = 0; // relógio do servidor − relógio da maquininha
    private int avisoMin = 5;
    private String assinatura = "";
    private final Set<String> vistos = new HashSet<String>();
    private boolean primeira = true;
    private int respostas = 0;

    TelaComandas(MainActivity m) {
        this.m = m;
        raiz = Ui.col();
        LinearLayout topo = Ui.linha();
        topo.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(10));
        topo.setBackgroundColor(Ui.BG2);
        LinearLayout nomes = Ui.col();
        JSONObject u = m.api.usuario();
        LinearLayout tl = Ui.linha();
        tl.addView(Ui.texto("Garçom", 20, Ui.TEXT, true));
        online = Ui.texto(" ●", 14, Ui.OK, true);
        tl.addView(online);
        nomes.addView(tl);
        nomes.addView(Ui.pequeno(u.optString("nome") + " · " + m.prefs.getString("nome_aparelho", ""), Ui.MUTED));
        topo.addView(nomes, Ui.lpPeso(1));
        if (Config.TESTE) {
            TextView cfg = Ui.botaoPequeno("⚙", Ui.FANTASMA);
            cfg.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { TelaComandas.this.m.configuracoesTeste(); } });
            topo.addView(cfg);
            topo.addView(Ui.espaco(6));
        }
        topo.addView(m.botaoFaleConosco());
        topo.addView(Ui.espaco(6));
        TextView sair = Ui.botaoPequeno("Sair", Ui.NORMAL);
        sair.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { TelaComandas.this.m.sair(); } });
        topo.addView(sair);
        raiz.addView(topo);

        ScrollView s = new ScrollView(m);
        conteudo = Ui.col();
        conteudo.setPadding(Ui.dp(12), Ui.dp(4), Ui.dp(12), Ui.dp(24));
        s.addView(conteudo);
        raiz.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        conteudo.addView(Ui.texto("Carregando…", 15, Ui.MUTED, false));
        atualizar();
    }

    public View view() { return raiz; }
    public boolean voltar() { return false; }

    public void atualizar() {
        respostas = 0;
        buscar("/comandas", 0);
        buscar("/pedidos-tablet", 1);
        buscar("/chamados", 2);
        buscar("/prontos", 3);
        buscar("/em-preparo", 4);
        buscar("/pedidos-da-mesa", 5);
        // dinheiro recebido por este garçom e ainda não entregue ao caixa
        m.api.get("/caixa/meu-dinheiro", new Api.Resposta() {
            public void ok(Object r) { comigo = Api.obj(r).optLong("valor_centavos"); if (++respostas == 8) montar(); }
            public void erro(Api.Erro e) { if (++respostas == 8) montar(); }
        });
        m.api.get("/jogos", new Api.Resposta() {
            public void ok(Object r) {
                JSONObject o = Api.obj(r);
                JSONArray ms = o.optJSONArray("mesas");
                jogos = ms == null ? new JSONArray() : ms;
                if (o.has("agora")) difRelogio = o.optLong("agora") - System.currentTimeMillis();
                avisoMin = o.optInt("aviso_min", 5);
                int n = 0;
                if (ms != null) for (int i = 0; i < ms.length(); i++) if ("sinuca".equals(ms.optJSONObject(i).optString("tipo"))) n++;
                mesasSinuca = n;
                if (++respostas == 8) montar();
            }
            public void erro(Api.Erro e) { if (++respostas == 8) montar(); }
        });
    }

    private void buscar(String caminho, final int qual) {
        m.api.get(caminho, new Api.Resposta() {
            public void ok(Object r) {
                JSONArray a = Api.lista(r);
                if (qual == 0) comandas = a; else if (qual == 1) tablet = a; else if (qual == 2) chamados = a; else if (qual == 3) prontos = a; else if (qual == 4) emPreparo = a; else daMesa = a;
                online.setTextColor(Ui.OK);
                if (++respostas == 8) montar();
            }
            public void erro(Api.Erro e) {
                online.setTextColor(Ui.BAD);
                if (++respostas == 8) montar();
            }
        });
    }

    /** Remonta só quando algo mudou (a tela não "pisca" a cada 5 segundos). */
    private void montar() {
        String nova = comigo + comandas.toString() + tablet + chamados + prontos + emPreparo + daMesa + cientes + m.pos.pendencias() + m.pos.emAndamento() + mesasSinuca + resumoJogos();
        // mesa de jogo com tempo esgotado: continua tocando a cada atualização até alguém silenciar
        if (nova.equals(assinatura)) { if (resumoJogos().contains("esgotado")) m.bip(3); return; }
        assinatura = nova;
        avisarNovidades();
        conteudo.removeAllViews();
        String eu = m.api.usuario().optString("id");

        // pagamentos que a maquininha aprovou e o sistema ainda não registrou: primeiro de tudo
        JSONObject andamento = m.pos.emAndamento();
        if (andamento != null && "aprovado".equals(andamento.optString("fase"))) {
            conteudo.addView(Ui.faixa("Pagamento de " + Ui.brl(andamento.optLong("valor_centavos")) + " da comanda " + andamento.optInt("numero")
                    + " aprovado na maquininha, registrando no sistema…", Ui.ACCENT), Ui.margem(10));
        }
        JSONArray pend = m.pos.pendencias();
        for (int i = 0; i < pend.length(); i++) conteudo.addView(pendencia(pend.optJSONObject(i), i), Ui.margem(10));

        if (tablet.length() > 0) {
            LinearLayout c = Ui.card(Ui.ACCENT);
            c.setBackground(Ui.fundo(Ui.ACCENT_SOFT, 18, 1, Ui.ACCENT));
            c.addView(Ui.texto("Pedidos do tablet para confirmar (" + tablet.length() + ")", 17, Ui.TEXT, true));
            for (int i = 0; i < tablet.length(); i++) c.addView(pedidoTablet(tablet.optJSONObject(i)), Ui.margem(8));
            conteudo.addView(c, Ui.margem(10));
        }
        // conta emitida pelo caixa: levar à mesa
        boolean temConta = false;
        for (int i = 0; i < comandas.length(); i++) {
            final JSONObject cm = comandas.optJSONObject(i);
            if (cm.isNull("conta_emitida_em") || !cm.isNull("conta_entregue_em")) continue;
            // só as minhas (ou de mesa sem garçom); caixa e gerência veem todas
            if (!cm.isNull("garcom_id") && !eu.equals(cm.optString("garcom_id")) && "Garçom".equals(m.api.usuario().optString("papel"))) continue;
            if (!temConta) { conteudo.addView(Ui.secao("Levar a conta")); temConta = true; }
            LinearLayout l = Ui.linha();
            l.addView(Ui.texto((cm.isNull("mesa_nome") ? "" : cm.optString("mesa_nome") + " · ") + "Comanda " + cm.optString("numero")
                    + " · conta impressa no caixa", 15, Ui.TEXT, false), Ui.lpPeso(1));
            TextView ent = Ui.botaoPequeno("Entreguei", Ui.SUCESSO);
            ent.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        JSONObject corpo = new JSONObject();
                        corpo.put("acao", "entregue");
                        m.api.post("/comandas/" + cm.optString("id") + "/conta", corpo, new Api.Resposta() {
                            public void ok(Object r) { atualizar(); }
                            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
                        });
                    } catch (Exception e) { /* nada */ }
                }
            });
            l.addView(ent);
            conteudo.addView(l, Ui.margem(6));
        }
        if (chamados.length() > 0) {
            LinearLayout c = Ui.card(Ui.WARN);
            c.addView(Ui.texto("Mesas chamando", 17, Ui.TEXT, true));
            for (int i = 0; i < chamados.length(); i++) c.addView(chamado(chamados.optJSONObject(i)), Ui.margem(6));
            conteudo.addView(c, Ui.margem(10));
        }
        if (prontos.length() > 0) {
            LinearLayout c = Ui.card(Ui.OK);
            c.setBackground(Ui.fundo(Ui.OK_SOFT, 18, 1, Ui.OK));
            c.addView(Ui.texto("Prontos para levar (" + prontos.length() + ")", 17, Ui.TEXT, true));
            for (int i = 0; i < prontos.length(); i++) c.addView(pronto(prontos.optJSONObject(i)), Ui.margem(8));
            conteudo.addView(c, Ui.margem(10));
        }

        // 04/12: o cliente pediu pelo tablet (já foi direto para a cozinha/bar): resumo para o garçom
        boolean temMesa = false;
        for (int i = 0; i < daMesa.length(); i++) {
            final JSONObject g = daMesa.optJSONObject(i);
            if (cientes.contains(g.optString("envio_id"))) continue;
            if (!temMesa) { conteudo.addView(Ui.secao("Pedidos feitos pelo tablet")); temMesa = true; }
            LinearLayout c = Ui.card(Ui.ACCENT);
            c.setBackground(Ui.fundo(Ui.ACCENT_SOFT, 18, 1, Ui.ACCENT));
            c.addView(Ui.texto((g.isNull("mesa_nome") ? "Comanda " + g.optString("numero") : g.optString("mesa_nome") + " · comanda " + g.optString("numero")) + " · " + Ui.brl(g.optLong("total_centavos")), 16, Ui.TEXT, true));
            String coz = itensDe(g, true), bar = itensDe(g, false);
            if (coz.length() > 0) c.addView(Ui.texto("Cozinha: " + coz, 15, Ui.TEXT, false), Ui.margem(4));
            if (bar.length() > 0) c.addView(Ui.texto("Bar: " + bar, 15, Ui.TEXT, false), Ui.margem(4));
            c.addView(Ui.pequeno("Já foi direto para " + (coz.length() > 0 && bar.length() > 0 ? "a cozinha e o bar" : coz.length() > 0 ? "a cozinha" : "o bar") + ".", Ui.MUTED));
            TextView ok = Ui.botaoPequeno("Ciente", Ui.PRIMARIO);
            ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { cientes.add(g.optString("envio_id")); assinatura = ""; montar(); } });
            c.addView(ok, Ui.margem(8));
            conteudo.addView(c, Ui.margem(8));
        }

        // 04/12: a cozinha começou a preparar (com a previsão de ficar pronto)
        if (emPreparo.length() > 0) {
            LinearLayout c = Ui.card(Ui.ACCENT);
            c.addView(Ui.texto("Em preparo na cozinha (" + emPreparo.length() + ")", 17, Ui.TEXT, true));
            long agora = System.currentTimeMillis() + difRelogio;
            for (int i = 0; i < emPreparo.length(); i++) {
                JSONObject g = emPreparo.optJSONObject(i);
                long falta = Math.round((g.optLong("previsto_ms") - agora) / 60000.0);
                c.addView(Ui.texto((g.isNull("mesa_nome") ? "Comanda " + g.optString("numero") : g.optString("mesa_nome")) + " · " + itensTexto(g), 15, Ui.TEXT, false), Ui.margem(6));
                c.addView(Ui.pequeno(falta > 0 ? "Pronto em ~" + falta + " min (média " + g.optInt("previsto_min") + " min)" : "Deve ficar pronto a qualquer momento", Ui.MUTED));
            }
            conteudo.addView(c, Ui.margem(10));
        }

        TextView abrir = Ui.botao("+ Abrir comanda / mesa", Ui.PRIMARIO);
        abrir.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Dialogos.novaComanda(m, comandas); } });
        conteudo.addView(abrir, Ui.margem(12));
        alertasJogos();
        if (comigo > 0) {
            LinearLayout cd = Ui.card(Ui.ACCENT);
            cd.addView(Ui.texto("Dinheiro com você: " + Ui.brl(comigo), 17, Ui.ACCENT, true));
            cd.addView(Ui.pequeno("Recebido em dinheiro nas mesas. Entregue ao caixa: ele confirma em Turno e caixa.", Ui.TEXT));
            conteudo.addView(cd, Ui.margem(10));
        }
        if (mesasSinuca > 0) {
            TextView sinuca = Ui.botao("Sinuca · fichas e partidas", Ui.NORMAL);
            sinuca.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.irSinuca(); } });
            conteudo.addView(sinuca, Ui.margem(8));
        }

        JSONArray minhas = new JSONArray(), outras = new JSONArray();
        for (int i = 0; i < comandas.length(); i++) {
            JSONObject x = comandas.optJSONObject(i);
            if (eu.equals(x.optString("garcom_id"))) minhas.put(x); else outras.put(x);
        }
        grade("Minhas comandas", minhas, eu);
        grade("Outras comandas", outras, eu);
        primeira = false;
    }

    private void avisarNovidades() {
        boolean novo = false;
        for (int i = 0; i < prontos.length(); i++) {
            JSONObject g = prontos.optJSONObject(i);
            if (vistos.add("p" + g.optString("envio_id") + g.optString("destino"))) novo = true;
        }
        for (int i = 0; i < tablet.length(); i++) if (vistos.add("t" + tablet.optJSONObject(i).optString("envio_id"))) novo = true;
        for (int i = 0; i < chamados.length(); i++) if (vistos.add("c" + chamados.optJSONObject(i).optString("id"))) novo = true;
        for (int i = 0; i < daMesa.length(); i++) {
            JSONObject g = daMesa.optJSONObject(i);
            if (vistos.add("m" + g.optString("envio_id")) && !primeira) {
                novo = true;
                m.aviso((g.isNull("mesa_nome") ? "Comanda " + g.optString("numero") : g.optString("mesa_nome")) + " pediu pelo tablet: " + itensTexto(g), false);
            }
        }
        for (int i = 0; i < emPreparo.length(); i++) {
            JSONObject g = emPreparo.optJSONObject(i);
            if (vistos.add("e" + g.optString("envio_id")) && !primeira) {
                novo = true;
                m.aviso((g.isNull("mesa_nome") ? "Comanda " + g.optString("numero") : g.optString("mesa_nome")) + ": pedido em preparo. Pronto em ~" + g.optInt("previsto_min") + " min.", false);
            }
        }
        if (novo && !primeira) m.bip(2);
        // jogos: tempo esgotado toca até alguém silenciar; tempo acabando / última ficha toca uma vez
        long agora = System.currentTimeMillis() + difRelogio;
        boolean esgotado = false, aviso = false;
        for (int i = 0; i < jogos.length(); i++) {
            JSONObject mj = jogos.optJSONObject(i);
            String st = estadoJogo(mj, agora);
            if ("esgotado".equals(st)) esgotado = true;
            else if ("acabando".equals(st) && vistos.add("j" + mj.optString("id") + chaveJogo(mj))) aviso = true;
        }
        if (esgotado) m.bip(3); else if (aviso && !primeira) m.bip(1);
    }

    private static String itensDe(JSONObject g, boolean cozinha) {
        StringBuilder b = new StringBuilder();
        JSONArray it = g.optJSONArray("itens");
        for (int k = 0; it != null && k < it.length(); k++) {
            JSONObject x = it.optJSONObject(k);
            if ("cozinha".equals(x.optString("destino")) != cozinha) continue;
            if (b.length() > 0) b.append(", ");
            b.append(x.optInt("qtd")).append("× ").append(x.optString("nome"));
            if (x.optString("obs").length() > 0) b.append(" (").append(x.optString("obs")).append(")");
        }
        return b.toString();
    }

    private static String itensTexto(JSONObject g) {
        StringBuilder b = new StringBuilder();
        JSONArray it = g.optJSONArray("itens");
        for (int k = 0; it != null && k < it.length(); k++) { if (k > 0) b.append(", "); b.append(it.optJSONObject(k).optInt("qtd")).append("× ").append(it.optJSONObject(k).optString("nome")); }
        return b.toString();
    }

    private static String chaveJogo(JSONObject mj) {
        JSONObject se = mj.optJSONObject("sessao");
        if (se == null) return "";
        return "ficha".equals(se.optString("jogo")) ? "f" + se.optInt("fichas") : "t" + se.optLong("fim");
    }

    /** livre, jogo, acabando (poucos minutos / última ficha) ou esgotado (cartas sem tempo, ainda não silenciado). */
    private String estadoJogo(JSONObject mj, long agora) {
        JSONObject se = mj.optJSONObject("sessao");
        if (se == null) return "livre";
        if ("ficha".equals(se.optString("jogo"))) return se.optInt("saldo") > 0 ? "jogo" : "acabando";
        long resta = se.optLong("fim") - agora;
        if (resta <= 0) return se.optBoolean("visto") ? "jogo" : "esgotado";
        return resta <= avisoMin * 60000L ? "acabando" : "jogo";
    }

    private String resumoJogos() {
        long agora = System.currentTimeMillis() + difRelogio;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < jogos.length(); i++) {
            JSONObject mj = jogos.optJSONObject(i);
            String st = estadoJogo(mj, agora);
            b.append(st);
            JSONObject se = mj.optJSONObject("sessao");
            if ("acabando".equals(st) && se != null && !"ficha".equals(se.optString("jogo"))) b.append((se.optLong("fim") - agora) / 60000);
        }
        return b.toString();
    }

    private void alertasJogos() {
        long agora = System.currentTimeMillis() + difRelogio;
        for (int i = 0; i < jogos.length(); i++) {
            final JSONObject mj = jogos.optJSONObject(i);
            String st = estadoJogo(mj, agora);
            if (!"esgotado".equals(st) && !"acabando".equals(st)) continue;
            final JSONObject se = mj.optJSONObject("sessao");
            final boolean ficha = "ficha".equals(se.optString("jogo"));
            boolean esg = "esgotado".equals(st);
            LinearLayout c = Ui.card(esg ? Ui.BAD : Ui.ACCENT);
            c.setBackground(Ui.fundo(esg ? Ui.BAD_SOFT : Ui.ACCENT_SOFT, 18, 2, esg ? Ui.BAD : Ui.ACCENT));
            String titulo = esg ? mj.optString("nome").toUpperCase() + " — TEMPO ESGOTADO"
                    : ficha ? mj.optString("nome") + " — jogando a última ficha"
                    : mj.optString("nome") + " — faltam " + Math.max(1, (se.optLong("fim") - agora + 59999) / 60000) + " min";
            c.addView(Ui.texto(titulo, 17, esg ? Ui.BAD_TEXT : Ui.ACCENT, true));
            c.addView(Ui.pequeno(esg ? "Avise a mesa: renovar o tempo ou encerrar (no caixa)."
                    : ficha ? "Ofereça mais fichas antes da próxima partida." : "Ofereça mais tempo antes de acabar.", Ui.TEXT));
            LinearLayout l = Ui.linha();
            if (ficha) {
                TextView vender = Ui.botaoPequeno("Vender fichas", Ui.PRIMARIO);
                vender.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.irSinuca(); } });
                l.addView(vender);
            }
            if (esg) {
                TextView sil = Ui.botaoPequeno("Silenciar", Ui.NORMAL);
                sil.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Ui.habilitar(v, false);
                        m.api.post("/jogos/" + mj.optString("id") + "/silenciar", null, new Api.Resposta() {
                            public void ok(Object r) { atualizar(); }
                            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
                        });
                    }
                });
                l.addView(sil);
            }
            if (l.getChildCount() > 0) c.addView(l, Ui.margem(8));
            conteudo.addView(c, Ui.margem(10));
        }
    }

    private void grade(String titulo, JSONArray lista, String eu) {
        conteudo.addView(Ui.secao(titulo));
        if (lista.length() == 0) {
            TextView v = Ui.texto("Nenhuma", 15, Ui.MUTED, false);
            v.setGravity(Gravity.CENTER);
            v.setPadding(0, Ui.dp(18), 0, Ui.dp(18));
            v.setBackground(Ui.fundo(0x00000000, 16, 1, Ui.LINE2));
            conteudo.addView(v);
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < lista.length(); i++) {
            if (i % 2 == 0) { row = Ui.linha(); row.setGravity(Gravity.TOP); conteudo.addView(row, Ui.margem(i == 0 ? 0 : 8)); }
            LinearLayout.LayoutParams p = Ui.lpPeso(1);
            if (i % 2 == 0) p.rightMargin = Ui.dp(4); else p.leftMargin = Ui.dp(4);
            row.addView(cartao(lista.optJSONObject(i), eu), p);
        }
        if (lista.length() % 2 == 1) row.addView(new View(m), Ui.lpPeso(1));
    }

    private View cartao(final JSONObject x, String eu) {
        int borda = x.optBoolean("tablet_aguardando") ? Ui.ACCENT : x.optBoolean("tem_pronto") ? Ui.OK : x.optBoolean("conta_pedida") ? Ui.WARN : Ui.LINE;
        LinearLayout c = Ui.card(borda);
        c.addView(Ui.texto(String.valueOf(x.optInt("numero")), 24, Ui.TEXT, true));
        String sub = (x.isNull("mesa_nome") ? "Balcão" : x.optString("mesa_nome"))
                + (x.isNull("rotulo") || x.optString("rotulo").isEmpty() ? "" : " · " + x.optString("rotulo"))
                + " · " + Ui.desde(x.optString("aberta_em"))
                + (eu.equals(x.optString("garcom_id")) ? "" : " · " + x.optString("garcom"));
        TextView s = Ui.pequeno(sub, Ui.MUTED);
        Ui.limitar(s, 2);
        c.addView(s);
        c.addView(Ui.texto(Ui.brl(x.optLong("total")), 16, Ui.TEXT, true));
        if (x.optBoolean("tablet_aguardando")) c.addView(Ui.texto("Pedido do tablet para confirmar", 13, Ui.ACCENT, true));
        if (x.optBoolean("pronto_cozinha")) c.addView(Ui.texto("Prato pronto na cozinha", 13, Ui.OK_TEXT, true));
        if (x.optBoolean("pronto_bar")) c.addView(Ui.texto("Bebida pronta no bar", 13, Ui.OK_TEXT, true));
        if (x.optBoolean("conta_pedida")) c.addView(Ui.texto("Pediu a conta", 13, Ui.WARN, true));
        c.setClickable(true);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.irComanda(x.optString("id")); } });
        return c;
    }

    private View pedidoTablet(final JSONObject p) {
        LinearLayout c = Ui.card(Ui.LINE);
        c.addView(Ui.texto(p.optString("mesa_nome") + " · Comanda " + p.optInt("numero"), 17, Ui.TEXT, true));
        c.addView(Ui.texto(itens(p.optJSONArray("itens")), 15, Ui.TEXT, false));
        c.addView(Ui.texto(Ui.brl(p.optLong("valor")) + " · há " + Ui.desde(p.optString("criado_em")), 14, Ui.MUTED, false));
        LinearLayout l = Ui.linha();
        TextView ok = Ui.botao("Confirmar e enviar", Ui.SUCESSO);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Ui.habilitar(v, false);
                m.api.post("/pedidos-tablet/" + p.optString("envio_id") + "/confirmar", null, new Api.Resposta() {
                    public void ok(Object r) { m.aviso("Pedido da " + p.optString("mesa_nome") + " confirmado e enviado.", false); atualizar(); }
                    public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); atualizar(); }
                });
            }
        });
        l.addView(ok, Ui.lpPeso(2));
        l.addView(Ui.espaco(8));
        TextView nao = Ui.botao("Recusar", Ui.NORMAL);
        nao.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Dialogos.recusarTablet(m, p, TelaComandas.this); } });
        l.addView(nao, Ui.lpPeso(1));
        c.addView(l, Ui.margem(8));
        return c;
    }

    private String comandaDaMesa(String mesaId) {
        for (int i = 0; i < comandas.length(); i++) if (mesaId.equals(comandas.optJSONObject(i).optString("mesa_id"))) return comandas.optJSONObject(i).optString("id");
        return null;
    }

    private View chamado(final JSONObject ch) {
        LinearLayout l = Ui.linha();
        final String mesaId = ch.optString("mesa_id");
        final boolean semComanda = !mesaId.isEmpty() && comandaDaMesa(mesaId) == null;
        TextView t = Ui.texto(ch.optString("mesa_nome") + " · " + ("conta".equals(ch.optString("motivo")) ? "pediu a conta"
                : semComanda ? "quer começar: abra a comanda" : "chamou o garçom")
                + " · há " + Ui.desde(ch.optString("criado_em")), 15, semComanda ? Ui.ACCENT : Ui.TEXT, semComanda);
        l.addView(t, Ui.lpPeso(1));
        if (semComanda) {
            // o tablet da mesa só pede com comanda aberta pelo garçom
            TextView abrir = Ui.botaoPequeno("Abrir comanda", Ui.PRIMARIO);
            abrir.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Ui.habilitar(v, false);
                    try {
                        JSONObject corpo = new JSONObject();
                        corpo.put("mesa_id", mesaId);
                        m.api.post("/comandas", corpo, new Api.Resposta() {
                            public void ok(final Object r) {
                                m.api.post("/chamados/" + ch.optString("id") + "/atender", null, new Api.Resposta() {
                                    public void ok(Object x) { m.irComanda(Api.obj(r).optString("id")); }
                                    public void erro(Api.Erro e) { m.irComanda(Api.obj(r).optString("id")); }
                                });
                            }
                            public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); atualizar(); }
                        });
                    } catch (Exception e) { /* nada */ }
                }
            });
            l.addView(abrir);
            l.addView(Ui.espaco(6));
        }
        TextView b = Ui.botaoPequeno("Fui atender", Ui.NORMAL);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                m.api.post("/chamados/" + ch.optString("id") + "/atender", null, new Api.Resposta() {
                    public void ok(Object r) { atualizar(); }
                    public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); }
                });
            }
        });
        l.addView(b);
        return l;
    }

    private View pronto(final JSONObject g) {
        LinearLayout c = Ui.card(Ui.LINE);
        boolean cozinha = "cozinha".equals(g.optString("destino"));
        LinearLayout t = Ui.linha();
        t.addView(Ui.texto(cozinha ? "Buscar na cozinha" : "Buscar no balcão do bar", 15, Ui.OK_TEXT, true), Ui.lpPeso(1));
        t.addView(Ui.pequeno("há " + Ui.desde(g.optString("pronto_em")), Ui.MUTED));
        c.addView(t);
        c.addView(Ui.texto((g.isNull("mesa_nome") ? "" : g.optString("mesa_nome") + " · ") + "Comanda " + g.optInt("numero"), 17, Ui.TEXT, true));
        c.addView(Ui.texto(itens(g.optJSONArray("itens")), 15, Ui.TEXT, false));
        LinearLayout l = Ui.linha();
        TextView ok = Ui.botaoPequeno("Entregue na mesa", Ui.SUCESSO);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Ui.habilitar(v, false);
                m.api.post("/fila/" + g.optString("destino") + "/" + g.optString("envio_id") + "/entregue", null, new Api.Resposta() {
                    public void ok(Object r) { atualizar(); }
                    public void erro(Api.Erro e) { m.aviso(e.getMessage(), true); atualizar(); }
                });
            }
        });
        l.addView(ok);
        l.addView(Ui.espaco(8));
        TextView abrir = Ui.botaoPequeno("Abrir comanda", Ui.FANTASMA);
        abrir.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.irComanda(g.optString("comanda_id")); } });
        l.addView(abrir);
        c.addView(l, Ui.margem(8));
        return c;
    }

    private View pendencia(final JSONObject p, final int i) {
        LinearLayout c = Ui.card(Ui.BAD);
        c.setBackground(Ui.fundo(Ui.BAD_SOFT, 18, 1, Ui.BAD));
        c.addView(Ui.texto("Cobrado na maquininha e NÃO registrado", 16, Ui.BAD_TEXT, true));
        c.addView(Ui.texto("Comanda " + p.optInt("numero") + " · " + Ui.brl(p.optLong("valor_centavos")) + " · NSU " + p.optString("nsu"), 15, Ui.TEXT, false));
        c.addView(Ui.pequeno("O sistema recusou: " + p.optString("erro") + ". Chame o gerente.", Ui.MUTED));
        LinearLayout l = Ui.linha();
        TextView de_novo = Ui.botaoPequeno("Tentar de novo", Ui.NORMAL);
        de_novo.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.pos.tentarPendencia(i); atualizar(); } });
        l.addView(de_novo);
        String papel = m.api.usuario().optString("papel");
        if ("Gerente".equals(papel) || "Dono".equals(papel)) {
            l.addView(Ui.espaco(8));
            TextView resolvido = Ui.botaoPequeno("Já resolvi", Ui.FANTASMA);
            resolvido.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.pos.dispensarPendencia(i); assinatura = ""; atualizar(); } });
            l.addView(resolvido);
        }
        c.addView(l, Ui.margem(8));
        return c;
    }

    static String itens(JSONArray a) {
        if (a == null) return "";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject it = a.optJSONObject(i);
            if (s.length() > 0) s.append(", ");
            s.append(it.optInt("qtd")).append("× ").append(it.optString("nome"));
            if (!it.optString("obs").isEmpty()) s.append(" (").append(it.optString("obs")).append(")");
        }
        return s.toString();
    }
}
