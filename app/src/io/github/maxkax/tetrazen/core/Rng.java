package io.github.maxkax.tetrazen.core;

/**
 * Our own generator (SplitMix64). Its state can be saved, so a round is the same on every device.
 */
final class Rng {
    long state;

    Rng(long seed) {
        state = seed;
    }

    long next() {
        long z = state += 0x9E3779B97F4A7C15L;
        z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
        z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
        return z ^ z >>> 31;
    }

    int below(int n) {
        return (int) ((next() >>> 33) % n);
    }

    double nextFraction() {
        return (next() >>> 11) / (double) (1L << 53);
    }
}
