package ru.volna;

import java.util.*;
import static ru.volna.JblProfile.*;

/** Framing and identifiers for the consumer JBL service. No DFU or pairing commands. */
final class PortableProfile {
    static final UUID SERVICE=id(0), RX=id(1), TX=id(2);
    private static UUID id(int code){return UUID.fromString("65786365-6c70-6f69-6e74-2e636f6d000"+code);}
    static final int INFO=301,VERSION=302,CHANNEL=303,COMPANY=87;
    static final String[] MODES={"Стерео","Левый","Правый"};
    static String product(int n){
        switch(n){
            case 0x23:return "Flip 3";
            case 0x24:return "Xtreme";
            case 0x26:return "Pulse 2";
            case 0x1ebc:case 0x1f25:return "Charge 3";
            case 0x1ed1:case 0x1f24:return "Flip 4";
            case 0x1ed2:case 0x1f28:return "Pulse 3";
            case 0x1ee7:case 0x1f27:return "Boombox";
            case 0x1efc:case 0x1f26:case 0x2038:return "Xtreme 2";
            case 0x1f17:case 0x1f29:return "Charge 4";
            case 0x1f31:return "Flip 5";
            case 0x1f53:return "Boombox 2";
            case 0x1f56:return "Pulse 4";
            case 0x202f:return "Xtreme 3";
            case 0x2040:return "Charge 5";
            case 0x204f:return "Flip 6";
            case 0x2050:return "Pulse 5";
            case 0x206d:return "Boombox 3";
            default:return "";
        }
    }
    // Only a discovery hint. Never use an advertising value to authorize a write.
    static String advertised(byte[] data,boolean pro){
        if(pro||data==null||data.length<3)return "";
        int id=(data[0]&255)|((data[1]&255)<<8);
        return id==0x1efc?"":product(id);
    }
    static byte[] request(int key){
        if(key==VERSION)return new byte[]{-86,65,0};
        if(key==INFO||key==CHANNEL)return new byte[]{-86,17,0};
        throw new IllegalArgumentException();
    }
    static byte[] channel(int index,int mode){
        if(index<0||index>255||mode<0||mode>=MODES.length)throw new IllegalArgumentException();
        return new byte[]{-86,21,3,(byte)index,70,(byte)mode};
    }
    static byte[] payload(byte[] packet,int key){
        if(packet==null||packet.length<4||packet[0]!=-86||(packet[2]&255)!=packet.length-3||
                packet[1]!=(key==VERSION?66:18))return null;
        return Arrays.copyOfRange(packet,3,packet.length);
    }
    static String revision(byte[] data){
        if(data.length==1||data.length==2)return ((data[0]&255)>>4)+"."+(data[0]&15);
        if(data.length==3)return (data[0]&255)+"."+(data[1]&255)+"."+(data[2]&255);
        return "";
    }
    static final class Info {
        int index,channel=-1,battery=-1,linked=-1,source=-1;
        String name="",type="";
        boolean charging;
    }
    static Info parse(byte[] data){
        if(data==null||data.length<2||data.length>255)return null;
        Info result=new Info();result.index=data[0]&255;
        boolean[] seen=new boolean[256];
        for(int pos=1;pos<data.length;){
            int field=data[pos++]&255;
            if(seen[field]||pos>=data.length)return null;
            seen[field]=true;
            int n=data[pos++]&255;
            switch(field){
                case 0x42:
                    if(pos>=data.length)return null;
                    result.type=product(n*256+(data[pos++]&255));
                    if(result.type.isEmpty())return null;
                    break;
                case 0x43:break;
                case 0x44:
                    if((n&127)<=100){result.battery=n&127;result.charging=(n&128)!=0;}
                    break;
                case 0x45:result.linked=n;break;
                case 0x46:if(n>2)return null;result.channel=n;break;
                case 0x47:if(n<=1)result.source=n;break;
                case 0x48:if(data.length-pos<6)return null;pos+=6;break;
                case 0xc1:
                    if(data.length-pos<n)return null;
                    result.name=text(Arrays.copyOfRange(data,pos,pos+n));pos+=n;break;
                default:return null;
            }
        }
        return result.type.isEmpty()?null:result;
    }
    static boolean agrees(Info info,String... identifiers){
        if(info==null||generation(info.type).isEmpty())return false;
        for(String s:identifiers)if(model(s)>0||(!generation(s).isEmpty()&&!normalized(s).equals(normalized(info.type))))return false;
        return true;
    }
}
