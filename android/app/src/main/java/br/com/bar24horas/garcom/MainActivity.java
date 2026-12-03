package br.com.bar24horas.garcom;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * App do garçom do Bar 24 Horas para a maquininha Cielo Smart (Android).
 *
 * - Mostra a tela do garçom do sistema (#garcom). Por padrão usa a cópia do sistema que vem
 *   dentro do APK (pasta assets/www); em Configurações dá para apontar para o endereço do
 *   sistema na internet (ex.: https://bar24.vercel.app).
 * - A página chama window.Android.cobrar(json) / imprimir(texto). Este app repassa para a Cielo
 *   pela integração "deep link" (lio://payment e lio://print) e devolve o resultado para a
 *   página em window.__retornoPOS(id, json). Ver src/integracoes/pagamento.js.
 * - Sem Client ID / Access Token (ou com "modo teste" ligado) a cobrança é simulada aqui mesmo.
 */
public class MainActivity extends Activity {

    static final String HOST_LOCAL = "app.bar24.local";
    static final String URL_LOCAL = "https://" + HOST_LOCAL + "/index.html";
    static final String CALLBACK = "bar24garcom://response";

    private WebView web;
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    // cobrança aguardando o retorno da Cielo
    private String pendenteId = null;
    private String pendenteTipo = null; // "pagamento" | "impressao"
    private JSONObject pendentePedido = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("bar24", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        setContentView(web);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUserAgentString(ws.getUserAgentString() + " Bar24Garcom/0.1");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!HOST_LOCAL.equals(u.getHost())) return null;
                String path = u.getPath();
                if (path == null || path.equals("/") || path.isEmpty()) path = "/index.html";
                try {
                    InputStream in = getAssets().open("www" + path);
                    return new WebResourceResponse(mime(path), mime(path).startsWith("text") || path.endsWith(".js") ? "utf-8" : null, in);
                } catch (Exception e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                }
            }
        });
        web.addJavascriptInterface(new Ponte(), "Android");
        if (modoMesa()) {
            web.addJavascriptInterface(new Brilho(), "fully"); // a vitrine baixa o brilho no descanso
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        }
        carregar();
        tratarRetorno(getIntent());
        if (modoMesa() && prefs.getString("mesa", "").isEmpty()) configurar();
    }

    // Tablet da mesa: segurar o dedo 5 segundos no canto superior esquerdo abre as configurações.
    private final Runnable abrirConfig = new Runnable() { public void run() { configurar(); } };

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (modoMesa()) {
            float lim = 100 * getResources().getDisplayMetrics().density;
            int a = ev.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN && ev.getX() < lim && ev.getY() < lim) ui.postDelayed(abrirConfig, 5000);
            else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL
                    || (a == android.view.MotionEvent.ACTION_MOVE && (ev.getX() > lim || ev.getY() > lim))) ui.removeCallbacks(abrirConfig);
        }
        return super.dispatchTouchEvent(ev);
    }

    // Mesma API do Fully Kiosk usada pela vitrine (0 a 255).
    class Brilho {
        private volatile int atual = 160;

        @JavascriptInterface
        public int getScreenBrightness() { return atual; }

        @JavascriptInterface
        public void setScreenBrightness(final int v) {
            atual = v;
            ui.post(new Runnable() {
                public void run() {
                    WindowManager.LayoutParams lp = getWindow().getAttributes();
                    lp.screenBrightness = v >= 160 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : Math.max(0.01f, v / 255f);
                    getWindow().setAttributes(lp);
                }
            });
        }
    }

    // "garcom" (maquininha) ou "mesa" (tablet fixo da mesa). Vem de res/values*/strings.xml de cada versão.
    private boolean modoMesa() {
        return "mesa".equals(getString(R.string.modo));
    }

    // versão "mesapay": o cliente paga a conta pelo tablet no checkout da InfinitePay
    private boolean pagaInfinitePay() {
        return "infinitepay".equals(getString(R.string.pagamento));
    }

    // ---------------------------------------------------------------- checkout InfinitePay
    // Abre a página de pagamento da InfinitePay numa janela por cima do sistema. A página do sistema
    // continua aberta por baixo, acompanhando o pagamento; quando o servidor confirma, ela chama
    // fecharCheckout(). Nenhuma chave da InfinitePay fica no app: o link vem pronto do servidor.
    private Dialog checkout = null;

    void abrirCheckout(String url) {
        if (url == null || !url.startsWith("https://")) return;
        fecharCheckout();
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.WHITE);
        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setBackgroundColor(Color.parseColor("#111214"));
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        barra.setPadding(pad, pad / 2, pad, pad / 2);
        Button voltar = new Button(this);
        voltar.setText("\u2190 Voltar para a conta");
        voltar.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { fecharCheckout(); } });
        barra.addView(voltar);
        TextView tit = new TextView(this);
        tit.setText("  Pagamento seguro \u00b7 InfinitePay");
        tit.setTextColor(Color.WHITE);
        tit.setTextSize(18);
        barra.addView(tit);
        box.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final WebView w = new WebView(this);
        WebSettings ws = w.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String u) {
                if (u.startsWith("https://") || u.startsWith("http://")) return false;
                // links de app de banco (Pix) e afins: tenta abrir o app; se não houver, ignora
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception e) { /* sem app */ }
                return true;
            }
            @Override
            public void onPageFinished(WebView view, String u) {
                // página de retorno do nosso servidor: mostra o resultado e volta sozinho para a conta
                if (u != null && u.contains("/api/infinitepay/retorno")) {
                    ui.postDelayed(new Runnable() { public void run() { if (checkout == d) fecharCheckout(); } }, 6000);
                }
            }
        });
        box.addView(w, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.setContentView(box);
        d.setOnKeyListener(new DialogInterface.OnKeyListener() {
            public boolean onKey(DialogInterface di, int code, KeyEvent ev) {
                if (code != KeyEvent.KEYCODE_BACK || ev.getAction() != KeyEvent.ACTION_UP) return code == KeyEvent.KEYCODE_BACK;
                if (w.canGoBack()) w.goBack(); else fecharCheckout();
                return true;
            }
        });
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface di) {
                w.destroy();
                if (checkout == d) checkout = null;
            }
        });
        checkout = d;
        d.show();
        d.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        w.loadUrl(url);
    }

    void fecharCheckout() {
        Dialog d = checkout;
        checkout = null;
        if (d != null) { try { d.dismiss(); } catch (Exception e) { /* já fechada */ } }
    }

    private String rota() {
        if (modoMesa()) {
            String m = prefs.getString("mesa", "").trim().toLowerCase();
            if (m.isEmpty()) m = "1";
            if (m.matches("\\d+")) m = "m" + m;
            return "mesa-" + m + "?quiosque=1" + (pagaInfinitePay() ? "&pagar=infinitepay" : "");
        }
        return "garcom";
    }

    private void carregar() {
        String url = prefs.getString("url", "").trim();
        if (url.isEmpty()) url = URL_LOCAL;
        int h = url.indexOf('#');
        if (h >= 0) url = url.substring(0, h);
        web.loadUrl(url + "#" + rota());
    }

    static String mime(String p) {
        p = p.toLowerCase();
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        return "application/octet-stream";
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        tratarRetorno(intent);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        // na raiz não sai do app (a maquininha é do garçom)
    }

    // ---------------------------------------------------------------- credenciais
    private boolean modoTeste() {
        return prefs.getBoolean("modoTeste", true) || prefs.getString("clientId", "").isEmpty()
                || prefs.getString("accessToken", "").isEmpty();
    }

    private static String b64(String s) {
        return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    // ---------------------------------------------------------------- pagamento
    void cobrar(final JSONObject p) {
        final String id = p.optString("id");
        final double valor = p.optDouble("valor", 0);
        final String metodo = p.optString("metodo", "cartao");
        if (modoTeste()) {
            ui.postDelayed(new Runnable() {
                public void run() {
                    try {
                        JSONObject r = new JSONObject();
                        r.put("aprovado", true);
                        r.put("metodo", metodo);
                        r.put("valor", valor);
                        r.put("nsu", String.valueOf(100000 + (int) (Math.random() * 899999)));
                        r.put("autorizacao", "TESTE");
                        r.put("bandeira", "pix".equals(metodo) ? "PIX" : "TESTE");
                        r.put("mensagem", "Aprovado (modo teste da maquininha, nada foi cobrado)");
                        devolver(id, r);
                    } catch (Exception e) { /* nada */ }
                }
            }, 1500);
            return;
        }
        try {
            long centavos = Math.round(valor * 100);
            String desc = p.optString("descricao", "Bar 24 Horas");
            if (desc.isEmpty()) desc = "Bar 24 Horas";
            String ref = p.optString("referencia", "");

            JSONObject item = new JSONObject();
            item.put("name", desc.length() > 40 ? desc.substring(0, 40) : desc);
            item.put("quantity", 1);
            item.put("sku", ref.isEmpty() ? "comanda" : ref);
            item.put("unitOfMeasure", "unidade");
            item.put("unitPrice", centavos);

            JSONObject req = new JSONObject();
            req.put("accessToken", prefs.getString("accessToken", ""));
            req.put("clientID", prefs.getString("clientId", ""));
            req.put("reference", ref.isEmpty() ? id : ref);
            req.put("email", prefs.getString("email", ""));
            req.put("installments", 0);
            req.put("items", new JSONArray().put(item));
            req.put("value", String.valueOf(centavos));
            // Cartão: sem paymentCode a própria Cielo pergunta débito/crédito na tela.
            if ("pix".equals(metodo)) req.put("paymentCode", "PIX");
            String fixo = prefs.getString("paymentCode", "").trim();
            if (!"pix".equals(metodo) && !fixo.isEmpty()) req.put("paymentCode", fixo);

            pendenteId = id;
            pendenteTipo = "pagamento";
            pendentePedido = p;
            abrirCielo("lio://payment?request=" + b64(req.toString()) + "&urlCallback=" + CALLBACK);
        } catch (ActivityNotFoundException e) {
            falha(id, metodo, valor, "O app de pagamento da Cielo não foi encontrado neste aparelho.");
        } catch (Exception e) {
            falha(id, metodo, valor, "Erro ao chamar a Cielo: " + e.getMessage());
        }
    }

    void imprimir(String texto) {
        if (modoTeste() && !prefs.getBoolean("imprimirNoTeste", true)) {
            toast("Impressão (modo teste): " + texto.length() + " caracteres");
            return;
        }
        try {
            JSONObject req = new JSONObject();
            req.put("operation", "PRINT_TEXT");
            req.put("styles", new JSONArray().put(new JSONObject()));
            req.put("value", new JSONArray().put(texto));
            pendenteTipo = "impressao";
            abrirCielo("lio://print?request=" + b64(req.toString()) + "&urlCallback=" + CALLBACK);
        } catch (ActivityNotFoundException e) {
            toast("Impressora da Cielo não encontrada neste aparelho.");
        } catch (Exception e) {
            toast("Erro ao imprimir: " + e.getMessage());
        }
    }

    private void abrirCielo(String uri) {
        Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        it.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(it);
    }

    // retorno: bar24garcom://response?response=<base64 json>&responsecode=0
    private void tratarRetorno(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        Uri u = intent.getData();
        if (!"bar24garcom".equals(u.getScheme())) return;
        String tipo = pendenteTipo;
        String id = pendenteId;
        JSONObject ped = pendentePedido;
        pendenteTipo = null;
        if ("impressao".equals(tipo)) return;
        if (id == null) return;
        pendenteId = null;
        pendentePedido = null;
        String metodo = ped != null ? ped.optString("metodo", "cartao") : "cartao";
        double valor = ped != null ? ped.optDouble("valor", 0) : 0;
        try {
            String resp = u.getQueryParameter("response");
            if (resp == null) { falha(id, metodo, valor, "A Cielo não devolveu resposta."); return; }
            String json = new String(Base64.decode(resp, Base64.DEFAULT), StandardCharsets.UTF_8);
            JSONObject o = new JSONObject(json);
            if (o.has("code") && o.has("reason")) { falha(id, metodo, valor, o.optString("reason")); return; }
            JSONArray pags = o.optJSONArray("payments");
            if (pags == null || pags.length() == 0) { falha(id, metodo, valor, "Pagamento não concluído."); return; }
            JSONObject pg = pags.getJSONObject(pags.length() - 1);
            JSONObject campos = pg.optJSONObject("paymentFields");
            JSONObject r = new JSONObject();
            r.put("aprovado", true);
            r.put("metodo", metodo);
            r.put("valor", valor);
            r.put("nsu", pg.optString("cieloCode", campos != null ? campos.optString("nsu", "") : ""));
            r.put("autorizacao", pg.optString("authCode", ""));
            r.put("bandeira", pg.optString("brand", campos != null ? campos.optString("brand", "") : ""));
            r.put("pedidoCielo", o.optString("id", ""));
            r.put("mensagem", "Aprovado na Cielo");
            devolver(id, r);
        } catch (Exception e) {
            falha(id, metodo, valor, "Resposta da Cielo inválida: " + e.getMessage());
        }
    }

    private void falha(String id, String metodo, double valor, String msg) {
        try {
            JSONObject r = new JSONObject();
            r.put("aprovado", false);
            r.put("metodo", metodo);
            r.put("valor", valor);
            r.put("mensagem", msg);
            devolver(id, r);
        } catch (Exception e) { /* nada */ }
    }

    private void devolver(final String id, final JSONObject r) {
        ui.post(new Runnable() {
            public void run() {
                web.evaluateJavascript("window.__retornoPOS && window.__retornoPOS("
                        + JSONObject.quote(id) + "," + JSONObject.quote(r.toString()) + ")", null);
            }
        });
    }

    private void toast(final String t) {
        ui.post(new Runnable() { public void run() { Toast.makeText(MainActivity.this, t, Toast.LENGTH_LONG).show(); } });
    }

    // ---------------------------------------------------------------- configurações
    void configurar() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);

        final EditText mesa = modoMesa() ? campo(box, "Número da mesa deste tablet (ex.: 5)", prefs.getString("mesa", ""), false) : null;
        if (mesa != null) mesa.setInputType(InputType.TYPE_CLASS_NUMBER);
        final EditText cid = campo(box, "Client ID (portal Cielo)", prefs.getString("clientId", ""), false);
        final EditText tok = campo(box, "Access Token (portal Cielo)", prefs.getString("accessToken", ""), true);
        final EditText mail = campo(box, "E-mail do estabelecimento", prefs.getString("email", ""), false);
        final EditText url = campo(box, "Endereço do sistema (vazio = cópia dentro do app)", prefs.getString("url", ""), false);
        final CheckBox teste = new CheckBox(this);
        teste.setText("Modo teste (não cobra de verdade)");
        teste.setChecked(prefs.getBoolean("modoTeste", true));
        box.addView(teste);

        new AlertDialog.Builder(this)
                .setTitle(modoMesa() ? "Configurar tablet da mesa" : "Configurar maquininha")
                .setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String urlAntes = prefs.getString("url", "");
                        String mesaAntes = prefs.getString("mesa", "");
                        if (mesa != null) prefs.edit().putString("mesa", mesa.getText().toString().trim()).apply();
                        prefs.edit()
                                .putString("clientId", cid.getText().toString().trim())
                                .putString("accessToken", tok.getText().toString().trim())
                                .putString("email", mail.getText().toString().trim())
                                .putString("url", url.getText().toString().trim())
                                .putBoolean("modoTeste", teste.isChecked())
                                .apply();
                        toast(modoTeste() ? "Salvo. Modo teste: nada será cobrado." : "Salvo. Cobranças vão para a Cielo.");
                        if (!urlAntes.equals(url.getText().toString().trim())
                                || (mesa != null && !mesaAntes.equals(mesa.getText().toString().trim()))) carregar();
                    }
                })
                .show();
    }

    private EditText campo(LinearLayout box, String rotulo, String valor, boolean senha) {
        TextView t = new TextView(this);
        t.setText(rotulo);
        box.addView(t);
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setText(valor);
        if (senha) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        box.addView(e);
        return e;
    }

    // ---------------------------------------------------------------- ponte com a página
    class Ponte {
        @JavascriptInterface
        public void cobrar(String json) {
            try {
                final JSONObject p = new JSONObject(json);
                ui.post(new Runnable() { public void run() { MainActivity.this.cobrar(p); } });
            } catch (Exception e) { /* json inválido */ }
        }

        @JavascriptInterface
        public void imprimir(final String texto) {
            ui.post(new Runnable() { public void run() { MainActivity.this.imprimir(texto); } });
        }

        @JavascriptInterface
        public void abrirCheckout(final String url) {
            if (!pagaInfinitePay()) return;
            ui.post(new Runnable() { public void run() { MainActivity.this.abrirCheckout(url); } });
        }

        @JavascriptInterface
        public void fecharCheckout() {
            ui.post(new Runnable() { public void run() { MainActivity.this.fecharCheckout(); } });
        }

        @JavascriptInterface
        public void configurar() {
            ui.post(new Runnable() { public void run() { MainActivity.this.configurar(); } });
        }

        @JavascriptInterface
        public String info() {
            try {
                JSONObject o = new JSONObject();
                o.put("app", "bar24-garcom");
                o.put("versao", "0.1.0");
                o.put("adquirente", "cielo");
                o.put("pagamento", pagaInfinitePay() ? "infinitepay" : "");
                o.put("modoTeste", modoTeste());
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }
    }
}
