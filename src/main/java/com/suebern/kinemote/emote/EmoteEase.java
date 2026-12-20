package com.suebern.kinemote.emote;

import java.util.Locale;

enum EmoteEase {
    LINEAR, CONSTANT,
    INSINE, OUTSINE, INOUTSINE,
    INCUBIC, OUTCUBIC, INOUTCUBIC,
    INQUAD, OUTQUAD, INOUTQUAD,
    INQUART, OUTQUART, INOUTQUART,
    INQUINT, OUTQUINT, INOUTQUINT,
    INEXPO, OUTEXPO, INOUTEXPO,
    INCIRC, OUTCIRC, INOUTCIRC,
    INBACK, OUTBACK, INOUTBACK,
    INELASTIC, OUTELASTIC, INOUTELASTIC,
    INBOUNCE, OUTBOUNCE, INOUTBOUNCE,
    CATMULLROM, STEP;

    static EmoteEase fromString(String string) {
        try {
            if (string.substring(0, 4).equalsIgnoreCase("EASE")) string = string.substring(4);
            return valueOf(string.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return LINEAR;
        }
    }

    interface Fn { float apply(float t); }

    float invoke(float t, Float arg) {
        return switch (this) {
            case LINEAR -> t;
            case CONSTANT -> 0f;
            case INSINE -> sine(t);
            case OUTSINE -> out(EmoteEase::sine, t);
            case INOUTSINE -> inOut(EmoteEase::sine, t);
            case INCUBIC -> cubic(t);
            case OUTCUBIC -> out(EmoteEase::cubic, t);
            case INOUTCUBIC -> inOut(EmoteEase::cubic, t);
            case INQUAD -> quadratic(t);
            case OUTQUAD -> out(EmoteEase::quadratic, t);
            case INOUTQUAD -> inOut(EmoteEase::quadratic, t);
            case INQUART -> pow(4, t);
            case OUTQUART -> out(x -> pow(4, x), t);
            case INOUTQUART -> inOut(x -> pow(4, x), t);
            case INQUINT -> pow(5, t);
            case OUTQUINT -> out(x -> pow(5, x), t);
            case INOUTQUINT -> inOut(x -> pow(5, x), t);
            case INEXPO -> exp(t);
            case OUTEXPO -> out(EmoteEase::exp, t);
            case INOUTEXPO -> inOut(EmoteEase::exp, t);
            case INCIRC -> circle(t);
            case OUTCIRC -> out(EmoteEase::circle, t);
            case INOUTCIRC -> inOut(EmoteEase::circle, t);
            case INBACK -> back(arg).apply(t);
            case OUTBACK -> out(back(arg), t);
            case INOUTBACK -> inOut(back(arg), t);
            case INELASTIC -> elastic(arg).apply(t);
            case OUTELASTIC -> out(elastic(arg), t);
            case INOUTELASTIC -> inOut(elastic(arg), t);
            case INBOUNCE -> bounce(arg).apply(t);
            case OUTBOUNCE -> out(bounce(arg), t);
            case INOUTBOUNCE -> inOut(bounce(arg), t);
            case CATMULLROM -> inOut(EmoteEase::catmullRom, t);
            case STEP -> step(arg).apply(t);
        };
    }

    private static float out(Fn f, float t) {
        return 1 - f.apply(1 - t);
    }

    private static float inOut(Fn f, float t) {
        if (t < 0.5F) return f.apply(t * 2F) / 2F;
        return 1 - f.apply((1 - t) * 2F) / 2F;
    }

    private static float sine(float n) { return 1 - (float) Math.cos(n * Math.PI / 2F); }
    private static float cubic(float n) { return n * n * n; }
    private static float quadratic(float n) { return n * n; }
    private static float pow(float p, float t) { return (float) Math.pow(t, p); }
    private static float exp(float n) { return (float) Math.pow(2, 10 * (n - 1)); }
    private static float circle(float n) { return 1 - (float) Math.sqrt(1 - n * n); }

    private static Fn back(Float n) {
        final float n2 = n == null ? 1.70158F : n * 1.70158F;
        return t -> t * t * ((n2 + 1) * t - n2);
    }

    private static Fn elastic(Float n) {
        final float n2 = n == null ? 1 : n;
        return t -> (float) (1 - Math.pow(Math.cos(t * Math.PI / 2f), 3) * Math.cos(t * n2 * Math.PI));
    }

    private static Fn bounce(Float n) {
        final float n2 = n == null ? 0.5F : n;
        return t -> {
            float one = 121f / 16f * t * t;
            float two = (float) (121f / 4f * n2 * Math.pow(t - 6f / 11f, 2) + 1 - n2);
            float three = (float) (121 * n2 * n2 * Math.pow(t - 9f / 11f, 2) + 1 - n2 * n2);
            float four = (float) (484 * n2 * n2 * n2 * Math.pow(t - 10.5f / 11f, 2) + 1 - n2 * n2 * n2);
            return Math.min(Math.min(one, two), Math.min(three, four));
        };
    }

    private static Fn step(Float n) {
        float n2 = n == null ? 2 : n;
        if (n2 < 2) n2 = 2;
        final int steps = (int) n2;
        return t -> {
            float result = 0;
            if (t < 0) return result;
            float stepLength = (1 / (float) steps);
            if (t > (result = (steps - 1) * stepLength)) return result;
            int testIndex;
            int left = 0;
            int right = steps - 1;
            while (right - left != 1) {
                testIndex = left + (right - left) / 2;
                if (t >= testIndex * stepLength) left = testIndex;
                else right = testIndex;
            }
            return left * stepLength;
        };
    }

    private static float catmullRom(float n) {
        return (0.5f * (2.0f * (n + 1) + ((n + 2) - n) * 1
            + (2.0f * n - 5.0f * (n + 1) + 4.0f * (n + 2) - (n + 3)) * 1
            + (3.0f * (n + 1) - n - 3.0f * (n + 2) + (n + 3)) * 1));
    }
}
