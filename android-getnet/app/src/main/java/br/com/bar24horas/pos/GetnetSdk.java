package br.com.bar24horas.pos;

import android.content.Context;

/**
 * Impressora e nº de série pelo SDK de Hardware GetNet (libposdigital .aar, baixado no portal GetNet).
 * Enquanto o .aar não estiver em app/libs/, o app mostra o comprovante na tela (modo teste).
 * Ao receber o .aar: implemente imprimir() e numeroSerie() com as classes do SDK
 * (PosDigital.register / getPrinter() / getInfo()) seguindo o exemplo do próprio portal.
 */
final class GetnetSdk {
    private GetnetSdk() {}

    static boolean presente() {
        try { Class.forName("com.getnet.posdigital.PosDigital"); return true; } catch (Throwable t) { return false; }
    }

    interface Fim { void pronto(boolean ok, String msg); }

    static void conectar(Context ctx) { /* PosDigital.register(ctx, callback) quando o SDK estiver no projeto */ }

    static void imprimir(Context ctx, String texto, Fim fim) {
        fim.pronto(false, "SDK GetNet ainda não incluído nesta versão");
    }

    static String numeroSerie() { return ""; }
}
