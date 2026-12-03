package com.saib.hytalemmo.core;

import com.saib.hytalemmo.config.MMOConfig;

/** Level curve: XP to go from L to L+1 is {@code a * L^exponent + b}. Precomputed totals. */
public final class XpCurve {

    private final int maxLevel;
    /** totals[L] = total XP needed to reach level L (totals[1] = 0). */
    private final double[] totals;

    public XpCurve(MMOConfig.Curve c) {
        this.maxLevel = Math.max(2, c.maxLevel);
        this.totals = new double[maxLevel + 2];
        totals[0] = 0;
        totals[1] = 0;
        for (int level = 1; level <= maxLevel; level++) {
            double step = c.a * Math.pow(level, c.exponent) + c.b;
            totals[level + 1] = totals[level] + Math.max(1, step);
        }
    }

    public int maxLevel() {
        return maxLevel;
    }

    /** Total XP needed to reach the given level. */
    public double xpForLevel(int level) {
        if (level <= 1) {
            return 0;
        }
        return totals[Math.min(level, maxLevel)];
    }

    /** Level for a given total XP (1..maxLevel). */
    public int levelForXp(double xp) {
        int lo = 1;
        int hi = maxLevel;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (totals[mid] <= xp) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    /** Progress (0..1) through the current level. */
    public double progress(double xp) {
        int level = levelForXp(xp);
        if (level >= maxLevel) {
            return 1.0;
        }
        double start = totals[level];
        double end = totals[level + 1];
        return (xp - start) / (end - start);
    }
}
