package com.incheol.redhair2027;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;

/**
 * 빨간 머리 캐릭터 앱의 첫 화면 (v4.0.0).
 * - v4.0.0: 캐릭터 선택 버튼 '빨간 머리 (3D)' / '한복 캐릭터' ("selected_character" 저장,
 *   기본 "redhair"). 누르면 미리보기 그림·인사말·터치 대사가 바뀌고, 실행 중인 라이브
 *   배경화면도 CharacterWallpaperService.updateCharacter() 로 즉시 새 영상으로 바뀜
 * - 상단 적용 상태 배지: WallpaperManager.getWallpaperInfo() 로 이 앱의 라이브 배경화면이
 *   지금 적용 중인지 확인해 '● 배경화면 적용 중' / '○ 미적용' 표시 (onResume·적용/해제 후 갱신)
 * - 소리 상태 칩: '🔊 소리 켜짐' / '🔇 무음' (SharedPreferences redhair_prefs / sound_enabled 와 동기화, 기본 ON)
 * - 말풍선: GreetingHelper.getEntryGreeting(character, slot) — 신정·설날에만 새해 인사, 평소엔 시간대별 인사
 * - 정지 이미지 캐릭터 (숨쉬기 애니메이션 1.0↔1.025)
 * - 캐릭터를 톡 누르면 누른 위치(정규화 nx, ny)를 머리·얼굴·손·몸·발 5부위로 나눠
 *   부위별 대사 4종을 순환하고, 누른 자리에서 반짝이가 퍼지며 말풍선 옆에 [머리] 같은
 *   작은 부위 이름표 칩이 톡 나타나요 (700ms 디바운스)
 * - '적용하기' 버튼 → 고른 캐릭터를 저장한 뒤 CharacterWallpaperService 라이브 배경화면 설정 화면 열기
 * - '적용 해제' 버튼 → WallpaperManager.clear() 로 원래 기본 배경화면으로 복귀
 *   (Android 14·일부 삼성 기기에서 예외가 나면 기본 배경화면 선택 화면/안내 토스트로 대체)
 */
public class MainActivity extends Activity {

    private static final String KEY_TAP_COUNT = "tap_count";

    private static final int GREETING_SLOT_COUNT = 4;
    private static final long TAP_DEBOUNCE_MS = 700L;
    private static final float BREATH_SCALE = 1.025f;
    private static final long BREATH_DURATION_MS = 1800L;

    private SharedPreferences prefs;
    private TextView speechBubble;
    private TextView partTag;
    private TextView wallpaperBadge;
    private TextView soundChip;
    private FrameLayout characterFrame;
    private ImageView characterImage;
    private TextView hintLine;
    private TextView selectRedhairBtn;
    private TextView selectHanbokBtn;
    private Switch soundSwitch;

    /** v4.0.0: 지금 고른 캐릭터 ("redhair" | "hanbok", SharedPreferences selected_character) */
    private String selectedCharacter = CharacterWallpaperService.DEFAULT_CHARACTER;

    /** 말풍선 인사 슬롯 (신정·설날 새해 인사 4줄 순환용, 평소에는 0) */
    private int greetSlot = 0;
    /** 부위별로 다음에 보여 줄 대사 번호 (5부위 × 4종 순환) */
    private final int[] partTapIndex = new int[GreetingHelper.BodyPart.values().length];
    /** 지금 말풍선에 부위별 대사가 떠 있으면 그 부위, 첫 인사면 null */
    private GreetingHelper.BodyPart lastShownPart = null;
    private int tapCount = 0;
    private boolean updatingSwitch = false;
    private long lastTapTimeMs = -TAP_DEBOUNCE_MS * 2L;
    private ValueAnimator breathAnimator;
    private boolean resumed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(CharacterWallpaperService.PREFS_NAME, MODE_PRIVATE);

        speechBubble = findViewById(R.id.speechBubble);
        partTag = findViewById(R.id.partTag);
        wallpaperBadge = findViewById(R.id.wallpaperBadge);
        soundChip = findViewById(R.id.soundChip);
        characterFrame = findViewById(R.id.characterFrame);
        characterImage = findViewById(R.id.characterImage);
        hintLine = findViewById(R.id.hintLine);
        selectRedhairBtn = findViewById(R.id.selectRedhairBtn);
        selectHanbokBtn = findViewById(R.id.selectHanbokBtn);
        soundSwitch = findViewById(R.id.soundSwitch);
        TextView applyBtn = findViewById(R.id.applyWallpaperBtn);
        TextView clearBtn = findViewById(R.id.clearWallpaperBtn);

