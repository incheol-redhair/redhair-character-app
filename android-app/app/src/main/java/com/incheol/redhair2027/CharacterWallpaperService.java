package com.incheol.redhair2027;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 인철님의 2027 새해 빨간 머리 캐릭터 라이브 배경화면.
 *
 * - res/raw/character_video.mp4 를 SurfaceHolder 위에 무한 반복(isLooping) 재생하고
 *   화면을 꽉 채우도록 VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING 으로 자릅니다.
 * - 홈 화면이 보일 때만 재생하고(onVisibilityChanged(true)), 화면이 꺼지거나 다른 앱을
 *   열면 즉시 pause() 해서 배터리와 소리를 아낍니다.
 * - '배경화면 소리(브금) 켜기' 설정(sound_enabled)이 켜져 있으면 AudioManager 오디오 포커스를
 *   요청해서 다른 앱 음악/전화와 겹치지 않게 합니다. (전화·내비 등이 소리를 가져가면 일시정지,
 *   잠깐 알림음 정도면 덕킹(0.25 배)으로 낮춰 재생, 끝나면 다시 원래대로)
 */
public class CharacterWallpaperService extends WallpaperService {

    private static final String TAG = "RedhairWallpaper";

    /** SharedPreferences 파일 이름과 소리 설정 키 (MainActivity 와 공유) */
    public static final String PREFS_NAME = "redhair_prefs";
    public static final String KEY_SOUND = "sound_enabled";

    private static final float DUCK_VOLUME = 0.25f;

    /** 배경화면 터치 디바운스: 연속으로 빨리 눌러도 700ms 에 한 번만 반응 */
    private static final long TOUCH_DEBOUNCE_MS = 700L;

    /** 배경화면을 톡 눌렀을 때 순환해서 보여 줄 새해 인사 4줄 */
    private static final int[] TAP_GREETINGS = {
            R.string.greeting_0,
            R.string.greeting_1,
            R.string.greeting_2,
            R.string.greeting_3
    };

    private static final List<CharacterEngine> ACTIVE_ENGINES = new ArrayList<>();

    /** 앱 화면에서 소리 스위치를 바꿨을 때, 살아 있는 모든 배경화면 엔진에 즉시 반영 */
    public static void updateSound(boolean enabled) {
        List<CharacterEngine> copy;
        synchronized (ACTIVE_ENGINES) {
            copy = new ArrayList<>(ACTIVE_ENGINES);
        }
        for (CharacterEngine engine : copy) {
            engine.applySoundPreference(enabled);
        }
    }

    @Override
    public Engine onCreateEngine() {
        return new CharacterEngine();
    }

    private class CharacterEngine extends Engine
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        private final SharedPreferences prefs;
        private final AudioManager audioManager;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final AudioFocusRequest focusRequest;

        private MediaPlayer player;
        private SurfaceHolder surfaceHolder;

        private boolean prepared = false;
        private boolean visible = false;
        private boolean released = false;

        // 터치 반응 상태
        private long lastTouchUpTime = -TOUCH_DEBOUNCE_MS * 2L;
        private int tapGreetIndex = 0;

        // MediaPlayer 오류·저사양 기기용 정적 이미지 폴백 상태
        private boolean fallbackMode = false;
        private Bitmap fallbackBitmap;
        private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        // 소리 상태
        private boolean soundEnabled = true;
        private boolean focusRequested = false;
        private boolean focusGranted = false;
        private boolean pausedByFocus = false;
        private boolean ducked = false;

        private final AudioManager.OnAudioFocusChangeListener focusListener =
                new AudioManager.OnAudioFocusChangeListener() {
                    @Override
                    public void onAudioFocusChange(int focusChange) {
                        handleAudioFocusChange(focusChange);
                    }
                };

