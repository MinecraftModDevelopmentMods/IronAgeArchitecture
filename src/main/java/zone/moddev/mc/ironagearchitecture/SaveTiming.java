package zone.moddev.mc.ironagearchitecture;

/** Opt-in elapsed time and encoder counts for dedicated-server save measurements. */
public final class SaveTiming {
    private static final boolean ENABLED = Boolean.getBoolean("iaa.probe") && Boolean.getBoolean("iaa.saveTiming");
    public static final int ROOF_CHUNK = 0, ROOF_PLANS = 1, SNOW_CHUNK = 2, SNOW_UNLOAD = 3;
    private static final long[] TIMES = new long[4], CALLS = new long[4], REBUILDS = new long[4];

    private SaveTiming() {}

    public static long start() {
        return ENABLED ? System.nanoTime() : 0;
    }

    public static void finish(int section, long start, boolean rebuilt) {
        if (start == 0) return;
        TIMES[section] += System.nanoTime() - start;
        CALLS[section]++;
        if (rebuilt) REBUILDS[section]++;
    }

    public static long[] readAndReset(int section) {
        long[] totals = {TIMES[section], CALLS[section], REBUILDS[section]};
        TIMES[section] = CALLS[section] = REBUILDS[section] = 0;
        return totals;
    }
}
