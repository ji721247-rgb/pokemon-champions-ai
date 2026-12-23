# Android 캡처 앱 구현 메모

서버 접속 주소는 `wss://도메인/capture`입니다.

Android 앱은 다음을 구현해야 합니다.
1. `MediaProjectionManager.createScreenCaptureIntent()`로 사용자 화면 캡처 동의를 받습니다.
2. `MediaProjection`을 foreground service에서 실행합니다.
3. `ImageReader`로 프레임을 받아 JPEG로 압축합니다.
4. OkHttp WebSocket으로 바이너리 JPEG를 `/capture`에 전송합니다.
5. `SYSTEM_ALERT_WINDOW` 권한을 사용자에게 요청한 뒤 분석 텍스트를 `TYPE_APPLICATION_OVERLAY` 창에 표시합니다.

Android 14 이상은 MediaProjection 세션/foreground service 정책을 준수해야 합니다. 화면 캡처 권한은 매 세션 사용자 동의가 필요할 수 있습니다. 기기별 동작 검증이 필요합니다.