        CharacterEngine() {
            prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            soundEnabled = prefs.getBoolean(KEY_SOUND, true);
            audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioManager != null) {
                AudioAttributes attributes = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build();
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(attributes)
                        .setAcceptsDelayedFocusGain(true)
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener(focusListener, handler)
                        .build();
            } else {
                focusRequest = null;
            }
        }

        // ---------------------------------------------------------------- 생명주기

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            // 홈 화면의 빈 곳을 톡 누르면 새해 인사가 나오도록 터치 이벤트를 받습니다
            setTouchEventsEnabled(true);
            synchronized (ACTIVE_ENGINES) {
                ACTIVE_ENGINES.add(this);
            }
            prefs.registerOnSharedPreferenceChangeListener(this);
        }

        @Override
        public void onDestroy() {
            released = true;
            synchronized (ACTIVE_ENGINES) {
                ACTIVE_ENGINES.remove(this);
            }
            try {
                prefs.unregisterOnSharedPreferenceChangeListener(this);
            } catch (Exception ignored) {
            }
            abandonAudioFocus();
            releasePlayer();
            releaseFallbackBitmap();
            handler.removeCallbacksAndMessages(null);
            super.onDestroy();
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            surfaceHolder = holder;
            // 표면이 새로 만들어지면 영상 재생을 다시 시도하고, 또 실패하면 정적 이미지로 폴백합니다.
            fallbackMode = false;
            if (player == null) {
                startPlayer();
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            surfaceHolder = holder;
            if (fallbackMode) {
                drawStaticFallback();
                return;
            }
            MediaPlayer mp = player;
            if (mp != null) {
                try {
                    mp.setSurface(holder.getSurface());
                } catch (Exception e) {
                    Log.w(TAG, "setSurface on change failed", e);
                }
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            surfaceHolder = null;
            releasePlayer();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            this.visible = visible;
            if (visible) {
                if (fallbackMode) {
                    drawStaticFallback();
                } else if (player == null) {
                    startPlayer();
                } else if (prepared) {
                    pausedByFocus = false;
                    ducked = false;
                    requestFocusIfNeeded();
                    applyVolume();
                    resumePlayback();
                }
            } else {
                // 홈 화면이 안 보이면(화면 꺼짐·다른 앱) 즉시 멈추고 오디오 포커스 반납
                pausedByFocus = false;
                ducked = false;
                pausePlayback();
                abandonAudioFocus();
            }
        }

        // ---------------------------------------------------------------- 터치 반응

        @Override
        public void onTouchEvent(MotionEvent event) {
            if (event != null && event.getActionMasked() == MotionEvent.ACTION_UP) {
                long now = SystemClock.uptimeMillis();
                if (now - lastTouchUpTime >= TOUCH_DEBOUNCE_MS) {
                    lastTouchUpTime = now;
                    handleWallpaperTap();
                }
            }
            super.onTouchEvent(event);
        }

        /**
         * 홈 화면 빈 곳을 톡 누르면 새해 인사 4줄을 순서대로 토스트로 보여 주고,
         * 소리를 잠시 놓쳤다면 오디오 포커스만 조용히 되찾습니다.
         * 원본 영상·음성·브금 스트림은 절대 건드리지 않아요.
         */
        private void handleWallpaperTap() {
            try {
                int greeting = TAP_GREETINGS[tapGreetIndex % TAP_GREETINGS.length];
                tapGreetIndex = (tapGreetIndex + 1) % TAP_GREETINGS.length;
                Toast.makeText(CharacterWallpaperService.this, greeting, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Log.w(TAG, "인사 토스트 표시 실패", e);
            }
            if (soundEnabled && visible && prepared && player != null && !focusGranted) {
                requestFocusIfNeeded();
                applyVolume();
                resumePlayback();
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            if (KEY_SOUND.equals(key)) {
                final boolean enabled = sharedPreferences.getBoolean(KEY_SOUND, true);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        applySoundPreference(enabled);
                    }
                });
            }
        }

        // ---------------------------------------------------------------- 소리 설정

        /** MainActivity 스위치 및 SharedPreferences 변경을 즉시 반영 */
        void applySoundPreference(boolean enabled) {
            if (released) {
                return;
            }
            soundEnabled = enabled;
            if (!enabled) {
                // 소리 끔: 영상은 그대로 움직이되 오디오 포커스는 반납
                abandonAudioFocus();
                pausedByFocus = false;
                ducked = false;
                applyVolume();
                return;
            }
            if (visible) {
                // 소리 켬: 포커스를 다시 요청하고 재생 이어가기
                pausedByFocus = false;
                ducked = false;
                requestFocusIfNeeded();
                applyVolume();
                if (player != null && prepared) {
                    resumePlayback();
                }
            } else {
                applyVolume();
            }
        }

        private void requestFocusIfNeeded() {
            if (!soundEnabled || audioManager == null) {
                focusGranted = false;
                return;
            }
            if (focusRequested && focusGranted) {
                return;
            }
            int result;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                result = audioManager.requestAudioFocus(focusRequest);
            } else {
                result = audioManager.requestAudioFocus(focusListener,
                        AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
            focusRequested = true;
            focusGranted = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            // 결과가 REQUEST_DELAYED 이면 나중에 AUDIOFOCUS_GAIN 콜백이 오면 그때 소리를 켭니다.
            // REQUEST_FAILED(심야·통화 중 등)라면 영상만 조용히 움직입니다.
        }

        private void abandonAudioFocus() {
            if (audioManager != null && focusRequested) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                        audioManager.abandonAudioFocusRequest(focusRequest);
                    } else {
                        audioManager.abandonAudioFocus(focusListener);
                    }
                } catch (Exception ignored) {
                }
            }
            focusRequested = false;
            focusGranted = false;
        }

        private void handleAudioFocusChange(int focusChange) {
            switch (focusChange) {
                case AudioManager.AUDIOFOCUS_GAIN:
                    // 소리를 다시 쓸 수 있게 됨 → 덕킹/일시정지 해제 후 이어서 재생
                    focusGranted = true;
                    focusRequested = true;
                    pausedByFocus = false;
                    ducked = false;
                    applyVolume();
                    if (visible && soundEnabled && prepared && player != null) {
                        resumePlayback();
                    }
                    break;

                case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                    // 알림음처럼 잠깐 겹쳐도 되는 소리 → 볼륨만 낮춰 덕킹
                    if (soundEnabled) {
                        ducked = true;
                        applyVolume();
                    }
                    break;

                case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                    // 전화·내비·다른 음악 앱이 잠시 가져감 → 일시정지, 끝나면 GAIN 으로 돌아옴
                    if (soundEnabled && visible) {
                        pausedByFocus = true;
                        pausePlayback();
                    }
                    break;

                case AudioManager.AUDIOFOCUS_LOSS:
                default:
                    // 오디오 포커스를 완전히 잃음 → 재생 멈추고 반납
                    focusRequested = false;
                    focusGranted = false;
                    pausedByFocus = false;
                    ducked = false;
                    if (soundEnabled) {
                        pausePlayback();
                    }
                    break;
            }
        }

        private float computeVolume() {
            if (!soundEnabled) {
                return 0f;
            }
            if (!focusGranted) {
                return 0f;
            }
            if (pausedByFocus) {
                return 0f;
            }
            return ducked ? DUCK_VOLUME : 1f;
        }

        private void applyVolume() {
            MediaPlayer mp = player;
            if (mp == null || !prepared) {
                return;
            }
            float volume = computeVolume();
            try {
                mp.setVolume(volume, volume);
            } catch (Exception ignored) {
            }
        }

        // ---------------------------------------------------------------- 영상 재생

        private synchronized void startPlayer() {
            if (released || player != null) {
                return;
            }
            SurfaceHolder holder = surfaceHolder;
            if (holder == null || holder.getSurface() == null || !holder.getSurface().isValid()) {
                return;
            }

            MediaPlayer mp = new MediaPlayer();
            try {
                AudioAttributes attributes = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build();
                mp.setAudioAttributes(attributes);

                AssetFileDescriptor afd = getResources().openRawResourceFd(R.raw.character_video);
                try {
                    mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                } finally {
                    afd.close();
                }

                mp.setLooping(true);
                mp.setSurface(holder.getSurface());
                mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    @Override
                    public void onPrepared(MediaPlayer mediaPlayer) {
                        handlePrepared(mediaPlayer);
                    }
                });
                mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(MediaPlayer mediaPlayer, int what, int extra) {
                        Log.w(TAG, "MediaPlayer error what=" + what + " extra=" + extra);
                        releasePlayer();
                        // 오류가 나도 배경화면이 검게 변하지 않도록 정적 이미지로 폴백
                        enableStaticFallback();
                        return true;
                    }
                });

                player = mp;
                mp.prepareAsync();
            } catch (Exception e) {
                Log.e(TAG, "MediaPlayer 준비 실패", e);
                try {
                    mp.release();
                } catch (Exception ignored) {
                }
                if (player == mp) {
                    player = null;
                }
                // 준비 단계에서 실패해도 정적 이미지로 폴백
                enableStaticFallback();
            }
        }

        private void handlePrepared(MediaPlayer mp) {
            if (released || mp != player) {
                return;
            }
            prepared = true;
            try {
                // 화면 꽉 채우기 (비율 유지하며 잘라내기)
                mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            } catch (Exception e) {
                Log.w(TAG, "video scaling mode 적용 실패", e);
            }
            applyVolume();
            if (visible) {
                pausedByFocus = false;
                ducked = false;
                requestFocusIfNeeded();
                applyVolume();
                resumePlayback();
            }
        }

        private void resumePlayback() {
            MediaPlayer mp = player;
            if (mp == null || !prepared || pausedByFocus || !visible) {
                return;
            }
            try {
                if (!mp.isPlaying()) {
                    mp.start();
                }
            } catch (Exception e) {
                Log.w(TAG, "재생 시작 실패", e);
            }
        }

        private void pausePlayback() {
            MediaPlayer mp = player;
            if (mp == null || !prepared) {
                return;
            }
            try {
                if (mp.isPlaying()) {
                    mp.pause();
                }
            } catch (Exception e) {
                Log.w(TAG, "일시정지 실패", e);
            }
        }

        // ---------------------------------------------------------------- 정적 이미지 폴백

        /** MediaPlayer 오류·저사양 기기에서도 검은 화면 대신 원래 캐릭터 그림을 보여 줍니다. */
        private void enableStaticFallback() {
            if (released) {
                return;
            }
            fallbackMode = true;
            prepared = false;
            drawStaticFallback();
        }

        private Bitmap getFallbackBitmap() {
            if (fallbackBitmap != null && !fallbackBitmap.isRecycled()) {
                return fallbackBitmap;
            }
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 2;
                fallbackBitmap = BitmapFactory.decodeResource(getResources(),
                        R.drawable.character_preview, options);
            } catch (Exception e) {
                Log.w(TAG, "정적 폴백 이미지 디코딩 실패", e);
                fallbackBitmap = null;
            }
            return fallbackBitmap;
        }

        private void releaseFallbackBitmap() {
            if (fallbackBitmap != null) {
                try {
                    fallbackBitmap.recycle();
                } catch (Exception ignored) {
                }
                fallbackBitmap = null;
            }
        }

        /** 캐릭터 그림을 화면 가득(가운데 기준 잘라내기) 그려서 배경화면이 검게 변하지 않게 합니다. */
        private void drawStaticFallback() {
            SurfaceHolder holder = surfaceHolder;
            if (holder == null) {
                return;
            }
            if (holder.getSurface() == null || !holder.getSurface().isValid()) {
                return;
            }
            Bitmap bitmap = getFallbackBitmap();
            if (bitmap == null) {
                return;
            }
            Canvas canvas = null;
            try {
                canvas = holder.lockCanvas();
                if (canvas == null) {
                    return;
                }
                int width = canvas.getWidth();
                int height = canvas.getHeight();
                if (width <= 0 || height <= 0) {
                    return;
                }
                float scale = Math.max((float) width / bitmap.getWidth(),
                        (float) height / bitmap.getHeight());
                float drawWidth = bitmap.getWidth() * scale;
                float drawHeight = bitmap.getHeight() * scale;
                float left = (width - drawWidth) / 2f;
                float top = (height - drawHeight) / 2f;

                canvas.drawColor(0xFFE7D7FB);
                canvas.drawBitmap(bitmap, null,
                        new RectF(left, top, left + drawWidth, top + drawHeight),
                        fallbackPaint);
            } catch (Exception e) {
                Log.w(TAG, "정적 이미지 폴백 그리기 실패", e);
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas);
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        private synchronized void releasePlayer() {
            prepared = false;
            MediaPlayer mp = player;
            player = null;
            if (mp == null) {
                return;
            }
            try {
                mp.setOnPreparedListener(null);
            } catch (Exception ignored) {
            }
            try {
                mp.setOnErrorListener(null);
            } catch (Exception ignored) {
            }
            try {
                mp.setSurface(null);
            } catch (Exception ignored) {
            }
            try {
                if (mp.isPlaying()) {
                    mp.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                mp.reset();
            } catch (Exception ignored) {
            }
            try {
                mp.release();
            } catch (Exception ignored) {
            }
        }
    }
}
