package com.teste.screencapture.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import com.teste.screencapture.R;
import com.teste.screencapture.manager.ScreenshotManager;
import java.io.File;

/**
 * Serviço foreground que gerencia o ciclo de vida da captura de tela.
 * Precisa ser foreground porque a API MediaProjection exige isso a partir do API 29;
 * a partir do API 34, a ausência do tipo correto lança InvalidForegroundServiceTypeException.
 */
public class ScreenProjectionService extends Service {

    private static final String TAG = "ScreenProjectionService";

    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";
    public static final String BROADCAST_ACTION = "com.teste.screencapture.CAPTURE_RESULT";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_FILE_PATH = "filePath";
    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_ERROR = "error";

    public static final String PREF_STATUS = "last_status";
    public static final String PREF_FILE_PATH = "last_file_path";

    private static final String CHANNEL_ID = "capture_channel";
    private static final int NOTIFICATION_ID = 1;

    private ScreenshotManager screenshotManager;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        Notification notification = buildNotification();

        // startForeground DEVE vir antes de getMediaProjection —
        // o sistema valida que o serviço está em foreground antes de entregar a projeção
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);

        // getParcelableExtra sem classe crasha no Android 13+ (TIRAMISU)
        Intent resultData;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class);
        } else {
            resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        }

        if (resultData == null) {
            Log.e(TAG, "resultData nulo — token de permissão inválido");
            broadcast(STATUS_ERROR, null);
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            MediaProjection projection = manager.getMediaProjection(resultCode, resultData);

            if (projection == null) {
                Log.e(TAG, "getMediaProjection retornou null");
                broadcast(STATUS_ERROR, null);
                stopSelf();
                return START_NOT_STICKY;
            }

            screenshotManager = new ScreenshotManager(this, projection);
            screenshotManager.capture(new ScreenshotManager.Callback() {
                @Override
                public void onSuccess(File file) {
                    broadcast(STATUS_SUCCESS, file.getAbsolutePath());
                    stopSelf();
                }

                @Override
                public void onError() {
                    broadcast(STATUS_ERROR, null);
                    stopSelf();
                }
            });

        } catch (Exception e) {
            Log.e(TAG, "Falha ao iniciar captura", e);
            broadcast(STATUS_ERROR, null);
            stopSelf();
        }

        return START_NOT_STICKY; // operação pontual, não faz sentido o sistema reiniciar
    }

    private void broadcast(String status, String filePath) {
        Intent intent = new Intent(BROADCAST_ACTION);
        intent.putExtra(EXTRA_STATUS, status);
        if (filePath != null) intent.putExtra(EXTRA_FILE_PATH, filePath);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW // LOW evita som/vibração durante a captura
        );
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notification_title))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        if (screenshotManager != null) screenshotManager.release();
        super.onDestroy();
    }
}
