package com.pokemonchampions.coach;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;

import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.concurrent.atomic.AtomicBoolean;

public class CaptureService extends Service {
    public static final String ACTION_OCR =
            "com.pokemonchampions.coach.OCR_RESULT";

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private TextRecognizer recognizer;
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private long lastProcessed = 0;

    @Override
    public void onCreate() {
        super.onCreate();

        recognizer = TextRecognition.getClient(
                new KoreanTextRecognizerOptions.Builder().build()
        );

        NotificationChannel channel = new NotificationChannel(
                "capture",
                "Pokémon AI Coach",
                NotificationManager.IMPORTANCE_LOW
        );

        getSystemService(NotificationManager.class)
                .createNotificationChannel(channel);

        Notification notification = new Notification.Builder(this, "capture")
                .setContentTitle("Pokémon AI Coach")
                .setContentText("게임 화면을 분석하고 있습니다.")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build();

        startForeground(1, notification);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        int resultCode = intent.getIntExtra("resultCode", 0);
        Intent data = intent.getParcelableExtra("data");

        if (data == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        MediaProjectionManager manager =
                (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);

        projection = manager.getMediaProjection(resultCode, data);

        if (projection == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm =
                (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(metrics);

        int width = metrics.widthPixels;
        int height = metrics.heightPixels;
        int density = metrics.densityDpi;

        imageReader = ImageReader.newInstance(
                width, height, PixelFormat.RGBA_8888, 2
        );

        imageReader.setOnImageAvailableListener(reader -> {
            Image image = reader.acquireLatestImage();
            if (image == null) return;

            long now = System.currentTimeMillis();

            if (now - lastProcessed < 1500 ||
                    !processing.compareAndSet(false, true)) {
                image.close();
                return;
            }

            lastProcessed = now;
            Bitmap bitmap = imageToBitmap(image);
            image.close();

            if (bitmap == null) {
                processing.set(false);
                return;
            }

            InputImage input = InputImage.fromBitmap(bitmap, 0);

            recognizer.process(input)
                    .addOnSuccessListener(result -> {
                        String text = cleanText(result.getText());

                        Intent broadcast = new Intent(ACTION_OCR);
                        broadcast.setPackage(getPackageName());
                        broadcast.putExtra("text",
                                text.isEmpty()
                                ? "화면에서 읽을 수 있는 글자가 없습니다."
                                : text);
                        sendBroadcast(broadcast);
                    })
                    .addOnFailureListener(error -> {
                        Intent broadcast = new Intent(ACTION_OCR);
                        broadcast.setPackage(getPackageName());
                        broadcast.putExtra(
                                "text", "한글 OCR 인식에 실패했습니다."
                        );
                        sendBroadcast(broadcast);
                    })
                    .addOnCompleteListener(task -> {
                        bitmap.recycle();
                        processing.set(false);
                    });
        }, null);

        projection.registerCallback(
                new MediaProjection.Callback() {
                    @Override
                    public void onStop() {
                        stopSelf();
                    }
                },
                null
        );

        virtualDisplay = projection.createVirtualDisplay(
                "PokemonCoachCapture",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.getSurface(),
                null,
                null
        );

        return START_NOT_STICKY;
    }

    private String cleanText(String source) {
        if (source == null || source.trim().isEmpty()) return "";

        String normalized = source
                .replace('\u00A0', ' ')
                .replaceAll("[^\\p{L}\\p{N}\\s.,:!?()%+\\-/·]", " ")
                .replaceAll("[ \\t]+", " ");

        LinkedHashSet<String> lines = new LinkedHashSet<>();

        for (String line : normalized.split("\\n")) {
            String value = line.trim();

            if (value.isEmpty()) continue;
            if (value.equalsIgnoreCase("Pokémon AI Coach")) continue;
            if (value.equals("인식 결과:")) continue;

            lines.add(value);
        }

        return String.join("\n", lines);
    }

    private Bitmap imageToBitmap(Image image) {
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer();

        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int width = image.getWidth();
        int height = image.getHeight();

        int rowPadding = rowStride - pixelStride * width;

        Bitmap fullBitmap = Bitmap.createBitmap(
                width + rowPadding / pixelStride,
                height,
                Bitmap.Config.ARGB_8888
        );

        fullBitmap.copyPixelsFromBuffer(buffer);

        Bitmap cropped = Bitmap.createBitmap(
                fullBitmap, 0, 0, width, height
        );

        fullBitmap.recycle();
        return cropped;
    }

    @Override
    public void onDestroy() {
        if (virtualDisplay != null) virtualDisplay.release();
        if (imageReader != null) imageReader.close();
        if (projection != null) projection.stop();
        if (recognizer != null) recognizer.close();

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
