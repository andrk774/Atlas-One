package ru.paket;

/** Streamed, single APK only. Decoded previews, APK sets and rebuilds retain separate limits. */
public final class ApkSize {
    private ApkSize(){}
    public static final long MAX=3L<<30;
    public static long staging(long usableSpace,boolean reserveSecondCopy){
        long reserve=32L<<20;
        if(usableSpace<=reserve)return 0;
        return Math.min(MAX,(usableSpace-reserve)/(reserveSecondCopy?2:1));
    }
}
