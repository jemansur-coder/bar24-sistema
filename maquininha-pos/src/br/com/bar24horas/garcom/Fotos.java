package br.com.bar24horas.garcom;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Fotos reais dos produtos (as que a gerência enviou). Ficam em memória para não baixar de novo. */
final class Fotos {
    private final Api api;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    Fotos(Api api) { this.api = api; }

    void carregar(final ImageView alvo, String produtoId, int versao) {
        final String url = api.base() + "/fotos/" + produtoId + "?v=" + versao;
        alvo.setTag(url);
        Bitmap b = cache.get(url);
        if (b != null) { alvo.setImageBitmap(b); return; }
        api.executar(new Runnable() {
            public void run() {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(15000);
                    InputStream in = c.getInputStream();
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 2; // 480 px viram 240 px: sobra para a tela da maquininha
                    final Bitmap bm = BitmapFactory.decodeStream(in, null, o);
                    in.close();
                    if (bm == null) return;
                    cache.put(url, bm);
                    ui.post(new Runnable() {
                        public void run() { if (url.equals(alvo.getTag())) alvo.setImageBitmap(bm); }
                    });
                } catch (Exception e) {
                    // sem foto: fica a cor da categoria
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        });
    }
}
