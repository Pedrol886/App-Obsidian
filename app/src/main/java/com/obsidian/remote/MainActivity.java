package com.obsidian.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;

public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        setContentView(web);
        String url = getPreferences(MODE_PRIVATE).getString("url", "");
        if (url.isEmpty()) pedirEndereco(); else web.loadUrl(url);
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
    public void onBackPressed() { pedirEndereco(); }
}
