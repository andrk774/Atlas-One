package ru.volna;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsServer;
import com.sun.net.httpserver.HttpsConfigurator;
import javax.net.ssl.*;
import java.security.*;
import java.nio.file.*;
import java.io.*;
import java.net.*;
import java.util.*;
import okhttp3.*;
import static ru.volna.SceneCloud.*;

/** Local-only JVM integration check using real HTTPS and a single test resource.
 * The keystore is temporary. Its path and password are supplied by the launcher.
 * Not included in the application. */
public class LocalHttps {
    private static byte[] contents;
    private static int version;
    private static String tag(){return "\"version-"+version+"\"";}
    private static void server(HttpExchange e)throws IOException{
        int result=405;
        String match=e.getRequestHeaders().getFirst("If-Match");
        if(!Credentials.basic("test","local").equals(e.getRequestHeaders().getFirst("Authorization")))result=401;
        else if(e.getRequestMethod().equals("GET"))result=contents==null?404:200;
        else if(e.getRequestMethod().equals("PUT")){
            if(contents==null?"*".equals(e.getRequestHeaders().getFirst("If-None-Match")):tag().equals(match)){
                contents=e.getRequestBody().readAllBytes();
                result=++version==1?201:204;
            }else result=412;
        }
        e.getResponseHeaders().set("ETag",tag());
        e.sendResponseHeaders(result,result==200?contents.length:-1);
        if(result==200)e.getResponseBody().write(contents);
        e.close();
    }
    static void require(boolean b){if(!b)throw new AssertionError();}
    static Response run(OkHttpClient client,Request req,int expected)throws IOException{
        Response r=client.newCall(req).execute();
        System.out.println(req.method()+" "+r.code());
        require(r.code()==expected);return r;
    }
    public static void main(String[] args)throws Exception{
        char[] pw=System.getenv("ATLAS_LOCAL_TLS_PIN").toCharArray();
        KeyStore store=KeyStore.getInstance("PKCS12");
        try(InputStream in=Files.newInputStream(Paths.get(args[0]))){store.load(in,pw);}
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(store);
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(store,pw);
        SSLContext tls=SSLContext.getInstance("TLS");tls.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        HttpsServer server=HttpsServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setHttpsConfigurator(new HttpsConfigurator(tls));
        server.createContext("/test.json",LocalHttps::server);server.start();
        try{
            OkHttpClient http=new OkHttpClient.Builder().sslSocketFactory(tls.getSocketFactory(),(X509TrustManager)tm.getTrustManagers()[0])
                .proxy(java.net.Proxy.NO_PROXY).followRedirects(false).retryOnConnectionFailure(false).build();
            String url="https://127.0.0.1:"+server.getAddress().getPort()+"/test.json";
            run(http,request(url,"",""),401).close();
            Request get=request(url,"test","local");
            SceneCloud.Remote missing=decode(run(http,get,404));require(missing.missing);
            Map<String,String> library=new LinkedHashMap<>();MixState s=new MixState();
            library.put("Дом",s.encode());Request first=missing.put(get,library);
            run(http,first,201).close();run(http,first,412).close();
            SceneCloud.Remote old=decode(run(http,get,200));require(old.data.equals(library));
            s.names[0]="Речь";library.put("Концерт",s.encode());
            Request write=old.put(get,library);run(http,write,204).close();run(http,write,412).close();
            SceneCloud.Remote last=decode(run(http,get,200));require(last.data.equals(library)&&version==2);
            System.out.println("PASS loopback TLS, create, read, update, precondition failures, two scenes verified");
        }finally{server.stop(0);}
    }
}
