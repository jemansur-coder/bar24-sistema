package br.com.bar24horas.pos;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Conversa com o servidor do sistema (as mesmas regras do caixa, cozinha e tablets). */
class Api {
    interface Retorno { void ok(JSONObject r); void erro(String msg); }

    private static final ExecutorService FILA = Executors.newSingleThreadExecutor();
    private static final Handler TELA = new Handler(Looper.getMainLooper());

    String base = "";
    String chave = "";

    void get(final String caminho, final Retorno r) { chamar("GET", caminho, null, r); }
    void post(final String caminho, final JSONObject corpo, final Retorno r) { chamar("POST", caminho, corpo, r); }

    /** Executa uma regra do sistema no servidor (ex.: addItem, enviar, receberNaMaquininha). */
    void acao(String acao, String operador, JSONArray args, Retorno r) {
        try {
            JSONObject b = new JSONObject();
            b.put("acao", acao);
            b.put("args", args);
            b.put("operador", operador);
            b.put("origem", "maquininha");
            post("/api/acao", b, r);
        } catch (Exception e) { r.erro(e.getMessage()); }
    }

    private void chamar(final String metodo, final String caminho, final JSONObject corpo, final Retorno r) {
        final String url = base.replaceAll("/+$", "") + caminho;
        FILA.execute(new Runnable() { public void run() {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setRequestMethod(metodo);
                c.setConnectTimeout(8000);
                c.setReadTimeout(12000);
                c.setRequestProperty("Accept", "application/json");
                if (chave != null && chave.length() > 0) c.setRequestProperty("x-bar24-chave", chave);
                if (corpo != null) {
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    OutputStream o = c.getOutputStream();
                    o.write(corpo.toString().getBytes("UTF-8"));
                    o.close();
                }
                int st = c.getResponseCode();
                InputStream in = st >= 400 ? c.getErrorStream() : c.getInputStream();
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[8192]; int n;
                while (in != null && (n = in.read(b)) > 0) buf.write(b, 0, n);
                String txt = buf.toString("UTF-8");
                final JSONObject j = txt.trim().startsWith("{") ? new JSONObject(txt) : new JSONObject();
                if (st >= 400) {
                    final String msg = j.optString("mensagem", st == 401 ? "Chave do bar inválida" : "Erro " + st + " no servidor");
                    TELA.post(new Runnable() { public void run() { r.erro(msg); } });
                } else {
                    TELA.post(new Runnable() { public void run() { r.ok(j); } });
                }
            } catch (final Exception e) {
                TELA.post(new Runnable() { public void run() { r.erro("Sem conexão com o sistema. Confira a internet da maquininha."); } });
            } finally {
                if (c != null) c.disconnect();
            }
        } });
    }
}
