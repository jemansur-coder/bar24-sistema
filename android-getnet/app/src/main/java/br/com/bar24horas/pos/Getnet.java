package br.com.bar24horas.pos;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.util.Locale;

/**
 * Cobrança na maquininha GetNet pela integração "deep link" (getnet://pagamento/v3/payment).
 * O app de pagamento da GetNet abre por cima, faz a venda e devolve o resultado em onActivityResult.
 * Conferir os nomes dos campos com a documentação "Deeplink" do portal GetNet antes da certificação.
 */
final class Getnet {
    static final int PEDIDO_PAGAMENTO = 4201;
    static final String URI_PAGAMENTO = "getnet://pagamento/v3/payment";

    private Getnet() {}

    /** tipo: "credit", "debit" ou "pix". valor em reais. */
    static Intent pagamento(double valor, String tipo, String referencia) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(URI_PAGAMENTO));
        long centavos = Math.round(valor * 100);
        i.putExtra("paymentType", tipo);
        i.putExtra("amount", String.format(Locale.US, "%012d", centavos));
        i.putExtra("callerId", referencia);
        i.putExtra("currencyPosition", "CURRENCY_BEFORE_AMOUNT");
        i.putExtra("currencyCode", "986");
        if ("credit".equals(tipo)) {
            i.putExtra("creditType", "creditMerchant");
            i.putExtra("installments", "1");
        }
        i.putExtra("allowPrintCurrentTransaction", true); // a GetNet imprime o comprovante da venda
        return i;
    }

    static boolean disponivel(Context ctx) {
        return pagamento(1, "debit", "teste").resolveActivity(ctx.getPackageManager()) != null;
    }

    /** Resultado da GetNet: result "0" = aprovado. */
    static final class Resultado {
        boolean aprovado;
        String nsu = "";
        String mensagem = "";
        String bandeira = "";
    }

    static Resultado ler(int codigo, Intent data) {
        Resultado r = new Resultado();
        Bundle b = data != null ? data.getExtras() : null;
        if (b == null) { r.mensagem = "Pagamento cancelado"; return r; }
        String result = texto(b, "result");
        r.aprovado = "0".equals(result);
        r.nsu = texto(b, "nsu");
        if (r.nsu.length() == 0) r.nsu = texto(b, "cvNumber");
        r.bandeira = texto(b, "brand");
        r.mensagem = texto(b, "resultDetails");
        if (r.mensagem.length() == 0) r.mensagem = r.aprovado ? "Aprovado" : "Pagamento não aprovado";
        return r;
    }

    private static String texto(Bundle b, String k) {
        Object v = b.get(k);
        return v == null ? "" : String.valueOf(v);
    }
}
