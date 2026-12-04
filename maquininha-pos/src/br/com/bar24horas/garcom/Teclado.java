package br.com.bar24horas.garcom;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Teclado numérico grande para PIN (mesmo do protótipo). O PIN nunca fica guardado no aparelho. */
final class Teclado extends LinearLayout {
    interface Ok { void pin(String pin); }

    private final StringBuilder valor = new StringBuilder();
    private final TextView visor;
    private final TextView ok;

    Teclado(Context c, String rotuloOk, final Ok aoOk) {
        super(c);
        setOrientation(VERTICAL);
        visor = Ui.texto("", 30, Ui.TEXT, true);
        visor.setGravity(Gravity.CENTER);
        visor.setLetterSpacing(0.3f);
        visor.setMinHeight(Ui.dp(56));
        visor.setBackground(Ui.fundo(Ui.BG2, 14, 1, Ui.LINE2));
        addView(visor, Ui.margem(0));
        // botão de confirmar logo abaixo do visor: aparece mesmo em tela pequena (celular de teste)
        ok = Ui.botao(rotuloOk, Ui.PRIMARIO);
        ok.setMinHeight(Ui.dp(54));
        addView(ok, Ui.margem(8));
        String[][] teclas = { {"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", "⌫"} };
        for (String[] l : teclas) {
            LinearLayout row = Ui.linha();
            for (final String t : l) {
                if (t.isEmpty()) { row.addView(new View(c), Ui.lpPeso(1)); continue; }
                TextView b = Ui.botao(t, Ui.NORMAL);
                b.setTextSize(24);
                b.setMinHeight(Ui.dp(58));
                b.setOnClickListener(new OnClickListener() {
                    public void onClick(View v) {
                        if ("⌫".equals(t)) { if (valor.length() > 0) valor.deleteCharAt(valor.length() - 1); }
                        else if (valor.length() < 8) valor.append(t);
                        mostrar();
                    }
                });
                LinearLayout.LayoutParams p = Ui.lpPeso(1);
                p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
                row.addView(b, p);
            }
            addView(row, Ui.margem(4));
        }
        ok.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (valor.length() < 4) return;
                String pin = valor.toString();
                limpar();
                aoOk.pin(pin);
            }
        });
        mostrar();
    }

    void limpar() { valor.setLength(0); mostrar(); }

    private void mostrar() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < valor.length(); i++) s.append('•');
        visor.setText(s.length() == 0 ? "Digite o PIN" : s.toString());
        visor.setTextSize(s.length() == 0 ? 18 : 30);
        Ui.habilitar(ok, valor.length() >= 4);
    }
}
