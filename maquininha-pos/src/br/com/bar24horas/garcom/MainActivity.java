package br.com.bar24horas.garcom;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * App do garçom do Bar 24 Horas para a maquininha (POS Android com app de Pagamento e SDK de Hardware).
 * Nativo, sem WebView. Fluxo: Comandas (minhas/outras, prontos, tablet) → Comanda (cardápio,
 * pedido, enviar, pedir conta, cobrar na maquininha). Fale Conosco no topo de todas as telas.
 */
public class MainActivity extends Activity {

    interface Tela {
        View view();
        void atualizar();
        /** true = tratou o "voltar". */
        boolean voltar();
    }

    SharedPreferences prefs;
    Api api;
    Fotos fotos;
    Maquininha pos;
    final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout raiz;
    private Tela tela;
    private TextView avisoView;
    JSONArray cardapio = new JSONArray();
    private long cardapioEm = 0;
    JSONArray gestores = new JSONArray();

    private final Runnable ciclo = new Runnable() {
        public void run() {
            if (tela != null) tela.atualizar();
            pos.tentarDeNovo();
            ui.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.iniciar(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        prefs = getSharedPreferences("bar24", MODE_PRIVATE);
        api = new Api(prefs);
        fotos = new Fotos(api);
        pos = new Maquininha(this, api, prefs);
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Ui.BG);
        setContentView(raiz);
        api.aoPerderSessao = new Runnable() {
            public void run() { aviso("Sua sessão terminou. Entre de novo com o PIN.", true); iniciar(); }
        };
        pos.aviso = new Maquininha.Aviso() {
            public void registrado(JSONObject comanda, String msg) {
                bip(2);
                aviso(msg + (comanda != null && "fechada".equals(comanda.optString("status")) ? " Conta paga: comanda fechada." : ""), false);
                if (tela instanceof TelaComanda) ((TelaComanda) tela).aoPagar(comanda);
                else if (tela != null) tela.atualizar();
            }
            public void naoCobrado(String motivo) { aviso(motivo, true); if (tela != null) tela.atualizar(); }
            public void pendente(String msg) { bip(3); alerta("Pagamento", msg); if (tela != null) tela.atualizar(); }
        };
        GetnetSdk.conectar(this);
        iniciar();
        abertura();
    }

    // 1.6.0: abertura com a logo do bar num degradê preto e amarelo
    private void abertura() {
        final FrameLayout f = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[] { 0xFFFFC21A, 0xFF7A5600, 0xFF120E03, 0xFF000000 });
        g.setGradientCenter(0.5f, 1.12f);
        g.setGradientRadius(Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels) * 0.95f);
        f.setBackground(g);
        f.setClickable(true);
        android.widget.ImageView selo = new android.widget.ImageView(this);
        selo.setImageResource(R.drawable.abertura_selo);
        int lado = Math.round(Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels) * 0.42f);
        f.addView(selo, new FrameLayout.LayoutParams(lado, lado, android.view.Gravity.CENTER));
        selo.setScaleX(0.5f); selo.setScaleY(0.5f); selo.setAlpha(0f); selo.setRotation(-120f);
        selo.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setDuration(850).start();
        android.widget.TextView t = Ui.texto("APP DO GARÇOM", 13, 0xFFFFE7A3, true);
        t.setLetterSpacing(0.3f);
        t.setGravity(android.view.Gravity.CENTER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER);
        // 04/12: igual ao tablet da mesa: nome do bar, frase e barra "carregando"
        android.widget.ImageView nome = new android.widget.ImageView(this);
        nome.setImageResource(R.drawable.abertura_nome);
        nome.setAdjustViewBounds(true);
        FrameLayout.LayoutParams ln = new FrameLayout.LayoutParams(Math.round(lado * 1.25f), ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER);
        ln.topMargin = lado / 2 + Ui.dp(56);
        f.addView(nome, ln);
        nome.setAlpha(0f); nome.setTranslationY(Ui.dp(16));
        nome.animate().alpha(1f).translationY(0).setStartDelay(400).setDuration(650).start();
        lp.topMargin = lado / 2 + Ui.dp(56) + Math.round(lado * 1.25f * 0.39f) + Ui.dp(10);
        f.addView(t, lp);
        FrameLayout trilho = new FrameLayout(this);
        trilho.setBackground(Ui.fundo(0x26FFFFFF, 3, 0, 0));
        FrameLayout.LayoutParams lt = new FrameLayout.LayoutParams(Math.round(lado * 0.8f), Ui.dp(4), android.view.Gravity.CENTER);
        lt.topMargin = lp.topMargin + Ui.dp(36);
        final View enche = new View(this);
        enche.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[] { 0xFFFFC21A, 0xFFFFE680 }));
        trilho.addView(enche, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        enche.setPivotX(0f); enche.setScaleX(0f);
        enche.animate().scaleX(1f).setStartDelay(600).setDuration(1500).start();
        f.addView(trilho, lt);
        t.setAlpha(0f);
        t.animate().alpha(1f).setStartDelay(450).setDuration(600).start();
        getWindow().getDecorView().post(new Runnable() { public void run() {
            ((ViewGroup) getWindow().getDecorView()).addView(f, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            ui.postDelayed(new Runnable() { public void run() {
                f.animate().alpha(0f).setDuration(450).withEndAction(new Runnable() { public void run() { ((ViewGroup) getWindow().getDecorView()).removeView(f); } }).start();
            } }, 2200);
        } });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent data) {
        super.onActivityResult(pedido, resultado, data);
        pos.tratarResultado(pedido, resultado, data);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        GetnetSdk.desconectar(this);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.removeCallbacks(ciclo);
        ui.postDelayed(ciclo, 5000);
        // cobrança que ficou sem resultado: o garçom confere antes de qualquer coisa
        ui.postDelayed(new Runnable() { public void run() { conferirCobrancaSemResposta(); } }, 1500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(ciclo);
    }

    @Override
    public void onBackPressed() {
        if (tela != null && tela.voltar()) return;
        // na tela inicial não sai do app: a maquininha é do garçom
    }

    // ------------------------------------------------------------ navegação
    void mostrar(Tela t) {
        tela = t;
        raiz.removeAllViews();
        raiz.addView(t.view(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (avisoView != null) raiz.addView(avisoView);
    }

    void irComandas() { mostrar(new TelaComandas(this)); }
    void irComanda(String id) { mostrar(new TelaComanda(this, id)); }
    void irSinuca() { mostrar(new TelaSinuca(this)); }

    /** Decide a tela pelo estado do aparelho e da sessão (sempre conferido no servidor). */
    void iniciar() {
        tentativaSemRede++;
        if (api.aparelho().isEmpty()) { telaConfigurar(); return; }
        telaSimples("Conectando…", null, null);
        api.get("/aparelhos/eu", new Api.Resposta() {
            public void ok(Object r) {
                JSONObject ap = Api.obj(r);
                if ("pendente".equals(ap.optString("status"))) { telaPendente(); return; }
                if (!"pos".equals(ap.optString("tipo"))) {
                    telaSimples("Este aparelho foi aprovado como \"" + ap.optString("tipo") + "\", não como maquininha.",
                            "Configurar de novo", new Runnable() { public void run() { api.esquecerAparelho(); iniciar(); } });
                    return;
                }
                prefs.edit().putString("nome_aparelho", ap.optString("nome")).apply();
                if (api.sessao().isEmpty()) { telaEntrar(); return; }
                api.get("/auth/eu", new Api.Resposta() {
                    public void ok(Object r2) {
                        JSONObject u = Api.obj(r2).optJSONObject("usuario");
                        if (u == null) { api.sair(); telaEntrar(); return; }
                        api.guardarSessao(api.sessao(), u);
                        aposEntrar();
                    }
                    public void erro(Api.Erro e) { if (e.semRede()) semRede(e); else { api.sair(); telaEntrar(); } }
                });
            }
            public void erro(Api.Erro e) {
                if (e.semRede()) { semRede(e); return; }
                if (e.status == 401 && e.getMessage().toLowerCase().contains("bloquead")) {
                    telaSimples("Esta maquininha foi bloqueada pela gerência.", "Tentar de novo", new Runnable() { public void run() { iniciar(); } });
                    return;
                }
                if (e.status == 401) { api.esquecerAparelho(); telaConfigurar(); return; }
                semRede(e);
            }
        });
    }

    private int tentativaSemRede = 0;

    /** Sem internet: a maquininha CONTINUA cadastrada e tenta de novo sozinha a cada 5 segundos. */
    private void semRede(Api.Erro e) {
        final int minha = ++tentativaSemRede;
        telaSimples(e.getMessage() + "\n\nA maquininha continua cadastrada. Tentando de novo sozinha…", "Tentar agora", new Runnable() { public void run() { iniciar(); } });
        ui.postDelayed(new Runnable() { public void run() { if (minha == tentativaSemRede) iniciar(); } }, 5000);
    }

    void aposEntrar() {
        carregarCardapio(true);
        api.get("/auth/usuarios", new Api.Resposta() {
            public void ok(Object r) {
                JSONArray todos = Api.lista(r);
                JSONArray g = new JSONArray();
                for (int i = 0; i < todos.length(); i++) {
                    JSONObject u = todos.optJSONObject(i);
                    if (u != null && ("Dono".equals(u.optString("papel")) || "Gerente".equals(u.optString("papel")))) g.put(u);
                }
                gestores = g;
            }
            public void erro(Api.Erro e) { }
        });
        irComandas();
    }

    void carregarCardapio(boolean forcar) {
        if (!forcar && System.currentTimeMillis() - cardapioEm < 120000) return;
        api.get("/cardapio", new Api.Resposta() {
            public void ok(Object r) { cardapio = Api.lista(r); cardapioEm = System.currentTimeMillis(); if (tela instanceof TelaComanda) ((TelaComanda) tela).cardapioMudou(); }
            public void erro(Api.Erro e) { }
        });
    }

    void sair() {
        api.post("/auth/logout", null, new Api.Resposta() { public void ok(Object r) { } public void erro(Api.Erro e) { } });
        api.sair();
        telaEntrar();
    }

    // ------------------------------------------------------------ telas de entrada
    private ScrollView pagina(LinearLayout conteudo) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        conteudo.setPadding(Ui.dp(16), Ui.dp(20), Ui.dp(16), Ui.dp(20));
        s.addView(conteudo);
        return s;
    }

    private LinearLayout logo() {
        LinearLayout l = Ui.linha();
        // logo oficial do 24 Horas Bar (o mesmo ícone do app)
        android.widget.ImageView b = new android.widget.ImageView(this);
        b.setImageResource(R.mipmap.ic_launcher);
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setContentDescription("24 Horas Bar");
        l.addView(b, Ui.lp(Ui.dp(52), Ui.dp(52)));
        LinearLayout t = Ui.col();
        t.setPadding(Ui.dp(10), 0, 0, 0);
        t.addView(Ui.texto("24 Horas Bar", 18, Ui.TEXT, true));
        t.addView(Ui.pequeno("Maquininha do garçom" + (Config.TESTE ? " · VERSÃO DE TESTE" : ""), Config.TESTE ? Ui.WARN : Ui.MUTED));
        l.addView(t, Ui.lpPeso(1));
        l.addView(botaoFaleConosco());
        return l;
    }

    /** Botão "Fale Conosco" (fica no topo de todas as telas). */
    TextView botaoFaleConosco() {
        TextView f = Ui.botaoPequeno("Fale Conosco", Ui.NORMAL);
        f.setContentDescription("Fale Conosco: contatos de suporte");
        f.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { faleConosco(); } });
        return f;
    }

    void faleConosco() {
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), Ui.dp(4));
        box.addView(Ui.texto("Precisa de ajuda com o app?", 16, Ui.TEXT, true));
        box.addView(Ui.pequeno("Suporte do aplicativo: " + Suporte.EMPRESA, Ui.MUTED), Ui.margem(6));
        box.addView(linhaContato("WhatsApp / telefone", Suporte.TELEFONE_TEXTO, "https://wa.me/" + Suporte.TELEFONE_WHATSAPP), Ui.margem(10));
        box.addView(linhaContato("E-mail", Suporte.EMAIL, "mailto:" + Suporte.EMAIL), Ui.margem(8));
        box.addView(Ui.pequeno("Atendimento: " + Suporte.HORARIO, Ui.MUTED), Ui.margem(10));
        box.addView(Ui.pequeno("Dúvidas sobre comandas, cardápio ou o caixa: fale com o gerente do bar.", Ui.MUTED), Ui.margem(4));
        String serie = GetnetSdk.numeroSerie();
        box.addView(Ui.pequeno("Versão do app: " + Config.VERSAO + "\nNº de série do terminal: " + (serie.isEmpty() ? "não disponível neste aparelho" : serie)
                + "\nAparelho no sistema: " + prefs.getString("nome_aparelho", "—")
                + "\nAndroid " + android.os.Build.VERSION.RELEASE + " · " + android.os.Build.MODEL, Ui.MUTED), Ui.margem(12));
        ScrollView s = new ScrollView(this);
        s.addView(box);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("Fale Conosco").setView(s).setPositiveButton("Fechar", null).show();
    }

    private View linhaContato(String rotulo, String valor, final String link) {
        LinearLayout l = Ui.col();
        l.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        l.setBackground(Ui.fundo(Ui.CARD, 12, 1, Ui.LINE));
        l.addView(Ui.pequeno(rotulo, Ui.MUTED));
        l.addView(Ui.texto(valor, 17, Ui.ACCENT, true));
        l.setClickable(true);
        l.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))); }
                catch (Exception e) { toast("Anote: " + link.replace("mailto:", "").replace("https://wa.me/", "+")); }
            }
        });
        return l;
    }

    /** Fora do terminal (ou simulando): mostra na tela o que iria para a impressora. */
    void previaImpressao(String texto) {
        TextView t = Ui.texto(GetnetSdk.semAcento(texto), 12, Ui.TEXT, false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(8));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle("Prévia da impressão").setView(s).setPositiveButton("Fechar", null).show();
    }

    void telaSimples(final String msg, final String botao, final Runnable acao) {
        final LinearLayout c = Ui.col();
        c.addView(logo());
        TextView t = Ui.texto(msg, 17, Ui.TEXT, false);
        t.setPadding(0, Ui.dp(28), 0, Ui.dp(16));
        c.addView(t);
        if (botao != null) {
            TextView b = Ui.botao(botao, Ui.PRIMARIO);
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { acao.run(); } });
            c.addView(b);
        }
        mostrar(new Tela() {
            View v = pagina(c);
            public View view() { return v; }
            public void atualizar() { }
            public boolean voltar() { return false; }
        });
    }

    void telaConfigurar() {
        final LinearLayout c = Ui.col();
        c.addView(logo());
        c.addView(Ui.secao("Configurar esta maquininha"));
        c.addView(Ui.pequeno("Dê um nome para reconhecer a maquininha. A gerência aprova no PC do escritório, em Aparelhos, com o código que vai aparecer.", Ui.MUTED));
        final TextView serieView = Ui.pequeno("Nº de série do terminal: lendo…", Ui.MUTED);
        c.addView(serieView, Ui.margem(6));
        GetnetSdk.quandoTiverSerie(new Runnable() { public void run() { serieView.setText("Nº de série do terminal: " + GetnetSdk.numeroSerie()); } });
        ui.postDelayed(new Runnable() { public void run() { if (GetnetSdk.numeroSerie().isEmpty()) serieView.setText("Nº de série do terminal: não disponível neste aparelho"); } }, 4000);
        final EditText nome = Ui.campo("Ex.: Maquininha 1", false);
        c.addView(nome, Ui.margem(12));
        final EditText base = Ui.campo("Servidor (vazio = " + Config.SERVIDOR + ")", false);
        if (Config.TESTE) { base.setText(prefs.getString("base", "")); c.addView(base, Ui.margem(8)); }
        final TextView erro = Ui.faixa("", Ui.BAD);
        erro.setVisibility(View.GONE);
        c.addView(erro, Ui.margem(8));
        final TextView b = Ui.botao("Pedir aprovação", Ui.PRIMARIO);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = nome.getText().toString().trim();
                if (n.length() < 2) { erro.setText("Digite um nome com pelo menos 2 letras."); erro.setVisibility(View.VISIBLE); return; }
                // o nº de série da etiqueta do terminal (vem do SDK) vai junto no nome, para a gerência reconhecer
                String serie = GetnetSdk.numeroSerie();
                if (!serie.isEmpty()) n = (n.length() > 36 ? n.substring(0, 36) : n) + " · NS " + (serie.length() > 20 ? serie.substring(serie.length() - 20) : serie);
                if (Config.TESTE) prefs.edit().putString("base", base.getText().toString().trim()).apply();
                Ui.habilitar(b, false);
                try {
                    JSONObject corpo = new JSONObject();
                    corpo.put("nome", n);
                    corpo.put("tipo", "pos");
                    api.post("/aparelhos/registrar", corpo, new Api.Resposta() {
                        public void ok(Object r) {
                            JSONObject o = Api.obj(r);
                            api.guardarAparelho(o.optString("token"));
                            prefs.edit().putString("codigo", o.optString("codigo_pareamento")).apply();
                            telaPendente();
                        }
                        public void erro(Api.Erro e) { Ui.habilitar(b, true); erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
                    });
                } catch (Exception e) { Ui.habilitar(b, true); }
            }
        });
        c.addView(b, Ui.margem(12));
        mostrar(new Tela() {
            View v = pagina(c);
            public View view() { return v; }
            public void atualizar() { }
            public boolean voltar() { return false; }
        });
    }

    void telaPendente() {
        final LinearLayout c = Ui.col();
        c.addView(logo());
        c.addView(Ui.secao("Esperando aprovação"));
        c.addView(Ui.pequeno("No PC do escritório: Aparelhos → Aprovar → digite este código.", Ui.MUTED));
        TextView cod = Ui.texto(prefs.getString("codigo", "------"), 44, Ui.ACCENT, true);
        cod.setGravity(Gravity.CENTER);
        cod.setLetterSpacing(0.2f);
        cod.setPadding(0, Ui.dp(24), 0, Ui.dp(24));
        c.addView(cod);
        TextView novo = Ui.botao("Começar de novo", Ui.FANTASMA);
        novo.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { api.esquecerAparelho(); telaConfigurar(); } });
        c.addView(novo, Ui.margem(24));
        mostrar(new Tela() {
            View v = pagina(c);
            public View view() { return v; }
            public void atualizar() {
                api.get("/aparelhos/eu", new Api.Resposta() {
                    public void ok(Object r) { if (!"pendente".equals(Api.obj(r).optString("status"))) iniciar(); }
                    public void erro(Api.Erro e) { if (e.status == 401) { api.esquecerAparelho(); telaConfigurar(); } }
                });
            }
            public boolean voltar() { return false; }
        });
    }

    void telaEntrar() {
        final LinearLayout c = Ui.col();
        c.addView(logo());
        c.addView(Ui.secao("Quem está usando?"));
        final LinearLayout lista = Ui.col();
        c.addView(lista);
        final Tela t = new Tela() {
            View v = pagina(c);
            public View view() { return v; }
            public void atualizar() { }
            public boolean voltar() { return false; }
        };
        mostrar(t);
        api.get("/auth/usuarios", new Api.Resposta() {
            public void ok(Object r) {
                JSONArray us = Api.lista(r);
                for (int i = 0; i < us.length(); i++) {
                    final JSONObject u = us.optJSONObject(i);
                    LinearLayout l = Ui.linha();
                    l.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
                    l.setBackground(Ui.fundo(Ui.CARD, 16, 1, Ui.LINE));
                    String nome = u.optString("nome");
                    TextView ini = Ui.texto(nome.isEmpty() ? "?" : nome.substring(0, 1).toUpperCase(), 18, Ui.INK, true);
                    ini.setGravity(Gravity.CENTER);
                    ini.setBackground(Ui.fundo(Ui.ACCENT, 20, 0, 0));
                    l.addView(ini, Ui.lp(Ui.dp(40), Ui.dp(40)));
                    LinearLayout tx = Ui.col();
                    tx.setPadding(Ui.dp(12), 0, 0, 0);
                    tx.addView(Ui.texto(nome, 17, Ui.TEXT, true));
                    tx.addView(Ui.pequeno(u.optString("papel"), Ui.MUTED));
                    l.addView(tx);
                    l.setClickable(true);
                    l.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { telaPin(u); } });
                    lista.addView(l, Ui.margem(8));
                }
                if (us.length() == 0) lista.addView(Ui.faixa("Ninguém cadastrado pode entrar nesta maquininha. Cadastre a equipe na gestão.", Ui.INFO_TEXT));
            }
            public void erro(Api.Erro e) { lista.addView(Ui.faixa(e.getMessage(), Ui.BAD)); }
        });
    }

    void telaPin(final JSONObject u) {
        final LinearLayout c = Ui.col();
        c.addView(logo());
        c.addView(Ui.secao("PIN de " + u.optString("nome")));
        c.addView(Ui.pequeno("Digite o PIN e toque em Entrar.", Ui.MUTED));
        final TextView erro = Ui.faixa("", Ui.BAD);
        erro.setVisibility(View.GONE);
        c.addView(erro, Ui.margem(4));
        final Teclado[] tec = new Teclado[1];
        tec[0] = new Teclado(this, "Entrar", new Teclado.Ok() {
            public void pin(String pin) {
                try {
                    JSONObject corpo = new JSONObject();
                    corpo.put("usuario_id", u.optString("id"));
                    corpo.put("pin", pin);
                    api.post("/auth/login", corpo, new Api.Resposta() {
                        public void ok(Object r) {
                            JSONObject o = Api.obj(r);
                            api.guardarSessao(o.optString("token"), o.optJSONObject("usuario"));
                            aposEntrar();
                        }
                        public void erro(Api.Erro e) { erro.setText(e.getMessage()); erro.setVisibility(View.VISIBLE); }
                    });
                } catch (Exception e) { /* nada */ }
            }
        });
        c.addView(tec[0], Ui.margem(10));
        TextView voltar = Ui.botao("Voltar", Ui.FANTASMA);
        voltar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { telaEntrar(); } });
        c.addView(voltar, Ui.margem(10));
        mostrar(new Tela() {
            View v = pagina(c);
            public View view() { return v; }
            public void atualizar() { }
            public boolean voltar() { telaEntrar(); return true; }
        });
    }

    // ------------------------------------------------------------ cobrança sem resposta da maquininha
    void conferirCobrancaSemResposta() {
        if (!pos.semResposta()) return;
        final JSONObject c = pos.emAndamento();
        final LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        box.addView(Ui.texto("A cobrança de " + Ui.brl(c.optLong("valor_centavos")) + " da comanda " + c.optInt("numero")
                + " ficou sem resultado. Toque em \"Consultar\" para a maquininha conferir. Se ainda não souber, veja o comprovante impresso.", 15, Ui.TEXT, false));
        final EditText nsu = Ui.campo("CV / NSU do comprovante", false);
        final EditText aut = Ui.campo("AUT (autorização) do comprovante", false);
        box.addView(nsu, Ui.margem(12));
        box.addView(aut, Ui.margem(8));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Cobrança sem resultado")
                .setView(box)
                .setCancelable(false)
                .setNeutralButton("Consultar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { if (!pos.consultar()) aviso("Não consegui consultar a maquininha.", true); }
                })
                .setNegativeButton("Não foi cobrada", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { pos.descartarSemCobranca(); aviso("Cobrança descartada. Pode cobrar de novo.", false); }
                })
                .setPositiveButton("Foi aprovada", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (nsu.getText().toString().trim().length() < 3 || aut.getText().toString().trim().length() < 3) {
                            aviso("Copie o CV/NSU e a autorização (AUT) do comprovante.", true);
                            ui.postDelayed(new Runnable() { public void run() { conferirCobrancaSemResposta(); } }, 300);
                            return;
                        }
                        pos.aprovadoManual(nsu.getText().toString(), aut.getText().toString());
                    }
                })
                .show();
    }

    // ------------------------------------------------------------ avisos
    void aviso(String msg, boolean erro) {
        if (avisoView != null) raiz.removeView(avisoView);
        final TextView t = Ui.faixa(msg, erro ? Ui.BAD : Ui.OK);
        t.setTextSize(15);
        t.setElevation(Ui.dp(8));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        p.setMargins(Ui.dp(12), Ui.dp(12), Ui.dp(12), 0);
        t.setLayoutParams(p);
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { raiz.removeView(t); avisoView = null; } });
        avisoView = t;
        raiz.addView(t);
        ui.postDelayed(new Runnable() { public void run() { if (avisoView == t) { raiz.removeView(t); avisoView = null; } } }, erro ? 7000 : 4500);
    }

    void alerta(String titulo, String msg) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(titulo).setMessage(msg).setPositiveButton("Entendi", null).show();
    }

    void bip(int vezes) {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null) v.vibrate(vezes > 2 ? new long[]{0, 250, 120, 250, 120, 250} : new long[]{0, 180, 100, 180}, -1);
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 300);
        } catch (Exception e) { /* sem som */ }
    }

    /** Configurações da versão de teste (servidor e simulação do pagamento). Não existe na versão da loja. */
    void configuracoesTeste() {
        if (!Config.TESTE) return;
        LinearLayout box = Ui.col();
        box.setPadding(Ui.dp(20), Ui.dp(8), Ui.dp(20), 0);
        final CheckBox sim = new CheckBox(this);
        sim.setText("Simular o pagamento (celular comum: aprova sem cobrar)");
        sim.setTextColor(Ui.TEXT);
        sim.setChecked(prefs.getBoolean("simular", false));
        box.addView(sim);
        box.addView(Ui.pequeno("Servidor: " + api.base(), Ui.MUTED));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Versão de teste")
                .setView(box)
                .setNegativeButton("Fechar", null)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { prefs.edit().putBoolean("simular", sim.isChecked()).apply(); }
                })
                .show();
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