        // v4.0.0: 저장된 캐릭터 복원 (기본 빨간 머리 3D)
        selectedCharacter = CharacterWallpaperService.normalizeCharacter(
                prefs.getString(CharacterWallpaperService.KEY_CHARACTER, CharacterWallpaperService.DEFAULT_CHARACTER));
        updateCharacterUi();
        selectRedhairBtn.setOnClickListener(v -> selectCharacter(CharacterWallpaperService.CHARACTER_REDHAIR));
        selectHanbokBtn.setOnClickListener(v -> selectCharacter(CharacterWallpaperService.CHARACTER_HANBOK));

        // 첫 말풍선은 신정·설날이면 새해 인사, 평소엔 시간대별 인사
        greetSlot = 0;
        lastShownPart = null;
        speechBubble.setText(GreetingHelper.getEntryGreeting(selectedCharacter, greetSlot));
        partTag.setVisibility(View.GONE);
        tapCount = prefs.getInt(KEY_TAP_COUNT, 0);
        updateHint();

        // 소리 스위치: 기본값 true (인철님이 "브금도 그대로" 요청)
        updatingSwitch = true;
        soundSwitch.setChecked(prefs.getBoolean(CharacterWallpaperService.KEY_SOUND, true));
        updatingSwitch = false;
        updateSoundChip(soundSwitch.isChecked());

        soundSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (updatingSwitch) {
                return;
            }
            prefs.edit().putBoolean(CharacterWallpaperService.KEY_SOUND, isChecked).apply();
            CharacterWallpaperService.updateSound(isChecked);
            updateSoundChip(isChecked);
            Toast.makeText(MainActivity.this,
                    isChecked ? R.string.toast_sound_on : R.string.toast_sound_off,
                    Toast.LENGTH_SHORT).show();
        });

        // 소리 상태 칩을 눌러도 소리 켜기/끄기 전환
        soundChip.setOnClickListener(v -> soundSwitch.setChecked(!soundSwitch.isChecked()));

        applyBtn.setOnClickListener(v -> {
            // 적용하기 전에 고른 캐릭터를 한 번 더 저장하고, 실행 중인 배경화면에도 반영
            prefs.edit().putString(CharacterWallpaperService.KEY_CHARACTER, selectedCharacter).apply();
            CharacterWallpaperService.updateCharacter(selectedCharacter);
            applyLiveWallpaper();
            // 배경화면 설정 화면에서 돌아오면 onResume 에서 배지가 갱신돼요
            speechBubble.postDelayed(this::refreshWallpaperBadge, 400);
        });
        clearBtn.setOnClickListener(v -> clearLiveWallpaper());

        // 캐릭터 이미지 안에서 누른 위치(정규화 nx, ny)로 정확한 부위를 찾아요
        characterImage.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP) {
                int width = v.getWidth();
                int height = v.getHeight();
                if (width > 0 && height > 0) {
                    float nx = clamp01(event.getX() / (float) width);
                    float ny = clamp01(event.getY() / (float) height);
                    // 반짝이는 characterFrame 기준 좌표에 띄워요 (이미지가 프레임을 꽉 채움)
                    float cx = characterImage.getX() + event.getX();
                    float cy = characterImage.getY() + event.getY();
                    onCharacterTapped(nx, ny, cx, cy);
                }
            }
            return true;
        });

        // 말풍선을 누르면 첫 인사(신정·설날이면 새해 인사 4줄)를 다시 건네요
        speechBubble.setOnClickListener(v -> onBubbleTapped());
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (prefs == null || soundSwitch == null) {
            return;
        }
        boolean saved = prefs.getBoolean(CharacterWallpaperService.KEY_SOUND, true);
        if (soundSwitch.isChecked() != saved) {
            updatingSwitch = true;
            soundSwitch.setChecked(saved);
            updatingSwitch = false;
        }
        updateSoundChip(saved);
        refreshWallpaperBadge();

        // 다른 곳에서 캐릭터가 바뀌었을 수 있으니 저장값과 맞추기
        String savedCharacter = CharacterWallpaperService.normalizeCharacter(
                prefs.getString(CharacterWallpaperService.KEY_CHARACTER, CharacterWallpaperService.DEFAULT_CHARACTER));
        if (!savedCharacter.equals(selectedCharacter)) {
            selectedCharacter = savedCharacter;
            Arrays.fill(partTapIndex, 0);
            updateCharacterUi();
            lastShownPart = null;
            partTag.setVisibility(View.GONE);
        }

        // 첫 인사가 떠 있으면 돌아왔을 때 날짜·시각이 바뀌었을 수 있으니 갱신
        if (lastShownPart == null) {
            speechBubble.setText(GreetingHelper.getEntryGreeting(selectedCharacter, greetSlot));
        }
        startBreathing();
    }

    @Override
    protected void onPause() {
        resumed = false;
        stopBreathing();
        if (characterImage != null) {
            characterImage.animate().cancel();
            characterImage.setScaleX(1f);
            characterImage.setScaleY(1f);
            characterImage.setTranslationY(0f);
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopBreathing();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- 캐릭터 선택 (v4.0.0)

    /** 캐릭터 버튼을 눌렀을 때: 저장 → 미리보기·인사말·대사 교체 → 실행 중 배경화면도 즉시 교체 */
    private void selectCharacter(String character) {
        String normalized = CharacterWallpaperService.normalizeCharacter(character);
        boolean changed = !normalized.equals(selectedCharacter);
        selectedCharacter = normalized;

        // 선택한 캐릭터를 바로 저장 (적용하기를 누르지 않아도 실행 중 배경화면에 반영)
        prefs.edit().putString(CharacterWallpaperService.KEY_CHARACTER, normalized).apply();
        updateCharacterUi();

        if (!changed) {
            return;
        }

        // 새 캐릭터에 맞춰 대사 순환과 첫 인사를 처음부터
        Arrays.fill(partTapIndex, 0);
        greetSlot = 0;
        lastShownPart = null;
        partTag.setVisibility(View.GONE);
        speechBubble.setText(GreetingHelper.getEntryGreeting(selectedCharacter, greetSlot));
        animateBubble();
        bounceCharacter();
        spawnSparkles(characterFrame.getWidth() / 2f, characterFrame.getHeight() * 0.42f);

        // 이미 실행 중인 라이브 배경화면의 영상도 바로 새 캐릭터로 바꿔 재생
        CharacterWallpaperService.updateCharacter(selectedCharacter);

        Toast.makeText(this,
                GreetingHelper.isHanbok(selectedCharacter)
                        ? R.string.toast_character_hanbok
                        : R.string.toast_character_redhair,
                Toast.LENGTH_SHORT).show();
    }

    /** 선택한 캐릭터에 맞게 미리보기 그림과 버튼 강조 표시를 갱신 */
    private void updateCharacterUi() {
        boolean hanbok = GreetingHelper.isHanbok(selectedCharacter);
        characterImage.setImageResource(hanbok
                ? R.drawable.hanbok_preview
                : R.drawable.character_preview);
        int descRes = hanbok ? R.string.character_desc_hanbok : R.string.character_desc;
        characterImage.setContentDescription(getString(descRes));
        characterFrame.setContentDescription(getString(descRes));

        int activeColor = Color.WHITE;
        int inactiveColor = getColor(R.color.ink_soft);
        selectRedhairBtn.setBackgroundResource(hanbok
                ? R.drawable.bg_selector_inactive
                : R.drawable.bg_selector_active);
        selectHanbokBtn.setBackgroundResource(hanbok
                ? R.drawable.bg_selector_active
                : R.drawable.bg_selector_inactive);
        selectRedhairBtn.setTextColor(hanbok ? inactiveColor : activeColor);
        selectHanbokBtn.setTextColor(hanbok ? activeColor : inactiveColor);
        selectRedhairBtn.setSelected(!hanbok);
        selectHanbokBtn.setSelected(hanbok);
    }

    // ---------------------------------------------------------------- 인사 · 탭

    private float clamp01(float value) {
        if (value < 0f) {
            return 0f;
        }
        if (value > 1f) {
            return 1f;
        }
        return value;
    }

    /** 캐릭터의 부위를 톡 눌렀을 때: 그 부위의 다음 대사 + [부위] 이름표 + 반짝이 */
    private void onCharacterTapped(float nx, float ny, float cx, float cy) {
        long now = SystemClock.uptimeMillis();
        if (now - lastTapTimeMs < TAP_DEBOUNCE_MS) {
            return;
        }
        lastTapTimeMs = now;

        GreetingHelper.BodyPart part = GreetingHelper.bodyPartFor(nx, ny);
        int index = partTapIndex[part.ordinal()];
        partTapIndex[part.ordinal()] = index + 1;
        lastShownPart = part;

        speechBubble.setText(GreetingHelper.getTouchGreeting(selectedCharacter, part, index));
        showPartTag(GreetingHelper.getPartLabel(part));
        animateBubble();
        bounceCharacter();
        spawnSparkles(cx, cy);

        tapCount++;
        updateHint();
        prefs.edit().putInt(KEY_TAP_COUNT, tapCount).apply();
    }

    /** 말풍선 탭 → 첫 인사 (신정·설날이면 새해 인사 4줄 순환, 평소엔 시간대별 인사) */
    private void onBubbleTapped() {
        long now = SystemClock.uptimeMillis();
        if (now - lastTapTimeMs < TAP_DEBOUNCE_MS) {
            return;
        }
        lastTapTimeMs = now;

        greetSlot = (greetSlot + 1) % GREETING_SLOT_COUNT;
        lastShownPart = null;
        speechBubble.setText(GreetingHelper.getEntryGreeting(selectedCharacter, greetSlot));
        partTag.setVisibility(View.GONE);
        animateBubble();
        bounceCharacter();
        spawnSparkles(characterFrame.getWidth() / 2f, characterFrame.getHeight() * 0.42f);

        tapCount++;
        updateHint();
        prefs.edit().putInt(KEY_TAP_COUNT, tapCount).apply();
    }

    /** 말풍선 옆에 작은 부위 이름표 칩([머리]·[얼굴]·[손]·[몸]·[발])을 톡 띄워요 */
    private void showPartTag(String label) {
        if (partTag == null) {
            return;
        }
        partTag.setText("[" + label + "]");
        partTag.setVisibility(View.VISIBLE);
        partTag.animate().cancel();
        partTag.setScaleX(0.7f);
        partTag.setScaleY(0.7f);
        partTag.setAlpha(0.55f);
        partTag.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(240)
                .setInterpolator(new OvershootInterpolator(1.8f))
                .start();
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

    /** 숨쉬기(1.0↔1.025) 애니메이션을 잠시 멈추고 톡 튀는 바운스 후 다시 숨쉬기 */
    private void bounceCharacter() {
        stopBreathing();
        characterImage.animate().cancel();
        characterImage.setScaleX(1f);
        characterImage.setScaleY(1f);
        characterImage.setTranslationY(0f);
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
                        .withEndAction(this::startBreathing)
                        .start())
                .start();
    }

    /** 정지 이미지 캐릭터의 은은한 숨쉬기 스케일 애니메이션 */
    private void startBreathing() {
        if (!resumed || characterImage == null) {
            return;
        }
        if (breathAnimator != null && breathAnimator.isRunning()) {
            return;
        }
        breathAnimator = ValueAnimator.ofFloat(1.0f, BREATH_SCALE);
        breathAnimator.setDuration(BREATH_DURATION_MS);
        breathAnimator.setRepeatCount(ValueAnimator.INFINITE);
        breathAnimator.setRepeatMode(ValueAnimator.REVERSE);
        breathAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        breathAnimator.addUpdateListener(animation -> {
            float scale = (float) animation.getAnimatedValue();
            characterImage.setScaleX(scale);
            characterImage.setScaleY(scale);
        });
        breathAnimator.start();
    }

    private void stopBreathing() {
        if (breathAnimator != null) {
            breathAnimator.cancel();
            breathAnimator = null;
        }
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

    // ---------------------------------------------------------------- 상태 배지 · 소리 칩

    /** 이 앱의 라이브 배경화면이 지금 적용 중인지 확인 */
    private boolean isWallpaperActive() {
        try {
            WallpaperManager manager = WallpaperManager.getInstance(this);
            WallpaperInfo info = manager.getWallpaperInfo();
            if (info == null) {
                return false;
            }
            ComponentName expected = new ComponentName(this, CharacterWallpaperService.class);
            String serviceName = info.getServiceName();
            if (!getPackageName().equals(info.getPackageName()) || serviceName == null) {
                return false;
            }
            return serviceName.equals(expected.getClassName())
                    || serviceName.equals(expected.getShortClassName());
        } catch (Exception e) {
            return false;
        }
    }

    private void refreshWallpaperBadge() {
        if (wallpaperBadge == null) {
            return;
        }
        boolean active = isWallpaperActive();
        wallpaperBadge.setText(active ? R.string.status_active : R.string.status_inactive);
        wallpaperBadge.setBackgroundResource(active
                ? R.drawable.bg_badge_active
                : R.drawable.bg_badge_inactive);
        wallpaperBadge.setTextColor(active
                ? Color.WHITE
                : getColor(R.color.badge_inactive_text));
    }

    private void updateSoundChip(boolean soundOn) {
        if (soundChip == null) {
            return;
        }
        soundChip.setText(soundOn ? R.string.sound_chip_on : R.string.sound_chip_off);
        soundChip.setBackgroundResource(soundOn
                ? R.drawable.bg_chip_on
                : R.drawable.bg_chip_off);
        soundChip.setTextColor(soundOn
                ? Color.WHITE
                : getColor(R.color.badge_inactive_text));
    }

    // ---------------------------------------------------------------- 배경화면 적용 · 해제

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
            refreshWallpaperBadge();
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
        speechBubble.postDelayed(this::refreshWallpaperBadge, 400);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
