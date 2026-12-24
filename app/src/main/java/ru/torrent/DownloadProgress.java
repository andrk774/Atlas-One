package ru.torrent;

import java.math.BigInteger;
import java.util.HashSet;
import java.util.Set;

/** Newest retry wins. Unknown sizes are excluded from both sides of the fraction. */
final class DownloadProgress {
    private final Set<Object> ids=new HashSet<>();
    private BigInteger known=BigInteger.ZERO,received=BigInteger.ZERO;
    private int unknown;
    void add(Object id,long bytes,long total){
        if(!ids.add(id))return;
        if(total<=0){unknown++;return;}
        known=known.add(BigInteger.valueOf(total));
        received=received.add(BigInteger.valueOf(Math.min(total,Math.max(0,bytes))));
    }
    String summary(){
        String progress=known.signum()==0?"": " · "+received.multiply(BigInteger.valueOf(100)).divide(known)+"% известного объёма";
        return "Задач • "+ids.size()+progress+(unknown==0?"":"\nБез размера • "+unknown);
    }
}
