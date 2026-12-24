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

import okhttp3.*;
import okio.ByteString;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class CaptureService extends Service {
    public static final String ACTION_OCR =
            "com.pokemonchampions.coach.OCR_RESULT";
    public static final String ACTION_ADVICE =
            "com.pokemonchampions.coach.AI_ADVICE";

    // 클라우드 서버 배포 후 이 주소만 실제 주소로 바꾸세요.
    private static final String SERVER_URL =
            "wss://pokemon-champions-ai.onrender.com/capture";

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private TextRecognizer recognizer;

    private OkHttpClient httpClient;
    private WebSocket webSocket;

    private final AtomicBoolean processing = new AtomicBoolean(false);
    private final AtomicBoolean socketReady = new AtomicBoolean(false);

    private long lastProcessed = 0;
    private long lastSent = 0;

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

        httpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build();

        connectServer();
    }

    private void connectServer() {
        if (SERVER_URL.contains("YOUR-SERVER-DOMAIN")) {
            sendAdvice("클라우드 서버 주소 설정이 필요합니다.");
            return;
        }

        Request request = new Request.Builder()
                .url(SERVER_URL)
                .build();

        webSocket = httpClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket ws, Response response) {
                socketReady.set(true);
                sendAdvice("클라우드 AI 서버 연결 완료");
            }

            @Override
            public void onMessage(WebSocket ws, String text) {
                try {
                    org.json.JSONObject obj =
                            new org.json.JSONObject(text);

                    String type = obj.optString("type");
                    String message = obj.optString("text");

                    if ("advice".equals(type) || "error".equals(type)) {
                        sendAdvice(message);
                    } else if ("status".equals(type)) {
                        sendAdvice(message);
                    }
                } catch (Exception e) {
                    sendAdvice("서버 응답을 읽지 못했습니다.");
                }
            }

            @Override
            public void onFailure(
                    WebSocket ws, Throwable t, Response response
            ) {
                socketReady.set(false);
                sendAdvice("서버 연결 실패: " + t.getMessage());
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                socketReady.set(false);
            }
        });
    }

    private void sendAdvice(String text) {
        Intent intent = new Intent(ACTION_ADVICE);
        intent.setPackage(getPackageName());
        intent.putExtra("text", text);
        sendBroadcast(intent);
    }

    private void sendFrame(Bitmap bitmap) {
        if (!socketReady.get() || webSocket == null) return;

        long now = System.currentTimeMillis();
        if (now - lastSent < 3000) return;

        lastSent = now;

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        boolean compressed = bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                55,
                output
        );

        if (!compressed) return;

        byte[] bytes = output.toByteArray();

        if (bytes.length > 3 * 1024 * 1024) {
            sendAdvice("화면 이미지가 너무 큽니다.");
            return;
        }

        webSocket.send(ByteString.of(bytes));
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
                width,
                height,
                PixelFormat.RGBA_8888,
                2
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

            // AI 서버로 이미지 전송
            sendFrame(bitmap);

            // 기존 한국어 OCR 유지
            InputImage input = InputImage.fromBitmap(bitmap, 0);

            recognizer.process(input)
                    .addOnSuccessListener(result -> {
                        String text = cleanText(result.getText());

                        Intent broadcast = new Intent(ACTION_OCR);
                        broadcast.setPackage(getPackageName());
                        broadcast.putExtra(
                                "text",
                                text.isEmpty()
                                ? "화면에서 읽을 수 있는 글자가 없습니다."
                                : text
                        );
                        sendBroadcast(broadcast);
                    })
                    .addOnFailureListener(error -> {
                        Intent broadcast = new Intent(ACTION_OCR);
                        broadcast.setPackage(getPackageName());
                        broadcast.putExtra(
                                "text",
                                "한글 OCR 인식에 실패했습니다."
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
                fullBitmap,
                0,
                0,
                width,
                height
        );

        fullBitmap.recycle();
        return cropped;
    }

    @Override
    public void onDestroy() {
        socketReady.set(false);

        if (webSocket != null) {
            webSocket.close(1000, "Capture stopped");
            webSocket = null;
        }

        if (httpClient != null) {
            httpClient.dispatcher().executorService().shutdown();
            httpClient.connectionPool().evictAll();
        }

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
