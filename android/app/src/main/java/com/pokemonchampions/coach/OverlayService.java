package com.pokemonchampions.coach;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

public class OverlayService extends Service {
    private WindowManager windowManager;
    private TextView coachWindow;

    @Override
    public void onCreate() {
        super.onCreate();

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        coachWindow = new TextView(this);
        coachWindow.setText("⚡ Pokémon AI Coach\n배틀 분석 대기 중...");
        coachWindow.setTextSize(14);
        coachWindow.setTextColor(0xFFFFFFFF);
        coachWindow.setBackgroundColor(0xDD202A44);
        coachWindow.setPadding(24, 20, 24, 20);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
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
        if (coachWindow != null) windowManager.removeView(coachWindow);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
