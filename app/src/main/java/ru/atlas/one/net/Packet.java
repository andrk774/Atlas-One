package ru.atlas.one.net;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Immutable IPv4 / IPv6 metadata. No name lookups, key material or payload logging. */
final class Packet {
    final InetAddress src,dst;
    final int protocol,sport,dport,transport,body,end,flags,window;
    final long seq,ack;
    final String name,detail;
    final boolean dns,tls,partial,fragment;
    static int u16(byte[] a,int p){return (a[p]&255)*256+(a[p+1]&255);}
    static long u32(byte[] a,int p){return (u16(a,p)*65536L)+u16(a,p+2);}
    static void put(byte[] a,int p,int n){a[p]=(byte)(n>>>8);a[p+1]=(byte)n;}
    static void put32(byte[] a,int p,long n){put(a,p,(int)(n>>>16));put(a,p+2,(int)n);}
    private static void need(boolean ok){if(!ok)throw new IllegalArgumentException("Неверный заголовок");}
    static Packet parse(byte[] data){
        try{return new Packet(data);}catch(IllegalArgumentException|UnknownHostException|IndexOutOfBoundsException e){return null;}
    }
    private Packet(byte[] a)throws UnknownHostException{
        int version=(a[0]&255)>>>4,p,proto,len;
        boolean frag=false;
        if(version==4){
            p=(a[0]&15)*4;len=u16(a,2);need(p>=20&&len>=p&&a.length>=p);
            src=InetAddress.getByAddress(Arrays.copyOfRange(a,12,16));dst=InetAddress.getByAddress(Arrays.copyOfRange(a,16,20));
            frag=(u16(a,6)&0x3fff)!=0;proto=a[9]&255;
        }else{
            need(version==6&&a.length>=40);
            src=Inet6Address.getByAddress(null,Arrays.copyOfRange(a,8,24),-1);
            dst=Inet6Address.getByAddress(null,Arrays.copyOfRange(a,24,40),-1);
            p=40;len=40+u16(a,4);proto=a[6]&255;
            int count=0;
            while(proto==0||proto==43||proto==60||proto==44||proto==51){
                need(++count<=8&&p+2<=Math.min(a.length,len));
                int n=proto==44?8:proto==51?((a[p+1]&255)+2)*4:((a[p+1]&255)+1)*8;
                if(proto==44)frag=true;
                proto=a[p]&255;p+=n;need(p<=Math.min(a.length,len));
                if(frag)break;
            }
        }
        fragment=frag;partial=a.length<len;protocol=proto;transport=p;
        int last=Math.min(len,a.length),fl=0,sp=0,dp=0,win=0;long sq=0,ak=0;
        if(!frag&&(proto==6||proto==17)){
            need(p+(proto==6?20:8)<=last);sp=u16(a,p);dp=u16(a,p+2);
            if(proto==6){
                int hdr=(a[p+12]>>>4&15)*4;
                need(hdr>=20&&p+hdr<=last);
                fl=a[p+13]&255;sq=u32(a,p+4);ak=u32(a,p+8);win=u16(a,p+14);p+=hdr;
            }else{
                int n=u16(a,p+4);need(n>=8&&p+n<=len);last=Math.min(last,p+n);p+=8;
            }
        }
        sport=sp;dport=dp;flags=fl;window=win;seq=sq;ack=ak;body=p;end=last;
        int q=p+(proto==6?2:0);
        dns=!frag&&(sp==53||dp==53)&&last-q>=12&&(proto!=6||u16(a,p)>=12);
        tls=!frag&&proto==6&&last-p>=5&&(a[p]&255)>=20&&(a[p]&255)<=23&&a[p+1]==3&&(a[p+2]&255)<=4;
        if(dns){
            // A TCP segment may contain several messages. Never join their question fields.
            int firstEnd=proto==6?Math.min(last,q+u16(a,p)):last;
            name=question(a,q,firstEnd);
            int code=a[q+3]&15;
            detail=((a[q+2]&128)==0?"Запрос":"Ответ · RCODE "+code);
        }else if(tls){
            name=hello(a,p,last);
            detail="Запись TLS · 0x03"+String.format(Locale.ROOT,"%02x",a[p+2])+
                (a[p]==22&&last-p>5?(a[p+5]==1?" · ClientHello":a[p+5]==2?" · ServerHello":" · handshake"):"");
        }else{name="";detail=frag?"Фрагмент IP":proto==6?tcpFlags(fl):"";}
    }
    static String tcpFlags(int flags){
        StringBuilder b=new StringBuilder();String[] names={"FIN","SYN","RST","PSH","ACK","URG","ECE","CWR"};
        for(int i=0;i<8;i++)if((flags&(1<<i))!=0)b.append(names[i]).append(' ');
        return b.toString().trim();
    }
    String transportName(){return protocol==6?"TCP":protocol==17?"UDP":protocol==1?"ICMP":protocol==58?"ICMPv6":"IP "+protocol;}
    String type(){return fragment?"IP":dns?"DNS":tls?"TLS":transportName();}
    String risk(){
        if(dport==23||sport==23)return "Порт Telnet · возможен открытый текст";
        if(dport==21||sport==21)return "Порт FTP · проверьте защиту";
        if(protocol==6&&(dport==80||sport==80)&&!tls)return "Порт HTTP · возможен открытый текст";
        if(name.contains("xn--"))return "Международное имя · проверьте написание";
        if(dns&&detail.endsWith("RCODE 3"))return "DNS · имя не найдено";
        return "";
    }
    static String address(InetAddress ip,int port){
        String s=ip.getHostAddress();
        return port==0?s:(s.contains(":")?"["+s+"]":s)+":"+port;
    }
    String from(){return address(src,sport);}
    String to(){return address(dst,dport);}
    String key(){return protocol+" "+from()+" → "+to();}
    private static boolean valid(String name){
        if(name.isEmpty()||name.length()>253)return false;
        for(int i=0;i<name.length();i++){
            char c=name.charAt(i);
            if(!(c>='a'&&c<='z'||c>='0'&&c<='9'||c=='-'||c=='.'||c=='_'))return false;
        }
        return !name.startsWith(".")&&!name.endsWith(".")&&!name.contains("..");
    }
    private static String question(byte[] a,int start,int end){
        if(u16(a,start+4)==0)return "";
        int p=start+12;StringBuilder value=new StringBuilder();
        while(p<end){
            int n=a[p++]&255;
            if(n==0){
                String s=value.toString().toLowerCase(Locale.ROOT);
                return p+4<=end&&valid(s)?s:"";
            }
            if(n>63||p+n>end||value.length()+n>253)return "";
            if(value.length()>0)value.append('.');
            value.append(new String(a,p,n,StandardCharsets.US_ASCII));p+=n;
        }
        return "";
    }
    /** Only unencrypted SNI from a ClientHello wholly present in this segment. */
    static String hello(byte[] a,int p,int end){
        if(end-p<44||a[p]!=22||a[p+5]!=1)return "";
        end=Math.min(end,p+5+u16(a,p+3));
        end=Math.min(end,p+9+(int)(u32(a,p+5)&0xffffff));
        p+=43;
        if(p>=end)return "";
        p+=1+(a[p]&255);
        if(p+2>end)return "";p+=2+u16(a,p);
        if(p>=end)return "";p+=1+(a[p]&255);
        if(p+2>end)return "";end=Math.min(end,p+2+u16(a,p));p+=2;
        while(p+4<=end){
            int id=u16(a,p),n=u16(a,p+2);p+=4;
            if(p+n>end)return "";
            if(id==0&&n>=5&&a[p+2]==0){
                int size=u16(a,p+3);
                if(u16(a,p)!=n-2||size>253||size+5>n)return "";
                String host=new String(a,p+5,size,StandardCharsets.US_ASCII).toLowerCase(Locale.ROOT);
                return valid(host)?host:"";
            }
            p+=n;
        }
        return "";
    }
    static String domain(String value){
        String d=value.trim().toLowerCase(Locale.ROOT);
        if(d.startsWith("*."))d=d.substring(2);
        if(d.endsWith("."))d=d.substring(0,d.length()-1);
        d=IDN.toASCII(d,IDN.USE_STD3_ASCII_RULES);
        if(!valid(d)||d.indexOf('.')<1)throw new IllegalArgumentException("Нужно доменное имя");
        return d;
    }
    static boolean matches(String host,Set<String> domains){
        while(!host.isEmpty()){
            if(domains.contains(host))return true;
            int p=host.indexOf('.');if(p<0)break;
            host=host.substring(p+1);
        }
        return false;
    }
}