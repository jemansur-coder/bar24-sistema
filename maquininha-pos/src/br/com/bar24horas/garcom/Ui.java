package br.com.bar24horas.garcom;

import android.content.Context;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Cores e peças de tela (1.6.0: visual novo, mais escuro, botões em degradê amarelo e toque com onda). */
final class Ui {
    static final int BG = 0xFF0B0B0C, BG2 = 0xFF141416, CARD = 0xFF18181B, CARD2 = 0xFF222226, LINE = 0xFF26262B, LINE2 = 0xFF34343A;
    static final int TEXT = 0xFFF4F4F5, MUTED = 0xFFA1A1AA, ACCENT = 0xFFFFC21A, INK = 0xFF111214, ACCENT_SOFT = 0xFF2A2108;
    static final int OK = 0xFF34C77B, OK_SOFT = 0xFF0F2A1C, OK_TEXT = 0xFF4ADE80, WARN = 0xFFFF9F1C, BAD = 0xFFFF5A5F, BAD_SOFT = 0xFF2B1416;
    static final int BAD_TEXT = 0xFFFF8A8E, INFO_SOFT = 0xFF0E2236, INFO_TEXT = 0xFF7CC0FF;

    static final int PRIMARIO = 0, NORMAL = 1, PERIGO = 2, SUCESSO = 3, FANTASMA = 4;

    private static Context ctx;
    private static float d = 1f;

    private Ui() {}

    static void iniciar(Context c) {
        ctx = c;
        d = c.getResources().getDisplayMetrics().density;
    }

    static int dp(float v) { return Math.round(v * d); }

