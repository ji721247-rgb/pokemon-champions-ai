package com.pokemonchampions.coach;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class OverlayService extends Service {
    private WindowManager windowManager;
    private LinearLayout coachWindow;
    private TextView ocrResult;
    private TextView aiResult;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver resultReceiver =
            new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String text = intent.getStringExtra("text");
            if (text == null) return;

            if (CaptureService.ACTION_OCR.equals(intent.getAction())) {
                ocrResult.setText("화면 인식 결과:\n" + text);
            } else if (CaptureService.ACTION_ADVICE.equals(intent.getAction())) {
                aiResult.setText("⚡ AI 배틀 코치:\n" + text);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();

        windowManager = (WindowManager)
                getSystemService(WINDOW_SERVICE);

        coachWindow = new LinearLayout(this);
        coachWindow.setOrientation(LinearLayout.VERTICAL);
        coachWindow.setPadding(18, 10, 8, 10);
        coachWindow.setBackgroundColor(0xEE202A44);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("⚡ Pokémon AI Coach");
        title.setTextSize(14);
        title.setTextColor(0xFFFFFFFF);
        header.addView(title);

        Button close = new Button(this);
        close.setText("✕");
        close.setTextSize(14);
        close.setAllCaps(false);
        close.setOnClickListener(v -> stopSelf());
        header.addView(close);

        coachWindow.addView(header);

        ScrollView scroll = new ScrollView(this);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        aiResult = new TextView(this);
        aiResult.setText("AI 서버 분석 대기 중...");
        aiResult.setTextSize(14);
        aiResult.setTextColor(0xFFFFFF88);
        aiResult.setPadding(0, 10, 0, 14);
        content.addView(aiResult);

        ocrResult = new TextView(this);
        ocrResult.setText("화면 인식 결과 대기 중...");
        ocrResult.setTextSize(12);
        ocrResult.setTextColor(0xFFFFFFFF);
        content.addView(ocrResult);

        scroll.addView(content);
        coachWindow.addView(scroll);

        IntentFilter filter = new IntentFilter();
        filter.addAction(CaptureService.ACTION_OCR);
        filter.addAction(CaptureService.ACTION_ADVICE);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                    resultReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
            );
        } else {
            registerReceiver(resultReceiver, filter);
        }

        receiverRegistered = true;

        WindowManager.LayoutParams params =
                new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.END;
        params.x = 20;
        params.y = 160;

        windowManager.addView(coachWindow, params);
    }

    @Override
    public void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(resultReceiver);
            receiverRegistered = false;
        }

        if (coachWindow != null &&
                coachWindow.isAttachedToWindow()) {
            windowManager.removeView(coachWindow);
        }

        coachWindow = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
