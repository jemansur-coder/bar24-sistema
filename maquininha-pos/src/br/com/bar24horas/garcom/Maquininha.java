package br.com.bar24horas.garcom;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Cobrança na maquininha pela API de Pagamento do POS (deeplink getnet://pagamento/v3/payment) e
 * conferência pela Consulta Status (getnet://pagamento/v1/checkstatus). O app de Pagamento do terminal
 * cuida de toda a venda e imprime os comprovantes (não usamos allowPrintCurrentTransaction).
 *
 * Regra de segurança do dinheiro: ANTES de abrir o Pagamento, a cobrança fica gravada no aparelho com um
 * callerId único (o mesmo valor é a chave que o servidor usa para não registrar duas vezes). Se o app cair,
 * a internet faltar ou o Pagamento não devolver resposta, a cobrança continua aqui e é conferida pela
 * Consulta Status com esse callerId — nada se perde e nada é registrado em dobro.
 */
final class Maquininha {
    static final int PEDIDO_PAGAMENTO = 4201;
    static final int PEDIDO_CONSULTA = 4202;
    static final String URI_PAGAMENTO = "getnet://pagamento/v3/payment";
    static final String URI_CONSULTA = "getnet://pagamento/v1/checkstatus";

    interface Aviso {
        /** Pagamento aprovado E registrado no servidor. */
        void registrado(JSONObject comanda, String mensagem);
        /** Recusado/cancelado (nada foi cobrado) ou aviso simples. */
        void naoCobrado(String motivo);
        /** Aprovado na maquininha mas ainda falta registrar (sem internet ou o servidor recusou). */
        void pendente(String mensagem);
    }

    private final Activity act;
    private final Api api;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    Aviso aviso;

    Maquininha(Activity act, Api api, SharedPreferences prefs) {
        this.act = act;
        this.api = api;
        this.prefs = prefs;
    }

    boolean simulando() { return Config.TESTE && prefs.getBoolean("simular", false); }

    /** O app de Pagamento do terminal está instalado (ou a versão de teste está simulando). */
    boolean pronta() {
        if (simulando()) return true;
        try {
            return new Intent(Intent.ACTION_VIEW, Uri.parse(URI_PAGAMENTO)).resolveActivity(act.getPackageManager()) != null;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------ cobrança em andamento (gravada no aparelho)
    JSONObject emAndamento() {
        String s = prefs.getString("cobranca", "");
        if (s == null || s.isEmpty()) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }

    private void gravar(JSONObject c) { prefs.edit().putString("cobranca", c == null ? "" : c.toString()).commit(); }

    JSONArray pendencias() {
        try { return new JSONArray(prefs.getString("pendencias", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private void guardarPendencias(JSONArray a) { prefs.edit().putString("pendencias", a.toString()).commit(); }

    /** metodo: "credito", "debito" ou "pix". valor em centavos. */
    void cobrar(JSONObject comanda, String metodo, long valor) {
        JSONObject atual = emAndamento();
        if (atual != null) { aviso.naoCobrado("Há uma cobrança da comanda " + atual.optInt("numero") + " sem resposta. Resolva ela antes."); return; }
        if (!pronta()) { aviso.naoCobrado("O app de Pagamento não foi encontrado neste aparelho. Use a maquininha do bar."); return; }
        try {
            String chave = Api.novaChave(); // UUID de 36 caracteres: vale como callerId (até 50)
            JSONObject c = new JSONObject();
            c.put("chave", chave);
            c.put("comanda_id", comanda.getString("id"));
            c.put("numero", comanda.optInt("numero"));
            c.put("mesa", comanda.optString("mesa_nome", ""));
            c.put("metodo", metodo);
            c.put("valor_centavos", valor);
            c.put("referencia", "B24-" + comanda.optInt("numero") + "-" + chave.substring(0, 8));
            c.put("fase", "na_maquininha");
            c.put("criado_em", System.currentTimeMillis());
            gravar(c);

            if (simulando()) { simular(c); return; }

            Bundle b = new Bundle();
            b.putString("paymentType", "pix".equals(metodo) ? "pix" : "debito".equals(metodo) ? "debit" : "credit");
            b.putString("amount", String.format(Locale.US, "%012d", valor));
            b.putString("callerId", chave);
            b.putString("orderId", c.getString("referencia"));
            b.putString("currencyPosition", "CURRENCY_BEFORE_AMOUNT");
            b.putString("currencyCode", "986");
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(URI_PAGAMENTO));
            it.putExtras(b);
            act.startActivityForResult(it, PEDIDO_PAGAMENTO);
        } catch (ActivityNotFoundException e) {
            gravar(null);
            aviso.naoCobrado("O app de Pagamento não foi encontrado neste aparelho.");
        } catch (Exception e) {
            gravar(null);
            aviso.naoCobrado("Não consegui abrir o pagamento: " + e.getMessage());
        }
    }

    /** Pergunta ao app de Pagamento o resultado da cobrança em andamento (pelo callerId). */
    boolean consultar() {
        JSONObject c = emAndamento();
        if (c == null) return false;
        if (simulando()) { simular(c); return true; }
        try {
            c.put("fase", "consultando");
            c.put("consultas", c.optInt("consultas") + 1);
            gravar(c);
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(URI_CONSULTA));
            it.putExtra("callerId", c.getString("chave"));
            it.putExtra("allowPrintCurrentTransaction", "false");
            act.startActivityForResult(it, PEDIDO_CONSULTA);
            return true;
        } catch (Exception e) {
            voltarParaConferencia(c);
            return false;
        }
    }

    private void voltarParaConferencia(JSONObject c) {
        try { c.put("fase", "sem_resposta"); gravar(c); } catch (Exception x) { /* nada */ }
    }

    private void simular(final JSONObject c) {
        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    c.put("fase", "aprovado");
                    c.put("nsu", String.valueOf(100000 + (int) (Math.random() * 899999)));
                    c.put("autorizacao", "SIM" + (int) (Math.random() * 999));
                    c.put("bandeira", "SIMULADO");
                    gravar(c);
                    registrar(c);
                } catch (Exception e) { /* nada */ }
            }
        }, 1200);
    }

    // ------------------------------------------------------------ volta do app de Pagamento
    /** Chamado pelo onActivityResult. Devolve true se era nosso. */
    boolean tratarResultado(int pedido, int resultCode, Intent data) {
        if (pedido != PEDIDO_PAGAMENTO && pedido != PEDIDO_CONSULTA) return false;
        JSONObject c = emAndamento();
        if (c == null) return true;
        String fase = c.optString("fase");
        if (!"na_maquininha".equals(fase) && !"consultando".equals(fase)) return true;
        Bundle b = data == null ? null : data.getExtras();
        String result = b == null ? "" : texto(b, "result");
        String callerId = b == null ? "" : texto(b, "callerId");
        boolean consulta = pedido == PEDIDO_CONSULTA;
        try {
            if (result.isEmpty()) {
                // sem resposta (ex.: o app de Pagamento fechou): pergunta pela Consulta Status uma vez
                if (!consulta && c.optInt("consultas") == 0) { consultar(); return true; }
                voltarParaConferencia(c);
                aviso.pendente("A maquininha não devolveu o resultado da cobrança de " + Ui.brl(c.optLong("valor_centavos")) + ". Confira no aparelho.");
                return true;
            }
            if (!callerId.isEmpty() && !callerId.equals(c.optString("chave"))) {
                voltarParaConferencia(c);
                aviso.pendente("A resposta da maquininha é de outra cobrança. Confira antes de cobrar de novo.");
                return true;
            }
            if ("0".equals(result)) {
                String nsu = texto(b, "nsu");
                if (nsu.length() < 3) nsu = texto(b, "cvNumber");
                if (nsu.length() < 3) nsu = texto(b, "nsuLocal");
                String aut = texto(b, "authorizationCode");
                if (aut.length() < 3) aut = texto(b, "nsuLocal");
                if (aut.length() < 3) aut = nsu;
                if (nsu.length() < 3) nsu = c.optString("referencia");
                if (aut.length() < 3) aut = c.optString("referencia");
                c.put("fase", "aprovado");
                c.put("nsu", corta(nsu));
                c.put("autorizacao", corta(aut));
                c.put("bandeira", corta(texto(b, "brand")));
                gravar(c);
                registrar(c);
                return true;
            }
            if ("5".equals(result)) {
                // Pix ainda sem resposta final: fica guardado para consultar de novo
                voltarParaConferencia(c);
                aviso.pendente("O Pix de " + Ui.brl(c.optLong("valor_centavos")) + " ainda está pendente. Quando o cliente pagar, toque em \"Consultar de novo\".");
                return true;
            }
            String det = texto(b, "resultDetails");
            if (consulta) {
                // a Consulta Status não achou transação aprovada com esse callerId: não foi cobrado
                gravar(null);
                aviso.naoCobrado("A maquininha confirmou que a cobrança não foi aprovada" + (det.isEmpty() ? "." : ": " + det));
                return true;
            }
            gravar(null);
            aviso.naoCobrado("1".equals(result) ? "Pagamento negado" + (det.isEmpty() ? "." : ": " + det)
                    : "2".equals(result) ? "Pagamento cancelado."
                    : "Pagamento não concluído" + (det.isEmpty() ? "." : ": " + det));
        } catch (Exception e) {
            // resposta estranha: NÃO apagamos a cobrança. O garçom confere.
            voltarParaConferencia(c);
            aviso.pendente("A resposta da maquininha veio incompleta. Confira a cobrança antes de cobrar de novo.");
        }
        return true;
    }

    /** Cobrança que voltou sem resultado e espera o garçom conferir (ou já passou do tempo). */
    boolean semResposta() {
        JSONObject c = emAndamento();
        return c != null && ("sem_resposta".equals(c.optString("fase"))
                || (("na_maquininha".equals(c.optString("fase")) || "consultando".equals(c.optString("fase")))
                    && System.currentTimeMillis() - c.optLong("criado_em") > 10 * 60 * 1000L));
    }

    private static String texto(Bundle b, String k) {
        Object v = b.get(k);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String corta(String s) { return s.length() > 40 ? s.substring(0, 40) : s; }

    // ------------------------------------------------------------ impressão (SDK de Hardware)
    void imprimir(String texto) {
        if (simulando() || !GetnetSdk.presente()) {
            ((MainActivity) act).previaImpressao(texto);
            return;
        }
        GetnetSdk.imprimir(texto, new GetnetSdk.Fim() {
            public void pronto(boolean ok, String msg) { if (!ok) aviso.naoCobrado(msg); }
        });
    }

    /** Garçom conferiu no aparelho que NÃO cobrou. */
    void descartarSemCobranca() { gravar(null); }

    /** Garçom conferiu no comprovante que foi aprovado e copiou CV/NSU e autorização. */
    void aprovadoManual(String nsu, String aut) {
        JSONObject c = emAndamento();
        if (c == null) return;
        try {
            c.put("fase", "aprovado");
            c.put("nsu", corta(nsu.trim()));
            c.put("autorizacao", corta(aut.trim()));
            c.put("bandeira", "");
            gravar(c);
            registrar(c);
        } catch (Exception e) { /* nada */ }
    }

    // ------------------------------------------------------------ registrar no servidor
    void registrar(final JSONObject c) {
        try {
            JSONObject corpo = new JSONObject();
            corpo.put("metodo", "pix".equals(c.optString("metodo")) ? "pix" : "cartao");
            corpo.put("valor_centavos", c.getLong("valor_centavos"));
            corpo.put("nsu", c.getString("nsu"));
            corpo.put("autorizacao", c.getString("autorizacao"));
            if (!"pix".equals(c.optString("metodo")) && !c.optString("bandeira").isEmpty()) corpo.put("bandeira", c.optString("bandeira"));
            corpo.put("chave", c.getString("chave"));
            api.post("/comandas/" + c.getString("comanda_id") + "/pagamentos", corpo, new Api.Resposta() {
                public void ok(Object r) {
                    gravar(null);
                    JSONObject o = Api.obj(r);
                    aviso.registrado(o.optJSONObject("comanda"), "Pagamento de " + Ui.brl(c.optLong("valor_centavos")) + " aprovado e registrado.");
                }
                public void erro(Api.Erro e) {
                    if (e.semRede() || e.status >= 500 || e.status == 429 || e.status == 401) {
                        aviso.pendente("Aprovado na maquininha, mas ainda não registrado no sistema (" + e.getMessage() + "). Vou tentar de novo sozinho.");
                        return;
                    }
                    // o servidor recusou (ex.: a comanda já foi paga por outro aparelho): o dinheiro entrou e
                    // precisa de alguém do caixa/gerência. Fica na lista de pendências da maquininha.
                    try {
                        c.put("erro", e.getMessage());
                        JSONArray p = pendencias();
                        p.put(c);
                        guardarPendencias(p);
                    } catch (Exception x) { /* nada */ }
                    gravar(null);
                    aviso.pendente("ATENÇÃO: a maquininha cobrou " + Ui.brl(c.optLong("valor_centavos")) + " mas o sistema recusou: " + e.getMessage() + ". Chame o gerente.");
                }
            });
        } catch (Exception e) {
            aviso.pendente("Erro ao registrar o pagamento: " + e.getMessage());
        }
    }

    /** Tenta de novo o que ficou aprovado e sem registro (chamado de tempos em tempos). */
    void tentarDeNovo() {
        JSONObject c = emAndamento();
        if (c != null && "aprovado".equals(c.optString("fase"))) registrar(c);
    }

    void tentarPendencia(int i) {
        JSONArray p = pendencias();
        JSONArray resto = new JSONArray();
        JSONObject alvo = null;
        for (int k = 0; k < p.length(); k++) {
            if (k == i) alvo = p.optJSONObject(k); else resto.put(p.opt(k));
        }
        if (alvo == null) return;
        if (emAndamento() != null) { aviso.naoCobrado("Termine a cobrança em andamento antes."); return; }
        guardarPendencias(resto);
        gravar(alvo);
        registrar(alvo);
    }

    void dispensarPendencia(int i) {
        JSONArray p = pendencias();
        JSONArray resto = new JSONArray();
        for (int k = 0; k < p.length(); k++) if (k != i) resto.put(p.opt(k));
        guardarPendencias(resto);
    }
}
