package com.pulseport.app;

import android.os.Bundle;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.pulseport.app.health.PulseHealthPlugin;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Local plugins register before the bridge starts (M7.12: Health Connect)
        registerPlugin(PulseHealthPlugin.class);
        // Back fallback (Android 14+ predictive back through the dispatcher). Registered before the
        // bridge so the App plugin's callback, added later, runs first and hands back presses to the
        // web app; this one only runs if that plugin is missing or disabled. It never kills the app.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView webView = getBridge() != null ? getBridge().getWebView() : null;
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    moveTaskToBack(true);
                }
            }
        });
        super.onCreate(savedInstanceState);
    }
}
