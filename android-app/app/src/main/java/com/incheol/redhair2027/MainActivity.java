package com.incheol.redhair2027;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 빨간 머리 캐릭터 앱의 첫 화면.
 * - 새해 인사 말풍선 + 정지 이미지 캐릭터 (톡 누르면 반짝이·바운스 + 인사 순환)
 * - '적용하기' 버튼 → CharacterWallpaperService 라이브 배경화면 설정 화면 열기
 * - '적용 해제' 버튼 → WallpaperManager.clear() 로 원래 기본 배경화면으로 복귀
 *   (Android 14·일부 삼성 기기에서 예외가 나면 기본 배경화면 선택 화면/안내 토스트로 대체)
 * - '배경화면 소리(브금) 켜기' 스위치 → SharedPreferences("sound_enabled") 에 저장하고
 *   살아 있는 배경화면 엔진에 즉시 반영
 */
public class MainActivity extends Activity {

    private static final String KEY_GREET_INDEX = "greet_index";
    private static final String KEY_TAP_COUNT = "tap_count";

    private static final int[] GREETINGS = {
            R.string.greeting_0,
            R.string.greeting_1,
            R.string.greeting_2,
            R.string.greeting_3,
            R.string.greeting_4,
            R.string.greeting_5
    };

    private SharedPreferences prefs;
    private TextView speechBubble;
    private FrameLayout characterFrame;
    private ImageView characterImage;
    private TextView hintLine;
    private Switch soundSwitch;

    private int greetIndex = 0;
    private int tapCount = 0;
    private float lastTouchX = -1f;
    private float lastTouchY = -1f;
    private boolean updatingSwitch = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(CharacterWallpaperService.PREFS_NAME, MODE_PRIVATE);

        speechBubble = findViewById(R.id.speechBubble);
        characterFrame = findViewById(R.id.characterFrame);
        characterImage = findViewById(R.id.characterImage);
        hintLine = findViewById(R.id.hintLine);
        soundSwitch = findViewById(R.id.soundSwitch);
        TextView applyBtn = findViewById(R.id.applyWallpaperBtn);
        TextView clearBtn = findViewById(R.id.clearWallpaperBtn);

        greetIndex = prefs.getInt(KEY_GREET_INDEX, 0);
        if (greetIndex < 0 || greetIndex >= GREETINGS.length) {
            greetIndex = 0;
        }
        tapCount = prefs.getInt(KEY_TAP_COUNT, 0);
        speechBubble.setText(GREETINGS[greetIndex]);
        updateHint();

