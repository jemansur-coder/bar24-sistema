package br.com.bar24horas.garcom;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Conversa com o servidor do bar. A maquininha só PEDE: preço, total, permissão e auditoria
 * são sempre do servidor. Tokens ficam no armazenamento privado do app.
 */
final class Api {
    static final String HEADER_APARELHO = "x-aparelho-token";
    static final String HEADER_SESSAO = "x-sessao-token";

    interface Resposta {
        void ok(Object r);
        void erro(Erro e);
    }

    static final class Erro extends Exception {
        final int status;
        final String codigo;
        Erro(int status, String msg, String codigo) { super(msg); this.status = status; this.codigo = codigo; }
        boolean semRede() { return status == 0; }
    }

    private final SharedPreferences prefs;
    private final ExecutorService fila = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());
    Runnable aoPerderSessao;

    Api(SharedPreferences prefs) { this.prefs = prefs; }

    String base() {
        String b = Config.TESTE ? prefs.getString("base", "") : "";
        return b == null || b.trim().isEmpty() ? Config.SERVIDOR : b.trim();
    }

    String aparelho() { return prefs.getString("aparelho", ""); }
    String sessao() { return prefs.getString("sessao", ""); }
    void guardarAparelho(String token) { prefs.edit().putString("aparelho", token).apply(); }
    void guardarSessao(String token, JSONObject usuario) {
        prefs.edit().putString("sessao", token).putString("usuario", usuario == null ? "" : usuario.toString()).apply();
    }
    void sair() { prefs.edit().remove("sessao").remove("usuario").apply(); }
    void esquecerAparelho() { prefs.edit().remove("aparelho").remove("sessao").remove("usuario").apply(); }

    JSONObject usuario() {
        try { return new JSONObject(prefs.getString("usuario", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static String novaChave() { return UUID.randomUUID().toString(); }

    // ------------------------------------------------------------ chamadas
    void get(String caminho, Resposta r) { pedir("GET", caminho, null, r); }
    void post(String caminho, JSONObject corpo, Resposta r) { pedir("POST", caminho, corpo == null ? new JSONObject() : corpo, r); }

    void pedir(final String metodo, final String caminho, final JSONObject corpo, final Resposta r) {
        fila.execute(new Runnable() {
            public void run() {
                try {
                    final Object o = chamar(metodo, caminho, corpo);
                    ui.post(new Runnable() { public void run() { r.ok(o); } });
                } catch (final Erro e) {
                    ui.post(new Runnable() {
                        public void run() {
                            // sessão vencida ou encerrada pela gerência: volta para a tela de PIN
                            // (PIN errado de gerente também volta 401, mas com outro código: aí só mostra o erro)
                            if (e.status == 401 && "nao_autenticado".equals(e.codigo) && !sessao().isEmpty() && !caminho.startsWith("/aparelhos/") && aoPerderSessao != null) {
                                sair();
                                aoPerderSessao.run();
                                return;
                            }
                            r.erro(e);
                        }
                    });
                }
            }
        });
    }

    /** Chamada síncrona (use fora da thread da tela). */
    Object chamar(String metodo, String caminho, JSONObject corpo) throws Erro {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(base() + caminho).openConnection();
            c.setRequestMethod(metodo);
            c.setConnectTimeout(8000);
            c.setReadTimeout(20000);
            c.setUseCaches(false);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "Bar24Garcom/" + Config.VERSAO);
            if (!aparelho().isEmpty()) c.setRequestProperty(HEADER_APARELHO, aparelho());
            if (!sessao().isEmpty()) c.setRequestProperty(HEADER_SESSAO, sessao());
            if (corpo != null) {
                byte[] b = corpo.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(b.length);
                OutputStream os = c.getOutputStream();
                os.write(b);
                os.close();
            }
            int st = c.getResponseCode();
            InputStream in = st >= 400 ? c.getErrorStream() : c.getInputStream();
            String txt = in == null ? "" : ler(in);
            Object o = txt.trim().isEmpty() ? new JSONObject() : new JSONTokener(txt).nextValue();
            if (st >= 400) {
                String msg = "Erro " + st;
                String cod = "";
                if (o instanceof JSONObject) {
                    msg = ((JSONObject) o).optString("erro", ((JSONObject) o).optString("message", msg));
                    cod = ((JSONObject) o).optString("codigo", "");
                }
                throw new Erro(st, msg, cod);
            }
            return o;
        } catch (Erro e) {
            throw e;
        } catch (Exception e) {
            throw new Erro(0, "Sem conexão com o servidor. Confira a internet da maquininha.", "rede");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static String ler(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    static JSONArray lista(Object o) { return o instanceof JSONArray ? (JSONArray) o : new JSONArray(); }
    static JSONObject obj(Object o) { return o instanceof JSONObject ? (JSONObject) o : new JSONObject(); }

    void executar(Runnable r) { fila.execute(r); }
}
