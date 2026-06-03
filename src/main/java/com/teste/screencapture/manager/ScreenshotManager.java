package com.teste.screencapture.manager;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.DisplayMetrics;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

public class ScreenshotManager {

    private static final String TAG = "ScreenshotManager";
    private static final long CAPTURE_DELAY_MS = 800;   // aguarda o dialog de permissão fechar
    private static final long CAPTURE_TIMEOUT_MS = 5000;

    public interface Callback {
        void onSuccess(File file);
        void onError();
    }

    private final Context context;
    private final MediaProjection projection;
    private ImageReader imageReader;
    private VirtualDisplay virtualDisplay;
    private HandlerThread handlerThread;

    // volatile porque o flag é escrito na HandlerThread e pode ser lido de qualquer outra
    private volatile boolean captured = false;

    // Evita double-release: o listener chama release(), depois onDestroy() chama de novo
    // — o segundo projection.stop() crashava o app
    private volatile boolean released = false;

    public ScreenshotManager(Context context, MediaProjection projection) {
        this.context = context;
        this.projection = projection;
    }

    public void capture(Callback callback) {
        int[] size = getScreenSize();
        int width = size[0];
        int height = size[1];
        int density = size[2];

        // ImageReader bloqueia enquanto aguarda frames — precisa de thread própria
        handlerThread = new HandlerThread("ScreenCaptureThread");
        handlerThread.start();
        Handler handler = new Handler(handlerThread.getLooper());

        // Registra callback para o Android 14 gerenciar o ciclo de vida da projeção corretamente
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                Log.d(TAG, "Projeção encerrada pelo sistema");
                if (!captured) {
                    captured = true;
                    release();
                    callback.onError();
                }
            }
        }, handler);

        // maxImages=2: buffer duplo evita dropped frames sem acumular imagens na fila
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        imageReader.setOnImageAvailableListener(reader -> {
            if (captured) return;

            Image image = reader.acquireLatestImage();
            // O VirtualDisplay pode não ter renderizado o primeiro frame ainda — aguarda o próximo
            if (image == null) return;

            captured = true;
            File file = null;
            try {
                file = saveImage(image, width, height);
            } catch (Throwable t) {
                // Throwable em vez de Exception para capturar também OutOfMemoryError
                Log.e(TAG, "Erro ao processar imagem capturada", t);
            } finally {
                image.close();
            }

            release();

            if (file != null) callback.onSuccess(file);
            else callback.onError();

        }, handler);

        // Aguarda o dialog de permissão fechar antes de iniciar a projeção,
        // evitando que o dialog apareça no screenshot capturado
        handler.postDelayed(() -> {

            virtualDisplay = projection.createVirtualDisplay(
                    "ScreenCapture", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, handler
            );

            // Timeout conta a partir de quando o VirtualDisplay foi criado
            handler.postDelayed(() -> {
                if (!captured) {
                    Log.e(TAG, "Timeout: nenhum frame recebido em " + CAPTURE_TIMEOUT_MS + "ms");
                    captured = true;
                    release();
                    callback.onError();
                }
            }, CAPTURE_TIMEOUT_MS);

        }, CAPTURE_DELAY_MS);
    }

    private File saveImage(Image image, int width, int height) {
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();

        // O ImageReader alinha linhas na memória por performance —
        // o stride real pode ser maior que width * pixelStride dependendo do hardware
        int paddedWidth = rowStride / pixelStride;

        Bitmap paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888);
        paddedBitmap.copyPixelsFromBuffer(buffer);

        // Recorta o padding lateral antes de salvar
        Bitmap bitmap = (paddedWidth != width)
                ? Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                : paddedBitmap;

        File dir = getOutputDir();
        if (dir == null) {
            Log.e(TAG, "Falha ao criar diretório de saída");
            return null;
        }

        File file = new File(dir, "screenshot_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream fos = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.flush();
            Log.d(TAG, "Screenshot salvo: " + file.getAbsolutePath() + " (" + file.length() + " bytes)");
            return file;
        } catch (IOException e) {
            Log.e(TAG, "Erro ao salvar screenshot", e);
            return null;
        } finally {
            if (bitmap != paddedBitmap) paddedBitmap.recycle();
            bitmap.recycle();
        }
    }

    // Resources.getDisplayMetrics() é mais seguro — Display pode ser null em alguns dispositivos/OEMs
    private int[] getScreenSize() {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        return new int[]{metrics.widthPixels, metrics.heightPixels, metrics.densityDpi};
    }

    private File getOutputDir() {
        if (!Environment.getExternalStorageState().equals(Environment.MEDIA_MOUNTED)) {
            Log.e(TAG, "Armazenamento externo não disponível");
            return null;
        }
        // getExternalFilesDir não requer WRITE_EXTERNAL_STORAGE a partir do API 29
        File externalDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (externalDir == null) return null;

        File dir = new File(externalDir, "ScreenCapture");
        return (dir.exists() || dir.mkdirs()) ? dir : null;
    }

    public void release() {
        // Impede que onDestroy() chame release() novamente após o listener já ter chamado
        if (released) return;
        released = true;

        if (virtualDisplay != null) { virtualDisplay.release(); virtualDisplay = null; }
        if (imageReader != null) { imageReader.close(); imageReader = null; }
        if (projection != null) projection.stop();
        if (handlerThread != null) { handlerThread.quitSafely(); handlerThread = null; }
    }
}
