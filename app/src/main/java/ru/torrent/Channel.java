package ru.torrent;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** A short-lived random 128-bit pairing key. One fresh server challenge per connection. */
final class Channel {
    static final SecureRandom RNG=new SecureRandom();
    static byte[] random(int n){byte[] bytes=new byte[n];RNG.nextBytes(bytes);return bytes;}
    static String key(){
        StringBuilder s=new StringBuilder();
        for(byte b:random(16))s.append(Integer.toHexString(256+(b&255)).substring(1));
        return s.toString();
    }
    private final SecretKeySpec secret;
    Channel(String key)throws IOException{
        if(!key.matches("[a-f0-9]{32}"))throw new IOException("Проверьте код доступа");
        byte[] bytes=new byte[16];
        for(int i=0;i<16;i++)bytes[i]=(byte)Integer.parseInt(key.substring(2*i,2*i+2),16);
        secret=new SecretKeySpec(bytes,"AES");
    }
    private Cipher cipher(int mode,byte[] nonce,byte[] challenge,boolean reply)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode,secret,new GCMParameterSpec(128,nonce));
        c.updateAAD(new byte[]{'A','T',1,(byte)(reply?1:0)});c.updateAAD(challenge);return c;
    }
    void send(DataOutputStream out,byte[] challenge,boolean reply,String message)throws Exception{
        byte[] nonce=random(12);
        byte[] bytes=cipher(Cipher.ENCRYPT_MODE,nonce,challenge,reply).doFinal(message.getBytes(StandardCharsets.UTF_8));
        out.writeInt(bytes.length);out.write(nonce);out.write(bytes);out.flush();
    }
    String read(DataInputStream in,byte[] challenge,boolean reply)throws Exception{
        int len=in.readInt();
        if(len<16||len>(reply?1024*1024:256))throw new IOException("Некорректный ответ");
        byte[] nonce=new byte[12],body=new byte[len];in.readFully(nonce);in.readFully(body);
        return new String(cipher(Cipher.DECRYPT_MODE,nonce,challenge,reply).doFinal(body),StandardCharsets.UTF_8);
    }
}
