package io.github.kvbasawicki.dziobek;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Dzióbek – hub w WebView: Pracka, Abelo i Słowniczek w jednej aplikacji.
 * Strona huba: https://kvbasawicki.github.io/dzi-bek-app/hub/ – aktualizacje przez repo, APK bez przebudowy.
 *
 * Abelo jest podawane pod adresem huba (…/dzi-bek-app/hub/abelo/), pobierane na bieżąco
 * z https://abelopracownia.github.io/abelo-app/ – dzięki temu działa w hubie jak we własnym APK
 * (natywny wybór zdjęć, zapis eksportu, przycisk Wstecz). Bez internetu: ostatnia pobrana wersja.
 */
public class MainActivity extends Activity {

    static final String HOST = "kvbasawicki.github.io";
    static final String PATH = "/dzi-bek-app/hub/";
    static final String START_URL = "https://" + HOST + PATH;
    static final String ABELO_PREFIX = PATH + "abelo/";
    static final String ABELO_SRC = "https://abelopracownia.github.io/abelo-app/";
    static final String[] OWN_PATHS = {"/dzi-bek-app/", "/dictionary-app/"};
    static final int BAR = 0xFF0B0B0D;

    private static final int REQ_FILE = 1;
    private static final int REQ_SAVE = 2;
    private static final int REQ_IMG = 3;

