package com.pokemonchampions.coach;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE = 1001;
    private TextView status;
    private MediaProjectionManager projectionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        projectionManager = (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(36, 48, 36, 36);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("Pokémon AI Coach");
        title.setTextSize(26);
        layout.addView(title);

        status = new TextView(this);
        status.setText("준비되었습니다.");
        status.setTextSize(16);
        status.setPadding(0, 24, 0, 24);
        layout.addView(status);

        Button capture = new Button(this);
        capture.setText("화면 캡처 시작");
        capture.setOnClickListener(v ->
                startActivityForResult(
                        projectionManager.createScreenCaptureIntent(),
                        REQUEST_CAPTURE));
        layout.addView(capture);

        Button overlay = new Button(this);
        overlay.setText("코치 창 권한 설정");
        overlay.setOnClickListener(v -> {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });
        layout.addView(overlay);

        Button show = new Button(this);
        show.setText("코치 창 표시");
        show.setOnClickListener(v -> {
            if (Settings.canDrawOverlays(this)) {
                startService(new Intent(this, OverlayService.class));
            } else {
                Toast.makeText(this, "먼저 오버레이 권한을 허용하세요.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        layout.addView(show);

        setContentView(layout);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CAPTURE && resultCode == RESULT_OK && data != null) {
            Intent service = new Intent(this, CaptureService.class);
            service.putExtra("resultCode", resultCode);
            service.putExtra("data", data);
            startForegroundService(service);
            status.setText("화면 캡처 권한이 허용되었습니다.");
        } else if (requestCode == REQUEST_CAPTURE) {
            status.setText("화면 캡처가 취소되었습니다.");
        }
    }
}
