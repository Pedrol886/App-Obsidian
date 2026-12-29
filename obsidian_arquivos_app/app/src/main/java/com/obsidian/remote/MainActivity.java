package com.obsidian.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.app.DownloadManager;
import android.net.Uri;
import android.os.Environment;
import android.webkit.ValueCallback;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.Toast;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;
    private TextToSpeech voz;
    private ValueCallback<Uri[]> escolha;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        voz = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) voz.setLanguage(new Locale("pt", "BR")); });
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> volta, FileChooserParams p) {
                if (escolha != null) escolha.onReceiveValue(null);
                escolha = volta;
                startActivityForResult(p.createIntent(), 2);
                return true;
            }
        });
        web.addJavascriptInterface(new Ponte(), "Android");
        setContentView(web);
        String url = getPreferences(MODE_PRIVATE).getString("url", "");
        if (url.isEmpty()) pedirEndereco(); else web.loadUrl(url);
    }

    private static String simples(String t) {
        return Normalizer.normalize(t.toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9 ]", "").trim();
    }

    public class Ponte {
        @JavascriptInterface
        public void baixar(String rota, String codigo, String nome) {
            Uri base = Uri.parse(getPreferences(MODE_PRIVATE).getString("url", ""));
            DownloadManager.Request r = new DownloadManager.Request(
                    Uri.parse(base.getScheme() + "://" + base.getEncodedAuthority() + rota));
            r.addRequestHeader("X-Codigo", codigo);
            r.setTitle(nome);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nome);
            ((DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
        }

        @JavascriptInterface
        public void ouvir() {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
                try { startActivityForResult(i, 1); }
                catch (Exception e) { Toast.makeText(MainActivity.this, "Sem reconhecimento de voz", Toast.LENGTH_LONG).show(); }
            });
        }

        @JavascriptInterface
        public void falar(String texto) { voz.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "r"); }

        /** Ações no celular. Devolve "" quando o pedido é para o PC. */
        @JavascriptInterface
        public String acao(String pedido) {
            String t = simples(pedido);
            if (!t.contains("celular") && !t.contains("lanterna")) return "";
            t = t.replaceAll("\\b(no|do) (meu )?celular\\b", "").trim();
            try {
                if (t.contains("lanterna")) {
                    boolean ligar = !(t.contains("deslig") || t.contains("apag"));
                    CameraManager c = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
                    for (String id : c.getCameraIdList()) {
                        if (Boolean.TRUE.equals(c.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                            c.setTorchMode(id, ligar);
                            return ligar ? "Lanterna ligada." : "Lanterna desligada.";
                        }
                    }
                    return "Este celular não tem lanterna.";
                }
                if (t.contains("volume")) {
                    boolean subir = t.startsWith("aument");
                    AudioManager a = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                    for (int n = 0; n < 2; n++)
                        a.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                                subir ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                    return "Volume ajustado.";
                }
                if (t.matches("(abra|abre|abrir) .+")) {
                    String nome = t.replaceFirst("(abra|abre|abrir) (o |a )?", "");
                    Intent busca = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    for (ResolveInfo r : getPackageManager().queryIntentActivities(busca, 0)) {
                        if (simples(r.loadLabel(getPackageManager()).toString()).equals(nome)) {
                            startActivity(getPackageManager().getLaunchIntentForPackage(r.activityInfo.packageName));
                            return "Abrindo " + nome + ".";
                        }
                    }
                    return "Não achei o aplicativo " + nome + ".";
                }
            } catch (Exception e) {
                return "Não consegui fazer isso no celular.";
            }
            return "Ainda não sei fazer isso no celular.";
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        if (pedido == 2 && escolha != null) {
            escolha.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, dados));
            escolha = null;
            return;
        }
        if (pedido != 1 || resultado != RESULT_OK || dados == null) return;
        ArrayList<String> r = dados.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r != null && !r.isEmpty()) web.evaluateJavascript("dito(" + JSONObject.quote(r.get(0)) + ")", null);
    }

    private void pedirEndereco() {
        EditText campo = new EditText(this);
        campo.setText(getPreferences(MODE_PRIVATE).getString("url", "http://192.168."));
        new AlertDialog.Builder(this).setTitle("Endereço do PC").setView(campo)
            .setPositiveButton("Conectar", (d, i) -> {
                String url = campo.getText().toString().trim();
                getPreferences(MODE_PRIVATE).edit().putString("url", url).apply();
                web.loadUrl(url);
            }).show();
    }

    @Override
    public void onBackPressed() { if (web.canGoBack()) web.goBack(); else pedirEndereco(); }

    @Override
    protected void onDestroy() {
        voz.shutdown();
        super.onDestroy();
    }
}
