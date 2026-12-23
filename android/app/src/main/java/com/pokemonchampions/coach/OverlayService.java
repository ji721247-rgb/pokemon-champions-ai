package com.pokemonchampions.coach;

import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class OverlayService extends Service {
    private WindowManager windowManager;
    private LinearLayout coachWindow;

    @Override
    public void onCreate() {
        super.onCreate();

        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        coachWindow = new LinearLayout(this);
        coachWindow.setOrientation(LinearLayout.HORIZONTAL);
        coachWindow.setGravity(Gravity.CENTER_VERTICAL);
        coachWindow.setPadding(18, 10, 8, 10);
        coachWindow.setBackgroundColor(0xEE202A44);

        TextView title = new TextView(this);
        title.setText("⚡ Pokémon AI Coach");
        title.setTextSize(14);
        title.setTextColor(0xFFFFFFFF);
        coachWindow.addView(title);

        Button close = new Button(this);
        close.setText("✕");
        close.setTextSize(14);
        close.setAllCaps(false);
        close.setOnClickListener(v -> stopSelf());

        coachWindow.addView(close);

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
        if (coachWindow != null && coachWindow.isAttachedToWindow()) {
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
