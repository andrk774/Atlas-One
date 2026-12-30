package ru.fraza.translate;

import java.nio.ByteBuffer;

/** Only loaded on a worker, once an offline neural route has been selected. */
final class Native48 {
    static { System.loadLibrary("atlasnmt"); }
    private Native48() {}
    static native int[] generateRanked(ByteBuffer weights, int[] source, int target, Thread caller)
        throws InterruptedException;
    static native int[] generateBeam(ByteBuffer weights, int[] source, int target, Thread caller)
        throws InterruptedException;
    static native int[] generate(ByteBuffer weights, int[] source, int target, Thread caller)
        throws InterruptedException;
}