    private WebView web;
    private ValueCallback<Uri[]> filePathCallback;
    private String pendingExport;
    private String pendingImgToken;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF121214);
        getWindow().setNavigationBarColor(BAR);
        web = new WebView(this);
        web.setBackgroundColor(0xFF121214);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage = dane aplikacji (Pracka, Słowniczek, Abelo)
        s.setDatabaseEnabled(true);
        s.setTextZoom(100);
        s.setSupportMultipleWindows(false);    // target=_blank trafia do shouldOverrideUrlLoading
        s.setUserAgentString(s.getUserAgentString() + " DziobekApp/2.0");
        s.setCacheMode(online() ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_CACHE_ELSE_NETWORK);

        web.addJavascriptInterface(new Bridge(), "DziobekApp");     // pasek statusu (hub)
        web.addJavascriptInterface(new AbeloBridge(), "AndroidBridge"); // jak w APK Abelo
        web.addJavascriptInterface(new SlownikBridge(), "KDApp");   // zapis eksportu Słowniczka
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(START_URL);
    }

    private boolean online() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        NetworkInfo n = cm.getActiveNetworkInfo();
        return n != null && n.isConnected();
    }

    private boolean isApp(Uri u) {
        if (u == null || !"https".equals(u.getScheme())) return false;
        String p = u.getPath() == null ? "" : u.getPath();
        if (HOST.equals(u.getHost())) {
            for (String own : OWN_PATHS) if (p.startsWith(own)) return true;
            return false;
        }
        return "abelopracownia.github.io".equals(u.getHost()) && p.startsWith("/abelo-app/");
    }

    /** Linki spoza aplikacji (Mapy, Gmail, mailto, GitHub…) otwieramy w systemie. */
    private void openExternal(String url) {
        try {
            Intent i;
            if (url.startsWith("intent:")) {
                i = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                i.addCategory(Intent.CATEGORY_BROWSABLE);
                i.setComponent(null);
                i.setSelector(null);
                try {
                    startActivity(i);
                    return;
                } catch (ActivityNotFoundException e) {
                    String fb = i.getStringExtra("browser_fallback_url");
                    if (fb != null) { openExternal(fb); return; }
                    if ("mailto".equals(i.getScheme()) || url.contains("scheme=mailto")) {
                        String rest = url.substring("intent:".length(), url.indexOf('#') > 0 ? url.indexOf('#') : url.length());
                        openExternal("mailto:" + rest);
                    }
                    return;
                }
            }
            i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    // ---------- Abelo pod adresem huba ----------

    private File abeloCache() {
        return new File(getFilesDir(), "abelo-index.html");
    }

    private WebResourceResponse abelo(Uri u) {
        String rest = u.getPath().substring(ABELO_PREFIX.length());
        if (rest.isEmpty()) rest = "index.html";
        if (rest.equals("sw.js")) return notFound();          // service worker Abelo nie jest potrzebny w hubie
        boolean index = rest.equals("index.html");
        HttpURLConnection c = null;
        try {
            String url = ABELO_SRC + rest + (index ? "?t=" + System.currentTimeMillis() : "");
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(10000);
            if (c.getResponseCode() == 200) {
                byte[] data = readAll(c.getInputStream());
                String type = c.getContentType() == null ? "application/octet-stream" : c.getContentType().split(";")[0].trim();
                if (index) {
                    String tail = new String(data, Math.max(0, data.length - 200), Math.min(200, data.length), StandardCharsets.UTF_8);
                    if (data.length > 200000 && tail.contains("</html>")) save(abeloCache(), data);
                    return html(new ByteArrayInputStream(data));
                }
                return new WebResourceResponse(type, null, new ByteArrayInputStream(data));
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.disconnect();
        }
        if (!index) return notFound();
        try {   // bez internetu: ostatnia pobrana wersja, a jeśli jej nie ma – wersja z instalacji
            File f = abeloCache();
            if (f.exists() && f.length() > 200000) return html(new FileInputStream(f));
            return html(getAssets().open("abelo.html"));
        } catch (IOException e) {
            return notFound();
        }
    }

    private static WebResourceResponse html(InputStream in) {
        return new WebResourceResponse("text/html", "UTF-8", in);
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private void save(File dst, byte[] data) {
        try {
            File tmp = new File(dst.getPath() + ".tmp");
            FileOutputStream fo = new FileOutputStream(tmp);
            fo.write(data);
            fo.close();
            if (dst.exists()) dst.delete();
            tmp.renameTo(dst);
        } catch (Exception ignored) {
        }
    }

    private class Client extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith(ABELO_PREFIX)) return abelo(u);
            return null;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (isApp(u)) return false;
            openExternal(u.toString());
            return true;
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest req, WebResourceError err) {
            if (!req.isForMainFrame()) return;
            String html = "<!DOCTYPE html><html><head><meta name=viewport content='width=device-width,initial-scale=1'>"
                    + "<style>body{margin:0;height:100vh;display:grid;place-content:center;gap:16px;text-align:center;"
                    + "background:#121214;color:#eeedf2;font:16px/1.5 system-ui,sans-serif}"
                    + "button{font:inherit;font-weight:700;border:0;border-radius:10px;padding:12px 20px;background:#7a5af0;color:#fff}</style></head>"
                    + "<body><div>Brak połączenia.<br>Pierwsze uruchomienie wymaga internetu.</div>"
                    + "<div><button onclick=\"location.href='" + START_URL + "'\">Spróbuj ponownie</button></div></body></html>";
            view.loadDataWithBaseURL(START_URL, html, "text/html", "UTF-8", START_URL);
        }
    }

    /** Wybór plików z <input type=file> – import danych i zdjęcia we wszystkich trzech aplikacjach. */
    private class Chrome extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (filePathCallback != null) filePathCallback.onReceiveValue(null);
            filePathCallback = cb;
            try {
                startActivityForResult(params.createIntent(), REQ_FILE);
            } catch (Exception e) {
                filePathCallback = null;
                return false;
            }
            return true;
        }
    }

    // ---------- mostki dla stron ----------

    /** Hub: DziobekApp.setBar(kolor, ciemny) – pasek statusu w kolorze otwartej zakładki. */
    private class Bridge {
        @JavascriptInterface
        public void setBar(final String color, final boolean dark) {
            runOnUiThread(() -> {
                try {
                    Window w = getWindow();
                    w.setStatusBarColor(Color.parseColor(color));
                    w.setNavigationBarColor(BAR);
                    View d = w.getDecorView();
                    int f = d.getSystemUiVisibility();
                    if (Build.VERSION.SDK_INT >= 23) {
                        f = dark ? f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    }
                    if (Build.VERSION.SDK_INT >= 26) f = f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    d.setSystemUiVisibility(f);
                } catch (Exception ignored) {
                }
            });
        }
    }

    /** Ten sam mostek co w APK Abelo: kopia danych, zapis eksportu, natywny wybór zdjęć. */
    private class AbeloBridge {
        private final SharedPreferences prefs = getSharedPreferences("abelo_data", MODE_PRIVATE);

        @JavascriptInterface
        public void put(String k, String v) {
            prefs.edit().putString(k, v).commit();
        }

        @JavascriptInterface
        public String getAll() {
            try {
                JSONObject o = new JSONObject();
                for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) o.put(e.getKey(), String.valueOf(e.getValue()));
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void exportText(final String name, final String text) {
            saveAs(name, text);
        }

        @JavascriptInterface
        public void pickImage(final String token) {
            runOnUiThread(() -> {
                pendingImgToken = token;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    if (token != null && token.startsWith("P:")) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, REQ_IMG);
                } catch (Exception e) {
                    sendPhoto(token, "err:" + e.getMessage());
                }
            });
        }
    }

    /** Słowniczek: KDApp.saveFile(nazwa, tekst) – zapis eksportu. */
    private class SlownikBridge {
        @JavascriptInterface
        public void saveFile(final String name, final String text) {
            saveAs(name, text);
        }
    }

    private void saveAs(final String name, final String text) {
        runOnUiThread(() -> {
            pendingExport = text;
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, name);
            try {
                startActivityForResult(i, REQ_SAVE);
            } catch (Exception e) {
                pendingExport = null;
            }
        });
    }

    // Zdjęcie dla Abelo: zmniejsza do 900 px, JPEG do 500 KB, zwraca data URL (jak w APK Abelo).
    private String processImage(Uri uri) throws Exception {
        int rot = 0;
        InputStream ei = getContentResolver().openInputStream(uri);
        try {
            if (ei != null) {
                int o = new ExifInterface(ei).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                if (o == 6) rot = 90; else if (o == 3) rot = 180; else if (o == 8) rot = 270;
            }
        } catch (Throwable ignored) {
        } finally {
            if (ei != null) try { ei.close(); } catch (Exception ignored) { }
        }
        BitmapFactory.Options bo = new BitmapFactory.Options();
        bo.inJustDecodeBounds = true;
        InputStream i1 = getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(i1, null, bo);
        if (i1 != null) i1.close();
        if (bo.outWidth <= 0 || bo.outHeight <= 0) throw new IOException("to nie jest obraz");
        int ss = 1;
        while (Math.max(bo.outWidth, bo.outHeight) / (ss * 2) >= 900) ss *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = ss;
        InputStream i2 = getContentResolver().openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(i2, null, o2);
        if (i2 != null) i2.close();
        if (bmp == null) throw new IOException("nie udało się odczytać obrazu");
        Matrix mx = new Matrix();
        float sc = Math.min(1f, 900f / Math.max(bmp.getWidth(), bmp.getHeight()));
        mx.postScale(sc, sc);
        if (rot != 0) mx.postRotate(rot);
        Bitmap out = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), mx, true);
        byte[] best = null;
        int[] qs = {85, 75, 65, 55, 45};
        for (int q : qs) {
            ByteArrayOutputStream bs = new ByteArrayOutputStream();
            Bitmap flat = Bitmap.createBitmap(out.getWidth(), out.getHeight(), Bitmap.Config.RGB_565);
            Canvas cv = new Canvas(flat);
            cv.drawColor(0xFFFFFFFF);
            cv.drawBitmap(out, 0, 0, null);
            flat.compress(Bitmap.CompressFormat.JPEG, q, bs);
            best = bs.toByteArray();
            if (best.length <= 500000) break;
        }
        return "data:image/jpeg;base64," + Base64.encodeToString(best, Base64.NO_WRAP);
    }

    private void sendPhoto(final String token, final String payload) {
        sendPhotoTry(token, payload, 0);
    }

    /** Hub przekazuje zdjęcie do Abelo (window.__hubNativePhoto → window.__nativePhoto w Abelo). */
    private void sendPhotoTry(final String token, final String payload, final int attempt) {
        runOnUiThread(() -> {
            String js = "(function(){return window.__hubNativePhoto?window.__hubNativePhoto(" + JSONObject.quote(token) + ","
                    + JSONObject.quote(payload) + "):0})()";
            web.evaluateJavascript(js, v -> {
                if (!"1".equals(v) && attempt < 15) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> sendPhotoTry(token, payload, attempt + 1), 1000);
                }
            });
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                filePathCallback = null;
            }
        } else if (requestCode == REQ_IMG) {
            final String tok = pendingImgToken;
            pendingImgToken = null;
            if (tok == null) return;
            final ArrayList<Uri> uris = new ArrayList<>();
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    for (int n = 0; n < data.getClipData().getItemCount(); n++) {
                        Uri cu = data.getClipData().getItemAt(n).getUri();
                        if (cu != null) uris.add(cu);
                    }
                } else if (data.getData() != null) {
                    uris.add(data.getData());
                }
            }
            if (uris.isEmpty()) {
                sendPhoto(tok, "cancel");
                return;
            }
            new Thread(() -> {
                for (Uri uri : uris) {
                    String r;
                    try {
                        r = processImage(uri);
                    } catch (Throwable e) {
                        r = "err:" + e;
                    }
                    sendPhoto(tok, r);
                    try { Thread.sleep(300); } catch (Exception ignored) { }
                }
            }).start();
        } else if (requestCode == REQ_SAVE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingExport != null) {
                try {
                    OutputStream os = getContentResolver().openOutputStream(data.getData());
                    os.write(pendingExport.getBytes(StandardCharsets.UTF_8));
                    os.close();
                    Toast.makeText(this, "Zapisano", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Nie udało się zapisać pliku", Toast.LENGTH_LONG).show();
                }
            }
            pendingExport = null;
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    /** Wstecz: zamyka okno w otwartej zakładce, potem wraca do Pracki, a na Prackce zamyka aplikację. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(function(){return window.__hubBack?window.__hubBack():0})()", r -> {
            if ("1".equals(r)) return;
            finish();
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.getSettings().setCacheMode(online() ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_CACHE_ELSE_NETWORK);
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }
}
