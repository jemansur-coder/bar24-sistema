package br.com.bar24horas.pos;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.getnet.posdigital.PosDigital;
import com.getnet.posdigital.info.IInfoCallback;
import com.getnet.posdigital.info.InfoResponse;
import com.getnet.posdigital.printer.AlignMode;
import com.getnet.posdigital.printer.FontFormat;
import com.getnet.posdigital.printer.IPrinterCallback;
import com.getnet.posdigital.printer.IPrinterService;
import com.getnet.posdigital.printer.PrinterStatus;

/**
 * Impressora e nº de série pelo SDK de Hardware GetNet (app/libs/libposdigital-2.1.0-release.aar).
 * O SDK conversa com o serviço com.getnet.posdigital.service, que já vem instalado na maquininha.
 * Fora da maquininha (celular comum) o registro falha e o app mostra a prévia na tela.
 */
final class GetnetSdk {
    private GetnetSdk() {}

    interface Fim { void pronto(boolean ok, String msg); }

    private static final Handler TELA = new Handler(Looper.getMainLooper());
    private static volatile boolean conectado = false;
    private static volatile String serie = "";

    static boolean presente() { return conectado; }

    static void conectar(final Context ctx) {
        try {
            PosDigital.register(ctx.getApplicationContext(), new PosDigital.BindCallback() {
                public void onError(Exception e) { conectado = false; }
                public void onConnected() { conectado = true; lerSerie(); }
                public void onDisconnected() { conectado = false; }
            });
        } catch (Throwable t) {
            conectado = false; // não é uma maquininha GetNet
        }
    }

    static void desconectar(Context ctx) {
        try { PosDigital.unregister(ctx.getApplicationContext()); } catch (Throwable t) { /* ignora */ }
        conectado = false;
    }

    private static void lerSerie() {
        try {
            PosDigital.getInstance().getInfo().info(new IInfoCallback.Stub() {
                public void onInfo(InfoResponse r) { if (r != null && r.getSerialNumber() != null) serie = r.getSerialNumber(); }
                public void onError(String msg) { /* mantém vazio */ }
            });
        } catch (Throwable t) { /* ignora */ }
    }

    static String numeroSerie() { return serie; }

    /** Imprime texto já formatado em 32 colunas. A 1ª linha sai centralizada e maior. */
    static void imprimir(Context ctx, String texto, final Fim fim) {
        try {
            IPrinterService p = PosDigital.getInstance().getPrinter();
            p.init();
            p.setGray(5);
            String[] linhas = texto.split("\n");
            for (int k = 0; k < linhas.length; k++) {
                p.defineFontFormat(k == 0 ? FontFormat.MEDIUM : FontFormat.SMALL);
                p.addText(k < 2 ? AlignMode.CENTER : AlignMode.LEFT, linhas[k].trim().length() == 0 && k < 2 ? " " : (k < 2 ? linhas[k].trim() : linhas[k]));
            }
            p.addText(AlignMode.LEFT, " ");
            p.addText(AlignMode.LEFT, " ");
            p.print(new IPrinterCallback.Stub() {
                public void onSuccess() { volta(fim, true, "Impresso"); }
                public void onError(int codigo) { volta(fim, false, erro(codigo)); }
            });
        } catch (Throwable t) {
            volta(fim, false, "Impressora indisponível: " + t.getMessage());
        }
    }

    private static void volta(final Fim fim, final boolean ok, final String msg) {
        TELA.post(new Runnable() { public void run() { fim.pronto(ok, msg); } });
    }

    static String erro(int c) {
        if (c == PrinterStatus.ERROR_NO_PAPER || c == PrinterStatus.ERROR_PAPERENDING) return "Sem papel na impressora";
        if (c == PrinterStatus.ERROR_OVERHEAT) return "Impressora superaquecida, aguarde um pouco";
        if (c == PrinterStatus.ERROR_PAPERJAM) return "Papel enroscado";
        if (c == PrinterStatus.ERROR_LOWVOL) return "Bateria fraca para imprimir";
        if (c == PrinterStatus.ERROR_LIFTHEAD) return "Tampa da impressora aberta";
        return "Erro na impressora (código " + c + ")";
    }
}