    static GradientDrawable fundo(int cor, float raio, int borda, int corBorda) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(raio));
        if (borda > 0) g.setStroke(dp(borda), corBorda);
        return g;
    }

    /** Degradê do amarelo do 24 Horas (botão principal e chips ligados). */
    static GradientDrawable degrade(float raio) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] { 0xFFFFD54A, ACCENT, 0xFFFF9F0A });
        g.setCornerRadius(dp(raio));
        return g;
    }

    /** Fundo com a "onda" do toque por cima. */
    static Drawable comToque(Drawable fundo, int corOnda) {
        return new RippleDrawable(ColorStateList.valueOf(corOnda), fundo, null);
    }

    static TextView texto(String s, float sp, int cor, boolean negrito) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(cor);
        if (negrito) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView titulo(String s) { return texto(s, 22, TEXT, true); }
    static TextView secao(String s) { TextView t = texto(s, 17, TEXT, true); t.setPadding(0, dp(14), 0, dp(6)); return t; }
    static TextView pequeno(String s, int cor) { return texto(s, 13, cor, false); }

    /** Botão no estilo do protótipo (cantos arredondados, altura boa para o dedo). */
    static TextView botao(String s, int estilo) {
        TextView b = texto(s, 16, TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        b.setClickable(true);
        b.setFocusable(true);
        estilo(b, estilo);
        return b;
    }

    static void estilo(TextView b, int estilo) {
        switch (estilo) {
            case PRIMARIO: b.setBackground(comToque(degrade(16), 0x55000000)); b.setTextColor(INK); b.setElevation(dp(3)); break;
            case PERIGO: b.setBackground(comToque(fundo(BAD_SOFT, 16, 1, BAD), 0x33FF5A5F)); b.setTextColor(BAD_TEXT); break;
            case SUCESSO: b.setBackground(comToque(fundo(OK, 16, 0, 0), 0x55000000)); b.setTextColor(0xFF06140C); break;
            case FANTASMA: b.setBackground(comToque(fundo(0x00000000, 14, 1, LINE2), 0x33FFFFFF)); b.setTextColor(TEXT); break;
            default: b.setBackground(comToque(fundo(CARD2, 16, 1, LINE2), 0x33FFC21A)); b.setTextColor(TEXT); break;
        }
    }

    static TextView botaoPequeno(String s, int estilo) {
        TextView b = botao(s, estilo);
        b.setTextSize(14);
        b.setMinHeight(dp(38));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        return b;
    }

    static void habilitar(View v, boolean sim) {
        v.setEnabled(sim);
        v.setClickable(sim);
        v.setAlpha(sim ? 1f : 0.4f);
    }

    static TextView chip(String s, boolean on) {
        TextView c = texto(s, 15, on ? INK : TEXT, true);
        c.setGravity(Gravity.CENTER);
        c.setMinHeight(dp(40));
        c.setPadding(dp(16), dp(6), dp(16), dp(6));
        c.setBackground(comToque(on ? degrade(22) : fundo(CARD2, 22, 1, LINE2), on ? 0x55000000 : 0x33FFC21A));
        c.setClickable(true);
        return c;
    }

    static LinearLayout col() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout linha() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(int corBorda) {
        LinearLayout c = col();
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF1C1C20, CARD });
        g.setCornerRadius(dp(20));
        g.setStroke(dp(1), corBorda == 0 ? LINE : corBorda);
        c.setBackground(g);
        return c;
    }

    static HorizontalScrollView rolarLado(View dentro) {
        HorizontalScrollView h = new HorizontalScrollView(ctx);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(dentro);
        return h;
    }

    static EditText campo(String dica, boolean numerico) {
        EditText e = new EditText(ctx);
        e.setHint(dica);
        e.setSingleLine(true);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(17);
        e.setBackground(fundo(BG2, 14, 1, LINE2));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (numerico) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    static TextView faixa(String s, int tipo) {
        TextView t = texto(s, 14, tipo == BAD ? BAD_TEXT : tipo == OK ? OK_TEXT : tipo == ACCENT ? ACCENT : INFO_TEXT, false);
        int fundo = tipo == BAD ? BAD_SOFT : tipo == OK ? OK_SOFT : tipo == ACCENT ? ACCENT_SOFT : INFO_SOFT;
        t.setBackground(fundo(fundo, 12, 0, 0));
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        return t;
    }

    /** Linha "rótulo ........ valor". */
    static LinearLayout par(String rotulo, String valor, int corValor, boolean forte) {
        LinearLayout l = linha();
        TextView a = texto(rotulo, forte ? 16 : 14, forte ? TEXT : MUTED, forte);
        l.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView b = texto(valor, forte ? 22 : 14, corValor, forte);
        l.addView(b);
        l.setPadding(0, dp(3), 0, dp(3));
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    static LinearLayout.LayoutParams lpPeso(float peso) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, peso);
    }

    static LinearLayout.LayoutParams margem(int topo) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topo);
        return p;
    }

    static View espaco(int largura) {
        View v = new View(ctx);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(largura), dp(largura)));
        return v;
    }

    static void limitar(TextView t, int linhas) {
        t.setMaxLines(linhas);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    // ------------------------------------------------------------ dinheiro e tempo
    static String brl(long centavos) {
        boolean neg = centavos < 0;
        long c = Math.abs(centavos);
        String inteiro = String.valueOf(c / 100);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < inteiro.length(); i++) {
            if (i > 0 && (inteiro.length() - i) % 3 == 0) sb.append('.');
            sb.append(inteiro.charAt(i));
        }
        long cent = c % 100;
        return (neg ? "-" : "") + "R$ " + sb + "," + (cent < 10 ? "0" : "") + cent;
    }

    /** "12,50" ou "12.5" → 1250 centavos (-1 se inválido). */
    static long centavos(String s) {
        if (s == null) return -1;
        String t = s.trim().replace("R$", "").replace(" ", "");
        if (t.isEmpty()) return -1;
        if (t.contains(",")) t = t.replace(".", "").replace(',', '.');
        try { return Math.round(Double.parseDouble(t) * 100); } catch (NumberFormatException e) { return -1; }
    }

    static String reais(long centavos) {
        long c = Math.abs(centavos);
        long cent = c % 100;
        return (c / 100) + "," + (cent < 10 ? "0" : "") + cent;
    }

    static long instante(String iso) {
        if (iso == null || iso.length() < 19) return 0;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date dt = f.parse(iso.substring(0, 19));
            return dt == null ? 0 : dt.getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static String desde(String iso) {
        long t = instante(iso);
        if (t == 0) return "";
        long min = Math.max(0, (System.currentTimeMillis() - t) / 60000);
        if (min < 60) return min + " min";
        return (min / 60) + " h " + (min % 60) + " min";
    }
}
