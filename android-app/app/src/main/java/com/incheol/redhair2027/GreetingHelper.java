package com.incheol.redhair2027;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * 캐릭터 v4.0.0 인사말 도우미 (빨간 머리(3D) · 한복 캐릭터 2종 지원).
 *
 * 1) 계절(신정·설날) 인사: Asia/Seoul 기준으로 1월 1일(신정)과 설날 연휴(2027-02-06~08,
 *    2028-01-25~27, 2029-02-12~14)에만 새해 인사를 보여 줍니다. 그 밖의 평소 날에는
 *    새해 인사가 절대 나오지 않고 시간대별 인사만 나옵니다.
 * 2) 시간대별 인사: 아침 05~11시 / 오후 12~17시 / 저녁 18~04시. 캐릭터마다 말투가 달라요.
 * 3) 부위별 터치 대사: 캐릭터를 누른 위치(정규화 nx, ny)를 머리·얼굴·손·몸·발 5부위로
 *    나누고, 부위마다 4종씩 서로 다른 다정한 대사를 순서대로 돌려 줍니다.
 *    캐릭터(redhair / hanbok)마다 어울리는 대사 5부위 × 4종이 따로 있어요.
 *    (character 를 안 넘기는 예전 메서드는 기본값 redhair 로 동작합니다.)
 */
public final class GreetingHelper {

    /** 캐릭터 선택 값 (SharedPreferences selected_character) */
    public static final String CHARACTER_REDHAIR = "redhair";
    public static final String CHARACTER_HANBOK = "hanbok";

    /** 캐릭터 부위 — 터치한 위치(정규화 nx, ny)에 따라 나뉩니다. */
    public enum BodyPart {
        HEAD, FACE, HAND, BODY, LEGS
    }

    /** 부위별 터치 대사 개수 (5부위 × 4종) */
    public static final int TOUCH_LINE_COUNT = 4;

    private static final TimeZone KST = TimeZone.getTimeZone("Asia/Seoul");

    // 부위 이름표 (말풍선 옆 [머리] / [얼굴] / [손] / [몸] / [발])
    private static final String LABEL_HEAD = "머리";
    private static final String LABEL_FACE = "얼굴";
    private static final String LABEL_HAND = "손";
    private static final String LABEL_BODY = "몸";
    private static final String LABEL_LEGS = "발";

    // 신정·설날에만 보여 주는 새해 인사 4줄
    private static final String NEW_YEAR_2027 = "인철님, 2027년 새해 복 많이 받으세요!";
    private static final String[] SEASONAL_GREETINGS = {
            NEW_YEAR_2027,
            "새해 복 많이 받으세요, 인철님! 올해도 건강하세요!",
            "행운의 별 하나 드릴게요, 쏙!",
            "오늘처럼 추운 날엔 손발 따뜻하게요!"
    };

    // 평소 시간대별 인사 (아침 05~11 / 오후 12~17 / 저녁 18~04) — 빨간 머리 캐릭터
    private static final String MORNING_GREETING = "좋은 아침이에요, 인철님! 오늘도 따뜻한 하루 보내세요!";
    private static final String AFTERNOON_GREETING = "반가워요, 인철님! 오늘도 기분 좋은 하루 보내세요!";
    private static final String EVENING_GREETING = "오늘 하루도 고생 많으셨어요, 인철님! 편안한 밤 되세요!";

    // 평소 시간대별 인사 — 한복 캐릭터
    private static final String HANBOK_MORNING_GREETING = "좋은 아침이에요, 인철님! 한복 곱게 차려입고 인사드려요!";
    private static final String HANBOK_AFTERNOON_GREETING = "반가워요, 인철님! 살랑살랑 한복 소매 흔들며 왔어요!";
    private static final String HANBOK_EVENING_GREETING = "오늘 하루도 고생 많으셨어요, 인철님! 편안한 밤 되세요!";

    // 빨간 머리 캐릭터 부위별 터치 대사 5부위 × 4종
    private static final String[] HEAD_LINES = {
            "머리 쓰담쓰담! 기분 좋아요, 인철님!",
            "앗, 머리 헝클어졌나 봐요~ 살살 쓸어 주세요!",
            "보송보송한 빨간 머리, 만져 주셔서 기뻐요!",
            "머리 위에 별이 반짝! 오늘도 좋은 일만 가득하세요!"
    };

