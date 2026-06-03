package com.teste.screencapture.ui;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import androidx.appcompat.app.AppCompatActivity;
import com.teste.screencapture.R;
import com.teste.screencapture.util.AccessibilityUtil;

public class AccessibilityGuideActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_accessibility_guide);

        findViewById(R.id.openSettingsButton).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (AccessibilityUtil.isEnabled(this)) finish();
    }
}
