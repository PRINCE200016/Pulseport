package com.pulseport.app;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
import com.pulseport.app.health.PulseHealthPlugin;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Local plugins register before the bridge starts (M7.12: Health Connect)
        registerPlugin(PulseHealthPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