    private static final String[] FACE_LINES = {
            "볼 톡! 인철님, 저 여기 있어요~",
            "앙, 간지러워요~ 얼굴에 하트가 콕!",
            "까알갛게 웃는 얼굴 보니 기분 좋아요!",
            "얼굴 한번 봐 주셨네요, 오늘 더 예쁘게 웃어 볼게요!"
    };

    private static final String[] HAND_LINES = {
            "하이파이브! 짝! 오늘도 힘내세요!",
            "손 잡아 주셔서 따뜻해요, 인철님!",
            "에이, 짝! 우리 인사했어요~ 또 만나요!",
            "손끝까지 반짝반짝! 좋은 기운 받아 가세요!"
    };

    private static final String[] BODY_LINES = {
            "멜빵바지 어때요? 편하고 귀엽죠!",
            "응원해 주셔서 고마워요! 오늘도 파이팅!",
            "포근한 니트 덕분에 따뜻해요~",
            "인철님 곁에서 든든하게 서 있을게요!"
    };

    private static final String[] LEGS_LINES = {
            "발끝 톡! 지금 막 걸어 왔어요~",
            "한 걸음, 두 걸음! 인철님 쪽으로 갈게요!",
            "분홍 운동화, 귀엽죠? 신나게 걸어 볼까요!",
            "다리야 힘내라! 오늘도 가볍게 출발해요!"
    };

    // 한복 캐릭터 부위별 터치 대사 5부위 × 4종 (땋은 머리·꽃 머리핀·꽃자수 치마·고운 버선)
    private static final String[] HANBOK_HEAD_LINES = {
            "땋은 머리랑 꽃 머리핀 예쁘죠! 쓰담쓰담 고마워요~",
            "앗, 꽃 머리핀 살짝 흔들렸어요~ 예쁘게 해 드릴게요!",
            "땋은 머리 보송보송하게 잘 땄어요, 인철님!",
            "머리 위에 꽃이 반짝! 오늘도 예쁜 하루 보내세요!"
    };

    private static final String[] HANBOK_FACE_LINES = {
            "볼 톡! 한복 입으니 얼굴이 더 환해 보이나요?",
            "앙, 간지러워요~ 발그레한 볼에 하트가 콕!",
            "수줍게 웃는 얼굴 어때요, 인철님?",
            "얼굴 봐 주셔서 감사해요! 더 환하게 웃어 볼게요!"
    };

    private static final String[] HANBOK_HAND_LINES = {
            "하이파이브! 고운 한복 소매가 살랑~",
            "손 잡아 주셔서 따뜻해요, 인철님!",
            "깍지 끼고 세배 한번 올려 볼까요? 복 많이 받으세요!",
            "손끝까지 곱게 다듬었어요! 좋은 기운 받아 가세요!"
    };

    private static final String[] HANBOK_BODY_LINES = {
            "한복 저고리·꽃자수 치마 어때요? 곱죠!",
            "고운 저고리 색감 마음에 드시나요?",
            "꽃자수 치마가 살랑살랑~ 예쁘게 봐 주셔서 감사해요!",
            "인철님 곁에 곱게 서 있을게요!"
    };

    private static final String[] HANBOK_LEGS_LINES = {
            "살랑살랑 걸어 왔어요~ 발끝 톡!",
            "한 걸음, 두 걸음! 고운 버선 신고 인철님 쪽으로 갈게요!",
            "꽃신 소리 들리셨나요? 예쁘게 걸어 볼게요!",
            "치맛자락 살랑이며 오늘도 가볍게 출발해요!"
    };

    private GreetingHelper() {
    }

    // ---------------------------------------------------------------- 캐릭터 값

    /** selected_character 값을 정리합니다 (redhair / hanbok, 그 밖의 값은 redhair 기본값) */
    public static String normalizeCharacter(String character) {
        if (CHARACTER_HANBOK.equalsIgnoreCase(character)) {
            return CHARACTER_HANBOK;
        }
        return CHARACTER_REDHAIR;
    }

