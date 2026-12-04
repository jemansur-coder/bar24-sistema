package br.com.bar24horas.garcom;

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

import java.text.Normalizer;

/**
 * SDK de Hardware do POS (libs/libposdigital-*.aar): impressora e número de série do terminal.
 * O register é feito na thread principal, no onCreate da tela; no onError reconecta até 3 vezes
 * (recomendação da documentação). Fora do terminal (celular comum) o SDK não conecta e o app mostra
 * a impressão como prévia na tela.
 */
final class GetnetSdk {
    private GetnetSdk() {}

    interface Fim { void pronto(boolean ok, String msg); }

    private static final Handler TELA = new Handler(Looper.getMainLooper());
    private static volatile boolean conectado = false;
    private static volatile String serie = "";
    private static volatile String versaoSdk = "";
    private static int tentativas = 0;
    private static Runnable aoLerSerie;

    static boolean presente() {
        try { return conectado && PosDigital.getInstance().isInitiated(); } catch (Throwable t) { return false; }
    }

    static String numeroSerie() { return serie; }
    static String versaoSdk() { return versaoSdk; }

    /** Avisado (na thread da tela) quando o nº de série chegar. */
    static void quandoTiverSerie(Runnable r) { aoLerSerie = r; if (!serie.isEmpty() && r != null) r.run(); }

    static void conectar(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        try {
            PosDigital.register(app, new PosDigital.BindCallback() {
                public void onError(Exception e) {
                    conectado = false;
                    try { if (PosDigital.getInstance().isInitiated()) PosDigital.unregister(app); } catch (Throwable t) { /* nada */ }
                    if (++tentativas <= 3) TELA.postDelayed(new Runnable() { public void run() { conectar(app); } }, 1500L * tentativas);
                }
                public void onConnected() { conectado = true; tentativas = 0; lerInfo(); }
                public void onDisconnected() { conectado = false; }
            });
        } catch (Throwable t) {
            conectado = false; // não é um terminal com o serviço do POS
        }
    }

    static void desconectar(Context ctx) {
        try { if (PosDigital.getInstance().isInitiated()) PosDigital.unregister(ctx.getApplicationContext()); } catch (Throwable t) { /* nada */ }
        conectado = false;
    }

    private static void lerInfo() {
        try {
            PosDigital.getInstance().getInfo().info(new IInfoCallback.Stub() {
                public void onInfo(InfoResponse r) {
                    if (r == null) return;
                    if (r.getSerialNumber() != null) serie = r.getSerialNumber().trim();
                    if (r.getSdkVersion() != null) versaoSdk = r.getSdkVersion();
                    TELA.post(new Runnable() { public void run() { if (aoLerSerie != null && !serie.isEmpty()) aoLerSerie.run(); } });
                }
                public void onError(String msg) { /* mantém vazio */ }
            });
        } catch (Throwable t) { /* nada */ }
    }

    /** A impressora não imprime acentos: tira os acentos e troca o que não for ASCII. */
    static String semAcento(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('–', '-').replace('—', '-').replace('·', '-').replace('×', 'x').replaceAll("[^\\x20-\\x7E\\n]", "");
    }

    /** Imprime o texto já formatado em 32 colunas (fonte MEDIUM). As 2 primeiras linhas saem centralizadas. */
    static void imprimir(String texto, final Fim fim) {
        if (!presente()) { volta(fim, false, "Impressora indisponível. Tente de novo em alguns segundos."); return; }
        try {
            IPrinterService p = PosDigital.getInstance().getPrinter();
            p.init();
            p.setGray(5);
            p.defineFontFormat(FontFormat.MEDIUM);
            String[] linhas = semAcento(texto).replaceAll("\\n+$", "").split("\n");
            for (int k = 0; k < linhas.length; k++) {
                String l = linhas[k];
                if (k < 2) p.addText(AlignMode.CENTER, l.trim().isEmpty() ? " " : l.trim());
                else p.addText(AlignMode.LEFT, l.isEmpty() ? " " : l);
            }
            p.printAndRemovePaper(new IPrinterCallback.Stub() {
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
