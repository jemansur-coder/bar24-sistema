package br.com.bar24horas.pos;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

/**
 * App nativo do garçom (Bar 24 Horas) para a maquininha GetNet.
 * Telas: Configuração, Entrar (PIN), Comandas, Nova comanda, Comanda, Cardápio, Cobrar, Fale Conosco.
 * Tudo é lido e gravado no servidor do sistema, então caixa, cozinha e tablets veem na hora.
 */
public class MainActivity extends Activity {
    // cores
    static final int ESCURO = 0xFF1E1B16, TEXTO = 0xFF1E1B16, CINZA = 0xFF6B6458, LINHA = 0xFFE4DED2,
            CARTAO = 0xFFFFFFFF, LARANJA = 0xFFD97706, VERDE = 0xFF15803D, VERMELHO = 0xFFB91C1C, AZUL = 0xFF1D4ED8;

    final Api api = new Api();
    SharedPreferences prefs;
    String operador = "", papel = "";
    boolean modoTeste = true;
    JSONObject dados = new JSONObject();
    long versao = -1;

    // navegação: cada tela é um "redesenho" que pode ser repetido quando chegam dados novos
    interface Tela { void desenhar(); }
    final ArrayList<Tela> pilha = new ArrayList<>();
    Tela atual;
    boolean atualizaSozinho = false;
    final Handler relogio = new Handler(Looper.getMainLooper());
    final Runnable ciclo = new Runnable() { public void run() { buscar(false); relogio.postDelayed(this, 4000); } };

