package id.fuff.authenticator;

public final class RollTimingTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        for (int p = 15; p <= 120; p++) {
            long start = 1700000000L / p * p * 1000L;
            float last = 2;
            for (int ms = 0; ms < p * 1000; ms += 8) {
                float value = RollTiming.fraction(start + ms, p);
                check(value > 0 && value < last);
                check(Math.abs(value - (1 - ms / (p * 1000.0))) < .000001);
                last = value;
            }
            check(RollTiming.fraction(start + p*1000L, p) == 1);
        }
        check(RollTiming.progress(100, 0, RollTiming.SECOND_MS) > 0);
        check(RollTiming.progress(225, 0, RollTiming.SECOND_MS) == 1);
        for (int n : new int[]{6, 8}) {
            for (int i = 0; i < n; i++) {
                int delay = i * RollTiming.STAGGER_MS;
                check(RollTiming.progress(delay, delay, RollTiming.DIGIT_MS) == 0);
                check(RollTiming.progress(delay + 135, delay, RollTiming.DIGIT_MS) == .5f);
                check(RollTiming.progress(400, delay, RollTiming.DIGIT_MS) == 1);
            }
        }
        System.out.println("Smooth countdown, rollover and wheel timing passed.");
    }
}
