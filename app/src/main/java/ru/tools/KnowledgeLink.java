package ru.tools;

import android.content.Context;
import android.net.*;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;
import static ru.tools.AiNet.require;

/** A single, short-lived transfer of a selection of text snapshots. No directory or upload endpoint. */
final class KnowledgeLink implements Closeable {
    final ServerSocket listener;
    final byte[] key=new byte[32];
    volatile Socket client;
    static final int LIMIT=1100000;
    static InetAddress wifi(Context c)throws Exception{
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        Network n=cm.getActiveNetwork();
        NetworkCapabilities caps=cm.getNetworkCapabilities(n);
        LinkProperties props=cm.getLinkProperties(n);
        require(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&props!=null,"Подключите телефон к домашнему Wi-Fi");
        for(LinkAddress a:props.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())return a.getAddress();
        throw new AiNet.Problem("Нужна частная сеть Wi-Fi IPv4");
    }
    KnowledgeLink(InetAddress local)throws IOException{
        new SecureRandom().nextBytes(key);
        listener=new ServerSocket(0,1,local);listener.setSoTimeout(120000);
    }
    String invitation(){
        return listener.getInetAddress().getHostAddress()+":"+listener.getLocalPort()+"/"+Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }
    static byte[] encrypt(byte[] data,byte[] key)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"));
        byte[] nonce=cipher.getIV();require(nonce.length==12,"Неверный размер параметра AES");
        ByteArrayOutputStream all=new ByteArrayOutputStream();all.write(nonce);all.write(cipher.doFinal(data));
        return all.toByteArray();
    }
    static byte[] decrypt(byte[] data,byte[] key)throws Exception{
        require(data.length>=28&&data.length<=LIMIT&&key.length==32,"Некорректная передача");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOf(data,12)));
        return cipher.doFinal(data,12,data.length-12);
    }
    static final int MAX_ITEMS=20;
    static byte[] encode(List<KnowledgeStore.Doc> docs)throws Exception{
        require(!docs.isEmpty()&&docs.size()<=MAX_ITEMS,"Выберите от 1 до 20 записей");
        JSONArray array=new JSONArray();int size=2;
        for(KnowledgeStore.Doc doc:docs){
            JSONObject entry=doc.pack();
            size+=1+AiMemory.bytes(entry.toString()).length;
            require(size+28<=LIMIT,"Выберите меньше записей. Лимит передачи около 1 МиБ.");
            array.put(entry);
        }
        return AiMemory.bytes(array.toString());
    }
    void send(byte[] payload)throws Exception{
        byte[] sealed=encrypt(payload,key);
        require(sealed.length<=LIMIT,"Передача больше 1 МиБ");
        try(Socket peer=listener.accept()){
            client=peer;
            if(listener.isClosed())throw new IOException();
            peer.setSoTimeout(12000);
            DataOutputStream out=new DataOutputStream(peer.getOutputStream());
            out.writeInt(sealed.length);out.write(sealed);out.flush();
            byte[] ack=new byte[40];new DataInputStream(peer.getInputStream()).readFully(ack);
            require(Arrays.equals(decrypt(ack,key),Arrays.copyOf(sealed,12)),"Нет подтверждения приёма");
        }finally{close();}
    }
    static List<KnowledgeStore.Doc> receive(String invite,InetAddress local)throws Exception{
        require(invite.matches("[0-9]{1,3}(?:[.][0-9]{1,3}){3}:[0-9]{1,5}/[A-Za-z0-9_-]{43}"),"Скопируйте весь код приглашения");
        int colon=invite.indexOf(':'),slash=invite.indexOf('/');
        InetAddress ip=InetAddress.getByName(invite.substring(0,colon));
        int port=Integer.parseInt(invite.substring(colon+1,slash));
        require(port>=1024&&port<=65535&&(ip.isSiteLocalAddress()||local.isLoopbackAddress()&&ip.isLoopbackAddress()),"Допустим только локальный адрес");
        try(Socket s=new Socket()){
            s.bind(new InetSocketAddress(local,0));s.connect(new InetSocketAddress(ip,port),5000);s.setSoTimeout(12000);
            DataInputStream in=new DataInputStream(s.getInputStream());int n=in.readInt();
            require(n>=28&&n<=LIMIT,"Некорректный размер передачи");
            byte[] sealed=new byte[n];in.readFully(sealed);
            byte[] key=Base64.getUrlDecoder().decode(invite.substring(slash+1));
            JSONArray entries=new JSONArray(AiDeveloper.utf8(decrypt(sealed,key)));
            require(entries.length()>0&&entries.length()<=MAX_ITEMS,"Неверное число записей");
            List<KnowledgeStore.Doc> docs=new ArrayList<>();
            for(int i=0;i<entries.length();i++)docs.add(KnowledgeStore.Doc.unpack(entries.getJSONObject(i)));
            s.getOutputStream().write(encrypt(Arrays.copyOf(sealed,12),key));return docs;
        }
    }
    public void close(){
        try{listener.close();}catch(IOException ignored){}
        try{Socket s=client;if(s!=null)s.close();}catch(IOException ignored){}
    }
}