    public static boolean isHanbok(String character) {
        return CHARACTER_HANBOK.equals(normalizeCharacter(character));
    }

    // ---------------------------------------------------------------- 신정 · 설날

    /** 지금이 신정(1월 1일) 또는 설날 연휴인지 (Asia/Seoul 기준) */
    public static boolean isNewYearSeason() {
        return isNewYearSeason(Calendar.getInstance(KST));
    }

    /**
     * 주어진 시각이 신정(1월 1일) 또는 설날 연휴인지 Asia/Seoul 기준으로 판단합니다.
     * 설날 연휴: 2027-02-06~08, 2028-01-25~27, 2029-02-12~14 (그 밖의 날은 모두 false)
     */
    public static boolean isNewYearSeason(Calendar now) {
        if (now == null) {
            return false;
        }
        Calendar kst = toKst(now);
        int year = kst.get(Calendar.YEAR);
        int month = kst.get(Calendar.MONTH) + 1; // 1~12
        int day = kst.get(Calendar.DAY_OF_MONTH);

        // 신정: 매년 1월 1일
        if (month == 1 && day == 1) {
            return true;
        }
        // 설날 연휴 (설날 당일 포함 3일)
        if (year == 2027) {
            return month == 2 && day >= 6 && day <= 8;
        }
        if (year == 2028) {
            return month == 1 && day >= 25 && day <= 27;
        }
        if (year == 2029) {
            return month == 2 && day >= 12 && day <= 14;
        }
        return false;
    }

    // ---------------------------------------------------------------- 첫 인사

    /** 절전 해제·새 화면 복귀·첫 화면 진입 때 보여 줄 인사 (신정·설날이면 새해 인사) */
    public static String getEntryGreeting() {
        return getEntryGreeting(CHARACTER_REDHAIR, Calendar.getInstance(KST), 0);
    }

    /** 절전 해제·새 화면 복귀 인사 (slot 으로 새해 인사 4줄을 돌려 볼 수 있음) */
    public static String getEntryGreeting(int slot) {
        return getEntryGreeting(CHARACTER_REDHAIR, Calendar.getInstance(KST), slot);
    }

    /** 주어진 시각 기준 첫 인사 */
    public static String getEntryGreeting(Calendar now, int slot) {
        return getEntryGreeting(CHARACTER_REDHAIR, now, slot);
    }

    /** 캐릭터별 절전 해제·새 화면 복귀 인사 */
    public static String getEntryGreeting(String character, int slot) {
        return getEntryGreeting(character, Calendar.getInstance(KST), slot);
    }

    /** 캐릭터별 첫 인사 (신정·설날이면 새해 인사 4줄, 평소엔 캐릭터에 맞는 시간대별 인사) */
    public static String getEntryGreeting(String character, Calendar now, int slot) {
        if (isNewYearSeason(now)) {
            int year = toKst(now).get(Calendar.YEAR);
            int index = Math.floorMod(slot, SEASONAL_GREETINGS.length);
            if (index == 0 && year != 2027) {
                return "인철님, " + year + "년 새해 복 많이 받으세요!";
            }
            return SEASONAL_GREETINGS[index];
        }
        return timeOfDayGreeting(character, now);
    }

    /** 평소 시간대별 인사: 아침 05~11 / 오후 12~17 / 저녁 18~04 (기본 빨간 머리 캐릭터) */
    public static String timeOfDayGreeting(Calendar now) {
        return timeOfDayGreeting(CHARACTER_REDHAIR, now);
    }

    /** 캐릭터별 평소 시간대별 인사: 아침 05~11 / 오후 12~17 / 저녁 18~04 */
    public static String timeOfDayGreeting(String character, Calendar now) {
        int hour = toKst(now == null ? Calendar.getInstance(KST) : now)
                .get(Calendar.HOUR_OF_DAY);
        boolean hanbok = isHanbok(character);
        if (hour >= 5 && hour < 12) {
            return hanbok ? HANBOK_MORNING_GREETING : MORNING_GREETING;
        }
        if (hour >= 12 && hour < 18) {
            return hanbok ? HANBOK_AFTERNOON_GREETING : AFTERNOON_GREETING;
        }
        return hanbok ? HANBOK_EVENING_GREETING : EVENING_GREETING;
    }