        // 소리 스위치: 기본값 true (인철님이 "브금도 그대로" 요청)
        updatingSwitch = true;
        soundSwitch.setChecked(prefs.getBoolean(CharacterWallpaperService.KEY_SOUND, true));
        updatingSwitch = false;
        soundSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingSwitch) {
                return;
            }
            prefs.edit().putBoolean(CharacterWallpaperService.KEY_SOUND, isChecked).apply();
            CharacterWallpaperService.updateSound(isChecked);
            Toast.makeText(MainActivity.this,
                    isChecked ? R.string.toast_sound_on : R.string.toast_sound_off,
                    Toast.LENGTH_SHORT).show();
        });

        applyBtn.setOnClickListener(v -> applyLiveWallpaper());
        clearBtn.setOnClickListener(v -> clearLiveWallpaper());

        characterFrame.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                lastTouchX = event.getX();
                lastTouchY = event.getY();
            }
            return false;
        });
        characterFrame.setOnClickListener(v -> onCharacterTapped());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs == null || soundSwitch == null) {
            return;
        }
        boolean saved = prefs.getBoolean(CharacterWallpaperService.KEY_SOUND, true);
        if (soundSwitch.isChecked() != saved) {
            updatingSwitch = true;
            soundSwitch.setChecked(saved);
            updatingSwitch = false;
        }
    }

    private void onCharacterTapped() {
        greetIndex = (greetIndex + 1) % GREETINGS.length;
        tapCount++;
        speechBubble.setText(GREETINGS[greetIndex]);
        animateBubble();
        bounceCharacter();

        float cx = lastTouchX >= 0f ? lastTouchX : characterFrame.getWidth() / 2f;
        float cy = lastTouchY >= 0f ? lastTouchY : characterFrame.getHeight() * 0.42f;
        spawnSparkles(cx, cy);

        updateHint();
        prefs.edit()
                .putInt(KEY_GREET_INDEX, greetIndex)
                .putInt(KEY_TAP_COUNT, tapCount)
                .apply();
    }

    private void updateHint() {
        if (tapCount > 0) {
            hintLine.setText(getString(R.string.hint_tapped, tapCount));
        } else {
            hintLine.setText(R.string.hint_tap);
        }
    }

    private void animateBubble() {
        speechBubble.animate().cancel();
        speechBubble.setScaleX(0.86f);
        speechBubble.setScaleY(0.86f);
        speechBubble.setAlpha(0.7f);
        speechBubble.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(320)
                .setInterpolator(new OvershootInterpolator(1.6f))
                .start();
    }

    private void bounceCharacter() {
        characterImage.animate().cancel();
        characterImage.animate()
                .scaleX(1.06f)
                .scaleY(1.06f)
                .translationY(-dp(8f))
                .setDuration(150)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> characterImage.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setDuration(240)
                        .setInterpolator(new OvershootInterpolator(2.0f))
                        .start())
                .start();
    }

    /** 누른 자리에서 반짝이 별들이 톡 퍼지며 사라지는 효과 */
    private void spawnSparkles(float cx, float cy) {
        final String[] glyphs = {"\u2726", "\u2605", "\u2727"}; // ✦ ★ ✧
        final int[] colors = {Color.WHITE, 0xFFFFD86B};
        final int count = 8;
        final float startAlpha = 0f;

        for (int i = 0; i < count; i++) {
            final TextView star = new TextView(this);
            star.setText(glyphs[i % glyphs.length]);
            star.setTextColor(colors[i % 2]);
            star.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 + (i % 3) * 4);
            star.setAlpha(startAlpha);
            star.setScaleX(0.4f);
            star.setScaleY(0.4f);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Math.round(cx) - Math.round(dp(12f));
            lp.topMargin = Math.round(cy) - Math.round(dp(12f));
            characterFrame.addView(star, lp);

            double angle = (Math.PI * 2 * i) / count + (Math.random() - 0.5) * 0.4;
            float dist = dp(46f + (float) Math.random() * 38f);
            final float dx = (float) (Math.cos(angle) * dist);
            final float dy = (float) (Math.sin(angle) * dist);

            star.animate()
                    .alpha(1f)
                    .scaleX(1.15f)
                    .scaleY(1.15f)
                    .translationX(dx * 0.55f)
                    .translationY(dy * 0.55f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> star.animate()
                            .alpha(0f)
                            .scaleX(0.6f)
                            .scaleY(0.6f)
                            .translationX(dx)
                            .translationY(dy)
                            .setDuration(480)
                            .setInterpolator(new DecelerateInterpolator())
                            .withEndAction(() -> characterFrame.removeView(star))
                            .start())
                    .start();
        }
    }

    /** 라이브 배경화면 설정 화면 열기 (지원 안 하면 목록 화면으로 대체) */
    private void applyLiveWallpaper() {
        ComponentName component = new ComponentName(this, CharacterWallpaperService.class);

        Intent direct = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        direct.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component);
        try {
            startActivity(direct);
            return;
        } catch (Exception ignored) {
            // 일부 기기에서는 바로 열리지 않아요 → 아래 라이브 배경화면 목록으로 시도
        }

        Intent chooser = new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
        chooser.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component);
        try {
            startActivity(chooser);
        } catch (Exception ignored) {
            Toast.makeText(this, R.string.toast_wallpaper_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    /** 라이브 배경화면 해제: 원래 기본 배경화면으로 복귀 */
    private void clearLiveWallpaper() {
        try {
            WallpaperManager manager = WallpaperManager.getInstance(this);
            manager.clear();
            Toast.makeText(this, R.string.toast_wallpaper_cleared, Toast.LENGTH_LONG).show();
            return;
        } catch (Exception clearError) {
            // Android 14 / 일부 삼성 기기 등에서는 clear() 가 막혀 있을 수 있음
        }

        // 대체 1: 시스템 기본 배경화면 선택 화면 열기
        try {
            Intent choose = new Intent(Intent.ACTION_SET_WALLPAPER);
            startActivity(choose);
            Toast.makeText(this, R.string.toast_wallpaper_clear_fallback, Toast.LENGTH_LONG).show();
        } catch (Exception chooserError) {
            // 대체 2: 직접 바꿀 수 없을 때는 설정 경로만 안내
            Toast.makeText(this, R.string.toast_wallpaper_clear_failed, Toast.LENGTH_LONG).show();
        }
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
