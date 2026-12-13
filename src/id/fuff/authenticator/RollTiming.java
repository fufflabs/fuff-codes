package id.fuff.authenticator;

/** Wall time drives validity. Animation elapsed time only controls visual offsets. */
final class RollTiming {
    static final int SECOND_MS = 225;
    static final int DIGIT_MS = 270;
    static final int STAGGER_MS = 18;

    static float fraction(long millis, int period) {
        long span = period * 1000L;
        return (span - Math.floorMod(millis, span)) / (float)span;
    }

    static float progress(long elapsed, int delay, int duration) {
        if (elapsed <= delay) return 0;
        if (elapsed >= delay + duration) return 1;
        float t = (elapsed - delay) / (float)duration;
        return t * t * (3 - 2 * t);
    }
}