    /** 시간대별 인사 개수 (아침·오후·저녁 3종) */
    public static int timeOfDayGreetingCount() {
        return 3;
    }

    // ---------------------------------------------------------------- 부위별 터치

    /**
     * 정규화된 터치 좌표(0~1)를 부위로 나눕니다.
     * - HEAD: ny < 0.30
     * - FACE: 0.30 <= ny < 0.43
     * - HAND: 0.43 <= ny < 0.62 이고 nx < 0.32 또는 nx > 0.68
     * - BODY: 0.43 <= ny < 0.72 (손 영역을 뺀 가운데)
     * - LEGS: ny >= 0.72
     */
    public static BodyPart bodyPartFor(float nx, float ny) {
        if (ny < 0.30f) {
            return BodyPart.HEAD;
        }
        if (ny < 0.43f) {
            return BodyPart.FACE;
        }
        if (ny < 0.62f && (nx < 0.32f || nx > 0.68f)) {
            return BodyPart.HAND;
        }
        if (ny < 0.72f) {
            return BodyPart.BODY;
        }
        return BodyPart.LEGS;
    }

    /** 부위 이름표: 머리 / 얼굴 / 손 / 몸 / 발 */
    public static String getPartLabel(BodyPart part) {
        if (part == null) {
            return LABEL_BODY;
        }
        switch (part) {
            case HEAD:
                return LABEL_HEAD;
            case FACE:
                return LABEL_FACE;
            case HAND:
                return LABEL_HAND;
            case LEGS:
                return LABEL_LEGS;
            case BODY:
            default:
                return LABEL_BODY;
        }
    }

    /** 부위별 대사 4종 (빨간 머리 캐릭터, 복사본이 아닌 원본 배열 — 읽기 전용으로만 사용) */
    public static String[] getTouchLines(BodyPart part) {
        return getTouchLines(CHARACTER_REDHAIR, part);
    }

    /** 캐릭터별 부위별 대사 4종 (복사본이 아닌 원본 배열 — 읽기 전용으로만 사용) */
    public static String[] getTouchLines(String character, BodyPart part) {
        boolean hanbok = isHanbok(character);
        if (part == null) {
            return hanbok ? HANBOK_BODY_LINES : BODY_LINES;
        }
        switch (part) {
            case HEAD:
                return hanbok ? HANBOK_HEAD_LINES : HEAD_LINES;
            case FACE:
                return hanbok ? HANBOK_FACE_LINES : FACE_LINES;
            case HAND:
                return hanbok ? HANBOK_HAND_LINES : HAND_LINES;
            case LEGS:
                return hanbok ? HANBOK_LEGS_LINES : LEGS_LINES;
            case BODY:
            default:
                return hanbok ? HANBOK_BODY_LINES : BODY_LINES;
        }
    }

    /** 부위별 터치 대사 한 줄 (기본 빨간 머리 캐릭터, index 는 매번 1씩 늘려 4종을 순환) */
    public static String getTouchGreeting(BodyPart part, int index) {
        return getTouchGreeting(CHARACTER_REDHAIR, part, index);
    }

    /** 캐릭터별 부위별 터치 대사 한 줄 (index 는 매번 1씩 늘려 4종을 순환) */
    public static String getTouchGreeting(String character, BodyPart part, int index) {
        String[] lines = getTouchLines(character, part);
        int i = Math.floorMod(index, lines.length);
        return lines[i];
    }

    /** 배경화면 토스트처럼 한 줄로 보여 줄 때: "[머리] 머리 쓰담쓰담! …" */
    public static String getTouchToast(BodyPart part, int index) {
        return getTouchToast(CHARACTER_REDHAIR, part, index);
    }

    /** 캐릭터별 배경화면 토스트 한 줄: "[머리] 땋은 머리랑 꽃 머리핀 예쁘죠! …" */
    public static String getTouchToast(String character, BodyPart part, int index) {
        return "[" + getPartLabel(part) + "] " + getTouchGreeting(character, part, index);
    }

    private static Calendar toKst(Calendar time) {
        Calendar kst = (Calendar) time.clone();
        kst.setTimeZone(KST);
        return kst;
    }
}