    // cobrança em andamento
    String cobrandoComanda; double cobrandoValor; String cobrandoMetodo;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bar24", MODE_PRIVATE);
        api.base = prefs.getString("servidor", getString(R.string.servidor_padrao));
        api.chave = prefs.getString("chave", "");
        modoTeste = prefs.getBoolean("modoTeste", true);
        operador = prefs.getString("operador", "");
        papel = prefs.getString("papel", "");
        GetnetSdk.conectar(this);
        if (!prefs.contains("servidor")) abrir(telaConfig(true), false);
        else if (operador.length() == 0) abrir(telaEntrar(), false);
        else abrir(telaComandas(), false);
    }

    @Override protected void onResume() { super.onResume(); relogio.removeCallbacks(ciclo); relogio.postDelayed(ciclo, 4000); }
    @Override protected void onPause() { super.onPause(); relogio.removeCallbacks(ciclo); }
    @Override protected void onDestroy() { GetnetSdk.desconectar(this); super.onDestroy(); }

    // ------------------------------------------------------------------ navegação
    void abrir(Tela t, boolean empilhar) {
        if (empilhar && atual != null) pilha.add(atual);
        if (!empilhar) pilha.clear();
        atual = t;
        t.desenhar();
        ActionBar ab = getActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(!pilha.isEmpty());
    }
    void voltar() {
        if (pilha.isEmpty()) { moveTaskToBack(true); return; }
        atual = pilha.remove(pilha.size() - 1);
        atual.desenhar();
        ActionBar ab = getActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(!pilha.isEmpty());
    }
    @Override public void onBackPressed() { voltar(); }
    @Override public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == android.R.id.home) { voltar(); return true; }
        return super.onOptionsItemSelected(i);
    }

    /** Busca o resumo do bar no servidor; redesenha a tela atual se algo mudou. */
    void buscar(final boolean forcar) {
        if (operador.length() == 0 || !atualizaSozinho && !forcar) return;
        api.get("/api/garcom?garcom=" + Uri.encode(operador), new Api.Retorno() {
            public void ok(JSONObject r) {
                long v = r.optLong("versao", -1);
                boolean mudou = v != versao;
                dados = r; versao = v;
                if ((mudou || forcar) && atual != null && atualizaSozinho) atual.desenhar();
            }
            public void erro(String msg) { if (forcar) aviso(msg); }
        });
    }

    // ------------------------------------------------------------------ Configuração
    Tela telaConfig(final boolean primeira) {
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            setTitle("Configuração");
            LinearLayout l = pagina();
            if (primeira) l.addView(texto("Bem-vindo! Informe o endereço do sistema do bar para conectar esta maquininha.", 16, CINZA, false));
            l.addView(rotulo("Endereço do sistema"));
            final EditText url = campo(api.base, InputType.TYPE_TEXT_VARIATION_URI);
            l.addView(url);
            l.addView(rotulo("Chave do bar (se o gerente tiver criado uma)"));
            final EditText chave = campo(api.chave, InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_CLASS_TEXT);
            l.addView(chave);
            final CheckBox teste = new CheckBox(MainActivity.this);
            teste.setText("Modo teste (aprova as cobranças sem passar cartão)");
            teste.setTextSize(15);
            teste.setChecked(modoTeste);
            l.addView(teste);
            l.addView(botao("Salvar e testar conexão", LARANJA, new View.OnClickListener() { public void onClick(View v) {
                api.base = url.getText().toString().trim();
                api.chave = chave.getText().toString().trim();
                modoTeste = teste.isChecked();
                api.get("/api/garcom", new Api.Retorno() {
                    public void ok(JSONObject r) {
                        prefs.edit().putString("servidor", api.base).putString("chave", api.chave).putBoolean("modoTeste", modoTeste).apply();
                        aviso("Conectado a " + r.optString("bar", "Bar 24 Horas"));
                        abrir(operador.length() == 0 ? telaEntrar() : telaComandas(), false);
                    }
                    public void erro(String msg) { alerta("Não conectou", msg); }
                });
            } }));
            l.addView(botao("Fale Conosco", ESCURO, new View.OnClickListener() { public void onClick(View v) { abrir(telaFaleConosco(), true); } }));
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ Entrar (PIN)
    Tela telaEntrar() {
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            setTitle(getString(R.string.app_name));
            LinearLayout l = pagina();
            l.setGravity(Gravity.CENTER_HORIZONTAL);
            l.addView(texto("Digite seu PIN", 22, TEXTO, true));
            final EditText pin = campo("", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            pin.setGravity(Gravity.CENTER);
            pin.setTextSize(28);
            l.addView(pin);
            l.addView(botao("Entrar", LARANJA, new View.OnClickListener() { public void onClick(View v) {
                try {
                    JSONObject b = new JSONObject(); b.put("pin", pin.getText().toString());
                    api.post("/api/login", b, new Api.Retorno() {
                        public void ok(JSONObject r) {
                            JSONObject u = r.optJSONObject("usuario");
                            if (u == null) { aviso("PIN não encontrado"); return; }
                            operador = u.optString("nome"); papel = u.optString("papel");
                            prefs.edit().putString("operador", operador).putString("papel", papel).apply();
                            versao = -1;
                            abrir(telaComandas(), false);
                        }
                        public void erro(String msg) { pin.setText(""); alerta("Não entrou", msg); }
                    });
                } catch (Exception e) { aviso(e.getMessage()); }
            } }));
            l.addView(botao("Configuração", CINZA, new View.OnClickListener() { public void onClick(View v) { abrir(telaConfig(false), true); } }));
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ Comandas
    Tela telaComandas() {
        final boolean[] todas = { false };
        return new Tela() { public void desenhar() {
            atualizaSozinho = true;
            if (versao < 0) { mostrar(carregando()); buscar(true); return; }
            setTitle("Comandas · " + operador);
            LinearLayout l = pagina();

            // avisos para o garçom: mesas chamando e pedidos prontos para levar
            JSONArray ch = dados.optJSONArray("chamados");
            for (int k = 0; ch != null && k < ch.length(); k++) {
                final JSONObject c = ch.optJSONObject(k);
                String motivo = "conta".equals(c.optString("motivo")) ? "pediu a conta" : "pedido".equals(c.optString("motivo")) ? "quer fazer um pedido" : "está chamando";
                LinearLayout card = cartao(0xFFFFF4E5);
                card.addView(texto("🔔 " + c.optString("mesa") + " " + motivo, 17, TEXTO, true));
                card.addView(botao("Atender", LARANJA, new View.OnClickListener() { public void onClick(View v) {
                    JSONObject o = new JSONObject();
                    try { o.put("garcom", operador); } catch (Exception e) { /* ignora */ }
                    executar("atenderChamado", new JSONArray().put(c.optString("id")).put(o), "Chamado atendido", null);
                } }));
                l.addView(card);
            }
            JSONArray pr = dados.optJSONArray("prontos");
            for (int k = 0; pr != null && k < pr.length(); k++) {
                final JSONObject p = pr.optJSONObject(k);
                LinearLayout card = cartao(0xFFE8F5EC);
                card.addView(texto("✅ Pronto " + ("cozinha".equals(p.optString("origem")) ? "na cozinha" : "no bar") + " · Comanda " + p.optString("numero") + (p.optString("mesa").length() > 0 ? " · " + p.optString("mesa") : ""), 16, TEXTO, true));
                card.addView(texto(juntar(p.optJSONArray("itens")), 15, CINZA, false));
                card.addView(botao("Entreguei na mesa", VERDE, new View.OnClickListener() { public void onClick(View v) {
                    executar("entregue", new JSONArray().put(p.optString("comandaId")).put(p.optString("envio")).put(p.optString("origem")), "Entrega registrada", null);
                } }));
                l.addView(card);
            }

            l.addView(botao("+ Nova comanda", LARANJA, new View.OnClickListener() { public void onClick(View v) { abrir(telaNovaComanda(), true); } }));
            LinearLayout filtro = linha();
            filtro.addView(chip("Minhas", !todas[0], new View.OnClickListener() { public void onClick(View v) { todas[0] = false; desenhar(); } }));
            filtro.addView(chip("Todas abertas", todas[0], new View.OnClickListener() { public void onClick(View v) { todas[0] = true; desenhar(); } }));
            l.addView(filtro);

            JSONArray cs = dados.optJSONArray("comandas");
            int n = 0;
            for (int k = 0; cs != null && k < cs.length(); k++) {
                final JSONObject c = cs.optJSONObject(k);
                if (!todas[0] && !operador.equals(c.optString("garcom"))) continue;
                n++;
                LinearLayout card = cartao(CARTAO);
                LinearLayout topo = linha();
                TextView t = texto("Comanda " + c.optString("numero") + (c.optString("mesa").length() > 0 ? " · " + c.optString("mesa") : ""), 18, TEXTO, true);
                topo.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                topo.addView(texto(brl(c.optDouble("falta")), 18, ESCURO, true));
                card.addView(topo);
                int pend = contar(c, "pendente");
                String info = c.optJSONArray("itens").length() + " itens · garçom " + c.optString("garcom");
                if (pend > 0) info += " · " + pend + " não enviado(s)";
                if (c.optBoolean("contaPedida")) info += " · pediu a conta";
                card.addView(texto(info, 14, pend > 0 ? VERMELHO : CINZA, false));
                card.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { abrir(telaComanda(c.optString("id")), true); } });
                l.addView(card);
            }
            if (n == 0) l.addView(texto(todas[0] ? "Nenhuma comanda aberta." : "Você não tem comandas abertas. Toque em \"Todas abertas\" para ver as dos colegas.", 15, CINZA, false));

            LinearLayout rod = linha();
            rod.addView(botaoPeq("Fale Conosco", new View.OnClickListener() { public void onClick(View v) { abrir(telaFaleConosco(), true); } }));
            rod.addView(botaoPeq("Configuração", new View.OnClickListener() { public void onClick(View v) { abrir(telaConfig(false), true); } }));
            rod.addView(botaoPeq("Sair", new View.OnClickListener() { public void onClick(View v) {
                operador = ""; papel = ""; versao = -1;
                prefs.edit().remove("operador").remove("papel").apply();
                abrir(telaEntrar(), false);
            } }));
            l.addView(rod);
            if (modoTeste) l.addView(texto("Modo teste ligado: as cobranças são aprovadas sem passar cartão.", 13, LARANJA, false));
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ Nova comanda
    Tela telaNovaComanda() {
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            setTitle("Nova comanda");
            LinearLayout l = pagina();
            l.addView(rotulo("Nome ou número da comanda (opcional)"));
            final EditText rot = campo("", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            l.addView(rot);
            l.addView(rotulo("Escolha a mesa"));
            JSONArray ms = dados.optJSONArray("mesas");
            LinearLayout grade = null;
            for (int k = 0; ms != null && k < ms.length(); k++) {
                final JSONObject m = ms.optJSONObject(k);
                if (k % 3 == 0) { grade = linha(); l.addView(grade); }
                String est = m.optString("estado");
                int cor = "livre".equals(est) ? VERDE : "chamando".equals(est) || "conta".equals(est) ? VERMELHO : AZUL;
                Button b = botao(m.optString("nome"), cor, new View.OnClickListener() { public void onClick(View v) {
                    try {
                        JSONObject o = new JSONObject();
                        o.put("garcom", operador);
                        o.put("mesaId", m.optString("id"));
                        o.put("rotulo", rot.getText().toString().trim());
                        api.acao("novaComanda", operador, new JSONArray().put(o), new Api.Retorno() {
                            public void ok(JSONObject r) {
                                final String id = r.optString("resultado");
                                versao = -2; // força recarregar
                                atual = pilha.remove(pilha.size() - 1); // sai da tela "Nova comanda"
                                abrir(telaComanda(id), true);
                                abrir(telaCardapio(id), true);
                            }
                            public void erro(String msg) { alerta("Não abriu a comanda", msg); }
                        });
                    } catch (Exception e) { aviso(e.getMessage()); }
                } });
                grade.addView(b, new LinearLayout.LayoutParams(0, dp(64), 1));
            }
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ Comanda
    Tela telaComanda(final String id) {
        return new Tela() { public void desenhar() {
            atualizaSozinho = true;
            final JSONObject c = comanda(id);
            if (c == null) {
                if (versao < 0) { mostrar(carregando()); buscar(true); return; }
                aviso("Comanda fechada"); voltar(); return;
            }
            setTitle("Comanda " + c.optString("numero"));
            LinearLayout l = pagina();
            l.addView(texto((c.optString("mesa").length() > 0 ? c.optString("mesa") + " · " : "") + "garçom " + c.optString("garcom"), 15, CINZA, false));
            JSONArray it = c.optJSONArray("itens");
            if (it.length() == 0) l.addView(texto("Nenhum item ainda.", 15, CINZA, false));
            for (int k = 0; k < it.length(); k++) {
                final JSONObject i = it.optJSONObject(k);
                LinearLayout card = cartao(CARTAO);
                LinearLayout r = linha();
                r.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.addView(texto(i.optInt("qtd") + "× " + i.optString("nome"), 17, TEXTO, true));
                String sub = brl(i.optDouble("preco") * i.optInt("qtd")) + " · " + statusItem(i);
                if (i.optString("obs").length() > 0) sub += " · " + i.optString("obs");
                txt.addView(texto(sub, 14, "pendente".equals(i.optString("status")) ? LARANJA : CINZA, false));
                r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                if ("pendente".equals(i.optString("status"))) {
                    r.addView(botaoQtd("−", new View.OnClickListener() { public void onClick(View v) {
                        executar("qtdItem", new JSONArray().put(id).put(i.optString("id")).put(-1), null, null);
                    } }));
                    r.addView(botaoQtd("+", new View.OnClickListener() { public void onClick(View v) {
                        executar("qtdItem", new JSONArray().put(id).put(i.optString("id")).put(1), null, null);
                    } }));
                }
                card.addView(r);
                l.addView(card);
            }
            LinearLayout tot = cartao(0xFFF1EDE4);
            tot.addView(texto("Subtotal " + brl(c.optDouble("sub")) + (c.optBoolean("servico") ? "   Serviço " + brl(c.optDouble("serv")) : ""), 15, CINZA, false));
            if (c.optDouble("pago") > 0) tot.addView(texto("Já pago " + brl(c.optDouble("pago")), 15, VERDE, false));
            tot.addView(texto("A pagar " + brl(c.optDouble("falta")), 22, TEXTO, true));
            l.addView(tot);

            l.addView(botao("+ Adicionar itens", AZUL, new View.OnClickListener() { public void onClick(View v) { abrir(telaCardapio(id), true); } }));
            final int pend = contar(c, "pendente");
            if (pend > 0) l.addView(botao("Enviar pedido (" + pend + ")", LARANJA, new View.OnClickListener() { public void onClick(View v) {
                executar("enviar", new JSONArray().put(id).put("salao"), "Pedido enviado para cozinha e bar", null);
            } }));
            if (c.optDouble("falta") > 0) l.addView(botao("Cobrar " + brl(c.optDouble("falta")), VERDE, new View.OnClickListener() { public void onClick(View v) { abrir(telaCobrar(id), true); } }));
            l.addView(botao("Imprimir conferência", ESCURO, new View.OnClickListener() { public void onClick(View v) { imprimir(textoComanda(c)); } }));
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ Cardápio
    Tela telaCardapio(final String id) {
        final String[] cat = { "" };
        final int[] adicionados = { 0 };
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            setTitle("Cardápio");
            LinearLayout l = pagina();
            JSONArray ps = dados.optJSONArray("produtos");
            ArrayList<String> cats = new ArrayList<>();
            for (int k = 0; ps != null && k < ps.length(); k++) { String c = ps.optJSONObject(k).optString("cat"); if (!cats.contains(c)) cats.add(c); }
            if (cat[0].length() == 0 && !cats.isEmpty()) cat[0] = cats.get(0);
            HorizontalScrollView hs = new HorizontalScrollView(MainActivity.this);
            LinearLayout abas = linha();
            for (final String c : cats) abas.addView(chip(c, c.equals(cat[0]), new View.OnClickListener() { public void onClick(View v) { cat[0] = c; desenhar(); } }));
            hs.addView(abas);
            l.addView(hs);
            for (int k = 0; ps != null && k < ps.length(); k++) {
                final JSONObject p = ps.optJSONObject(k);
                if (!cat[0].equals(p.optString("cat"))) continue;
                final boolean esg = p.optBoolean("esgotado");
                LinearLayout card = cartao(esg ? 0xFFEFEFEF : CARTAO);
                LinearLayout r = linha();
                r.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.addView(texto(p.optString("nome"), 17, esg ? CINZA : TEXTO, true));
                txt.addView(texto(esg ? "Esgotado" : brl(p.optDouble("preco")), 15, esg ? VERMELHO : CINZA, false));
                r.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                if (!esg) r.addView(botaoQtd("+", new View.OnClickListener() { public void onClick(View v) {
                    executar("addItem", new JSONArray().put(id).put(p.optString("id")).put(1).put("").put("maquininha"), "+1 " + p.optString("nome"), new Runnable() { public void run() {
                        adicionados[0]++;
                        setTitle("Cardápio · " + adicionados[0] + " adicionado(s)");
                    } });
                } }));
                card.addView(r);
                l.addView(card);
            }
            l.addView(botao("Ver comanda", LARANJA, new View.OnClickListener() { public void onClick(View v) { voltar(); } }));
            mostrar(l);
            if (adicionados[0] > 0) setTitle("Cardápio · " + adicionados[0] + " adicionado(s)");
        } };
    }

    // ------------------------------------------------------------------ Cobrar
    Tela telaCobrar(final String id) {
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            final JSONObject c = comanda(id);
            if (c == null) { voltar(); return; }
            setTitle("Cobrar comanda " + c.optString("numero"));
            LinearLayout l = pagina();
            l.addView(texto("A pagar " + brl(c.optDouble("falta")), 22, TEXTO, true));
            l.addView(rotulo("Valor desta cobrança (para dividir a conta, digite uma parte)"));
            final EditText valor = campo(String.format(Locale.US, "%.2f", c.optDouble("falta")), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            valor.setTextSize(26);
            l.addView(valor);
            String[][] formas = { { "Crédito", "credit", "cartao" }, { "Débito", "debit", "cartao" }, { "Pix", "pix", "pix" } };
            for (final String[] f : formas) l.addView(botao(f[0], f[2].equals("pix") ? AZUL : VERDE, new View.OnClickListener() { public void onClick(View v) {
                double vl;
                try { vl = Double.parseDouble(valor.getText().toString().replace(',', '.')); } catch (Exception e) { aviso("Valor inválido"); return; }
                if (vl <= 0 || vl > c.optDouble("falta") + 0.001) { aviso("O valor deve ser até " + brl(c.optDouble("falta"))); return; }
                cobrar(id, vl, f[1], f[2]);
            } }));
            if (modoTeste) l.addView(texto("Modo teste: a cobrança é aprovada sem passar cartão.", 14, LARANJA, false));
            mostrar(l);
        } };
    }

    void cobrar(String id, double valor, String tipoGetnet, String metodo) {
        cobrandoComanda = id; cobrandoValor = valor; cobrandoMetodo = metodo;
        if (modoTeste) { registrarPagamento("TESTE-" + System.currentTimeMillis() % 1000000); return; }
        if (!Getnet.disponivel(this)) { alerta("Pagamento GetNet não encontrado", "Esta maquininha não tem o app de pagamento da GetNet. Ligue o modo teste em Configuração para testar sem cobrar."); return; }
        try { startActivityForResult(Getnet.pagamento(valor, tipoGetnet, id), Getnet.PEDIDO_PAGAMENTO); }
        catch (Exception e) { alerta("Não abriu o pagamento", e.getMessage()); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != Getnet.PEDIDO_PAGAMENTO) return;
        Getnet.Resultado r = Getnet.ler(res, data);
        if (r.aprovado) registrarPagamento(r.nsu);
        else alerta("Pagamento não aprovado", r.mensagem);
    }

    void registrarPagamento(final String nsu) {
        JSONArray args = new JSONArray().put(cobrandoComanda).put(cobrandoMetodo);
        try { args.put(cobrandoValor); } catch (Exception e) { args.put(String.valueOf(cobrandoValor)); }
        args.put(nsu);
        api.acao("receberNaMaquininha", operador, args, new Api.Retorno() {
            public void ok(JSONObject r) {
                JSONObject res = r.optJSONObject("resultado");
                boolean quitada = res != null && res.optBoolean("quitada");
                aviso("Pagamento de " + brl(cobrandoValor) + " registrado");
                versao = -2;
                voltar();
                if (quitada) { voltar(); alerta("Comanda paga", "Comanda quitada e fechada no caixa."); }
                buscar(true);
            }
            public void erro(String msg) {
                // o pagamento foi aprovado na GetNet: não pode se perder
                alerta("Pagamento aprovado, mas não registrou no sistema", msg + "\n\nAvise o caixa: " + brl(cobrandoValor) + " (NSU " + nsu + ").");
            }
        });
    }

    // ------------------------------------------------------------------ Fale Conosco (exigência GetNet)
    Tela telaFaleConosco() {
        return new Tela() { public void desenhar() {
            atualizaSozinho = false;
            setTitle("Fale Conosco");
            LinearLayout l = pagina();
            l.addView(texto("Precisa de ajuda com o app?", 20, TEXTO, true));
            LinearLayout card = cartao(CARTAO);
            card.addView(texto(getString(R.string.suporte_empresa), 17, TEXTO, true));
            card.addView(texto("Telefone e WhatsApp: " + getString(R.string.suporte_telefone), 16, TEXTO, false));
            card.addView(texto("E-mail: " + getString(R.string.suporte_email), 16, TEXTO, false));
            card.addView(texto(getString(R.string.suporte_horario), 15, CINZA, false));
            l.addView(card);
            l.addView(texto("Dúvidas sobre cobranças, estornos ou a maquininha: atendimento GetNet, pelo número que aparece no próprio terminal.", 14, CINZA, false));
            LinearLayout info = cartao(0xFFF1EDE4);
            String versaoApp = "";
            try { versaoApp = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { /* ignora */ }
            info.addView(texto("Versão do app: " + versaoApp, 14, CINZA, false));
            String serie = GetnetSdk.numeroSerie();
            info.addView(texto("Nº de série: " + (serie.length() > 0 ? serie : "lido pelo SDK GetNet"), 14, CINZA, false));
            info.addView(texto("Android " + Build.VERSION.RELEASE + " · " + Build.MODEL, 14, CINZA, false));
            info.addView(texto("Sistema: " + api.base, 14, CINZA, false));
            l.addView(info);
            mostrar(l);
        } };
    }

    // ------------------------------------------------------------------ ações
    void executar(String acao, JSONArray args, final String ok, final Runnable depois) {
        api.acao(acao, operador, args, new Api.Retorno() {
            public void ok(JSONObject r) {
                if (ok != null) aviso(ok);
                if (depois != null) depois.run();
                buscar(true);
            }
            public void erro(String msg) { alerta("Não deu certo", msg); }
        });
    }

    void imprimir(final String texto) {
        if (GetnetSdk.presente()) {
            GetnetSdk.imprimir(this, texto, new GetnetSdk.Fim() { public void pronto(boolean okImp, String msg) { if (okImp) aviso(msg); else alerta("Impressão", msg); } });
            return;
        }
        TextView t = texto(texto, 14, TEXTO, false);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView s = new ScrollView(this); s.addView(t);
        new AlertDialog.Builder(this).setTitle("Prévia da impressão").setView(s).setPositiveButton("OK", null).show();
    }

    String textoComanda(JSONObject c) {
        StringBuilder sb = new StringBuilder();
        sb.append(centro(dados.optString("bar", "Bar 24 Horas"))).append('\n');
        sb.append(centro("CONFERENCIA - NAO E DOC. FISCAL")).append('\n');
        sb.append("Comanda ").append(c.optString("numero"));
        if (c.optString("mesa").length() > 0) sb.append("  ").append(c.optString("mesa"));
        sb.append('\n').append("--------------------------------\n");
        JSONArray it = c.optJSONArray("itens");
        for (int k = 0; k < it.length(); k++) {
            JSONObject i = it.optJSONObject(k);
            String esq = i.optInt("qtd") + "x " + i.optString("nome");
            String dir = valor(i.optDouble("preco") * i.optInt("qtd"));
            sb.append(colunas(esq, dir)).append('\n');
        }
        sb.append("--------------------------------\n");
        sb.append(colunas("Subtotal", valor(c.optDouble("sub")))).append('\n');
        if (c.optBoolean("servico")) sb.append(colunas("Servico " + dados.optInt("servicoPct", 10) + "%", valor(c.optDouble("serv")))).append('\n');
        if (c.optDouble("pago") > 0) sb.append(colunas("Pago", valor(c.optDouble("pago")))).append('\n');
        sb.append(colunas("TOTAL A PAGAR", valor(c.optDouble("falta")))).append('\n');
        sb.append("Garcom: ").append(c.optString("garcom")).append('\n');
        return sb.toString();
    }

    // ------------------------------------------------------------------ dados
    JSONObject comanda(String id) {
        JSONArray cs = dados.optJSONArray("comandas");
        for (int k = 0; cs != null && k < cs.length(); k++) if (id.equals(cs.optJSONObject(k).optString("id"))) return cs.optJSONObject(k);
        return null;
    }
    static int contar(JSONObject c, String status) {
        int n = 0; JSONArray it = c.optJSONArray("itens");
        for (int k = 0; it != null && k < it.length(); k++) if (status.equals(it.optJSONObject(k).optString("status"))) n += it.optJSONObject(k).optInt("qtd");
        return n;
    }
    static String statusItem(JSONObject i) {
        String s = i.optString("status");
        boolean coz = "cozinha".equals(i.optString("destino"));
        if ("pendente".equals(s)) return "não enviado";
        if ("enviado".equals(s)) return coz ? "na cozinha" : "no bar";
        if ("preparo".equals(s)) return "preparando";
        if ("pronto".equals(s)) return "pronto para levar";
        return "entregue";
    }
    static String juntar(JSONArray a) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; a != null && k < a.length(); k++) { if (k > 0) sb.append(", "); sb.append(a.optString(k)); }
        return sb.toString();
    }
    static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(new Locale("pt", "BR"));
    static String brl(double v) { return MOEDA.format(v); }
    static String valor(double v) { return String.format(Locale.US, "%.2f", v).replace('.', ','); }
    static String centro(String s) { if (s.length() >= 32) return s.substring(0, 32); int p = (32 - s.length()) / 2; StringBuilder b = new StringBuilder(); for (int k = 0; k < p; k++) b.append(' '); return b.append(s).toString(); }
    static String colunas(String esq, String dir) {
        int max = 32 - dir.length() - 1;
        if (esq.length() > max) esq = esq.substring(0, max);
        StringBuilder b = new StringBuilder(esq);
        while (b.length() < 32 - dir.length()) b.append(' ');
        return b.append(dir).toString();
    }

    // ------------------------------------------------------------------ componentes de tela
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    LinearLayout pagina() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(12), dp(14), dp(24));
        return l;
    }
    void mostrar(View v) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.setBackgroundColor(0xFFF6F4EF);
        s.addView(v);
        setContentView(s);
    }
    View carregando() {
        LinearLayout l = pagina();
        l.setGravity(Gravity.CENTER);
        l.addView(texto("Carregando…", 18, CINZA, false));
        return l;
    }
    LinearLayout linha() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    LinearLayout cartao(int cor) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor); g.setCornerRadius(dp(12)); g.setStroke(dp(1), LINHA);
        c.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        c.setLayoutParams(lp);
        return c;
    }
    TextView texto(String s, int tam, int cor, boolean negrito) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(tam); t.setTextColor(cor);
        if (negrito) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }
    TextView rotulo(String s) { TextView t = texto(s, 14, CINZA, true); t.setPadding(0, dp(12), 0, dp(2)); return t; }
    EditText campo(String valor, int tipo) {
        EditText e = new EditText(this);
        e.setText(valor); e.setInputType(tipo); e.setTextSize(18); e.setSingleLine(true);
        e.setTextColor(TEXTO);
        return e;
    }
    Button botao(String s, int cor, View.OnClickListener ao) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(17); b.setTextColor(Color.WHITE); b.setAllCaps(false);
        GradientDrawable g = new GradientDrawable(); g.setColor(cor); g.setCornerRadius(dp(10));
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.setMargins(dp(3), dp(6), dp(3), dp(6));
        b.setLayoutParams(lp);
        b.setOnClickListener(ao);
        return b;
    }
    Button botaoPeq(String s, View.OnClickListener ao) {
        Button b = botao(s, 0xFF8A8174, ao);
        b.setTextSize(14);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(48), 1));
        ((LinearLayout.LayoutParams) b.getLayoutParams()).setMargins(dp(3), dp(14), dp(3), dp(6));
        return b;
    }
    Button botaoQtd(String s, View.OnClickListener ao) {
        Button b = botao(s, ESCURO, ao);
        b.setTextSize(22);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
        lp.setMargins(dp(6), 0, 0, 0);
        b.setLayoutParams(lp);
        return b;
    }
    Button chip(String s, boolean ativo, View.OnClickListener ao) {
        Button b = botao(s, ativo ? ESCURO : 0xFFD9D2C5, ao);
        b.setTextColor(ativo ? Color.WHITE : TEXTO);
        b.setTextSize(15);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        lp.setMargins(dp(3), dp(6), dp(3), dp(6));
        b.setLayoutParams(lp);
        b.setPadding(dp(14), 0, dp(14), 0);
        return b;
    }
    void aviso(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    void alerta(String titulo, String msg) {
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(msg).setPositiveButton("OK", (DialogInterface.OnClickListener) null).show();
    }

    static final class Uri { static String encode(String s) { return android.net.Uri.encode(s); } }
}
