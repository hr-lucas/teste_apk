package com.teste.screencapture.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import com.teste.screencapture.R;
import com.teste.screencapture.service.ScreenProjectionService;
import com.teste.screencapture.util.AccessibilityUtil;
import com.teste.screencapture.util.FileValidator;
import java.io.File;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_MEDIA_PROJECTION = 100;

    private MediaProjectionManager projectionManager;
    private TextView statusText;
    private Button captureButton;

    // O resultado da captura vem via broadcast do ScreenProjectionService
    private final BroadcastReceiver captureReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String status = intent.getStringExtra(ScreenProjectionService.EXTRA_STATUS);
            if (ScreenProjectionService.STATUS_SUCCESS.equals(status)) {
                String path = intent.getStringExtra(ScreenProjectionService.EXTRA_FILE_PATH);
                File file = path != null ? new File(path) : null;
                // Valida o arquivo mesmo com STATUS_SUCCESS — o serviço pode ter salvo um PNG vazio
                if (FileValidator.isValid(file)) {
                    statusText.setText(getString(R.string.status_success, path));
                } else {
                    statusText.setText(R.string.status_error);
                }
            } else {
                statusText.setText(R.string.status_error);
            }
            captureButton.setEnabled(true);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        projectionManager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        statusText = findViewById(R.id.statusText);
        captureButton = findViewById(R.id.captureButton);
        captureButton.setOnClickListener(v -> requestCapture());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Registra em onResume para não receber broadcasts com a Activity em background
        LocalBroadcastManager.getInstance(this).registerReceiver(
                captureReceiver,
                new IntentFilter(ScreenProjectionService.BROADCAST_ACTION)
        );
        // Reavalia o estado ao voltar de Settings (usuário pode ter ativado o serviço)
        updateUI();
    }

    @Override
    protected void onPause() {
        LocalBroadcastManager.getInstance(this).unregisterReceiver(captureReceiver);
        super.onPause();
    }

    private void updateUI() {
        boolean accessibilityEnabled = AccessibilityUtil.isEnabled(this);
        if (accessibilityEnabled) {
            captureButton.setText(R.string.btn_capture);
            captureButton.setEnabled(true);
            statusText.setText(R.string.status_ready);
        } else {
            captureButton.setText(R.string.btn_configure_accessibility);
            statusText.setText(R.string.status_accessibility_disabled);
        }
    }

    private void requestCapture() {
        if (!AccessibilityUtil.isEnabled(this)) {
            startActivity(new Intent(this, AccessibilityGuideActivity.class));
            return;
        }
        captureButton.setEnabled(false);
        statusText.setText(R.string.status_capturing);
        // O token de permissão retorna em onActivityResult e é repassado ao serviço
        startActivityForResult(projectionManager.createScreenCaptureIntent(), REQUEST_MEDIA_PROJECTION);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_MEDIA_PROJECTION) return;

        if (resultCode == RESULT_OK && data != null) {
            // O token (resultCode + data) é consumido no serviço — não pode ser reutilizado
            Intent serviceIntent = new Intent(this, ScreenProjectionService.class);
            serviceIntent.putExtra(ScreenProjectionService.EXTRA_RESULT_CODE, resultCode);
            serviceIntent.putExtra(ScreenProjectionService.EXTRA_RESULT_DATA, data);
            ContextCompat.startForegroundService(this, serviceIntent);
        } else {
            statusText.setText(R.string.status_permission_denied);
            captureButton.setEnabled(true);
        }
    }
}
