package ru.torrent;

import android.content.SharedPreferences;
import java.time.LocalDate;
import java.time.YearMonth;

/** One billing period across all foreground, metadata and scheduled sessions. */
final class MobileBudget {
    static final int MAX_MIB=2097152;
    static final String LIMIT="mobileBudgetMiB",DAY="mobileResetDay";
    private static final String START="mobilePeriod",RX="mobileReceived",TX="mobileSent";
    static int day(SharedPreferences p){return Math.min(31,Math.max(1,p.getInt(DAY,1)));}
    static int limit(SharedPreferences p){return Math.min(MAX_MIB,Math.max(0,p.getInt(LIMIT,0)));}
    static LocalDate period(LocalDate today,int day){
        YearMonth month=YearMonth.from(today);
        if(today.getDayOfMonth()<Math.min(day,month.lengthOfMonth()))month=month.minusMonths(1);
        return month.atDay(Math.min(day,month.lengthOfMonth()));
    }
    private static long sum(long a,long b){return b>Long.MAX_VALUE-a?Long.MAX_VALUE:a+b;}
    static synchronized void add(SharedPreferences p,long rx,long tx,LocalDate today){
        long period=period(today,day(p)).toEpochDay();
        boolean reset=period>p.getLong(START,Long.MIN_VALUE);
        if(!reset&&rx==0&&tx==0)return;
        SharedPreferences.Editor change=p.edit();
        if(reset)change.putLong(START,period);
        change.putLong(RX,sum(reset?0:p.getLong(RX,0),Math.max(0,rx)))
            .putLong(TX,sum(reset?0:p.getLong(TX,0),Math.max(0,tx))).apply();
    }
    static synchronized long used(SharedPreferences p){
        add(p,0,0,LocalDate.now());
        return sum(p.getLong(RX,0),p.getLong(TX,0));
    }
    static synchronized boolean exhausted(SharedPreferences p){
        int max=limit(p);
        return max>0&&used(p)>=max*1048576L;
    }
    static synchronized void configure(SharedPreferences p,int mib,int day){
        if(mib<0||mib>MAX_MIB||day<1||day>31)throw new IllegalArgumentException();
        // A change of reset day does not give the user a fresh allowance immediately.
        used(p);
        p.edit().putInt(LIMIT,mib).putInt(DAY,day)
            .putLong(START,period(LocalDate.now(),day).toEpochDay()).apply();
    }
    static synchronized String summary(SharedPreferences p){
        long total=used(p);
        return "Мобильная сеть · "+Torrents.size(total)+(limit(p)>0?" из "+Torrents.size(limit(p)*1048576L):" · без лимита")+
            "\nПриём "+Torrents.size(p.getLong(RX,0))+" · отдача "+Torrents.size(p.getLong(TX,0))+
            "\nСброс "+day(p)+"-го числа"+(exhausted(p)?" · подключитесь к Wi-Fi":"");
    }

    /** Native totals include protocol overhead. A network handoff interval is charged
     * conservatively when either end was on cellular. Never charge a file recheck. */
    static final class Counter {
        private final SharedPreferences prefs;
        private long lastRx,lastTx;
        private boolean mobile;
        Counter(SharedPreferences prefs,boolean mobile){this.prefs=prefs;this.mobile=mobile;}
        void sample(long rx,long tx,boolean nowMobile){
            if(mobile||nowMobile){
                long received=Math.max(0,rx-lastRx);
                long sent=Math.max(0,tx-lastTx);
                if(received>0||sent>0)add(prefs,received,sent,LocalDate.now());
            }
            mobile=nowMobile;lastRx=Math.max(lastRx,rx);lastTx=Math.max(lastTx,tx);
        }
    }
}
