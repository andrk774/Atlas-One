package ru.paket;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.File;
import java.security.*;
import java.security.cert.X509Certificate;
import java.math.BigInteger;
import java.util.Date;
import javax.security.auth.x500.X500Principal;

/** Per-installation key. The build certificate of Atlas is never used for edited copies. */
final class LocalSigner {
    private static final String NAME="atlas.local.apk.export.v1";
    private static synchronized KeyStore.PrivateKeyEntry identity()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias(NAME)){
            KeyPairGenerator rsa=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            rsa.initialize(new KeyGenParameterSpec.Builder(NAME,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .setCertificateSubject(new X500Principal("CN=Atlas Local APK"))
                .setCertificateSerialNumber(new BigInteger(120,new SecureRandom()).add(BigInteger.ONE))
                .setCertificateNotBefore(new Date(System.currentTimeMillis()-86400000L))
                .setCertificateNotAfter(new Date(System.currentTimeMillis()+30L*366*86400000L)).build());
            rsa.generateKeyPair();
        }
        return (KeyStore.PrivateKeyEntry)store.getEntry(NAME,null);
    }
    static String details(){
        try{
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
            if(!store.containsAlias(NAME))return "Сертификат создаётся при первой сборке копии.";
            X509Certificate cert=(X509Certificate)store.getCertificate(NAME);
            java.text.DateFormat fmt=java.text.DateFormat.getDateInstance();
            long remaining=cert.getNotAfter().getTime()-System.currentTimeMillis();
            String warning=remaining<=0?" • истёк":remaining<=30L*86400000?" • истекает в ближайшие 30 дней":"";
            String fingerprint=ArchiveMetrics.hex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
            return "Локальный сертификат\n"+fmt.format(cert.getNotBefore())+" — "+fmt.format(cert.getNotAfter())+warning+
                "\nSHA-256 • "+fingerprint;
        }catch(Exception ex){return "Нет доступа к сведениям о сертификате";}
    }
    static File build(ApkProject project,File dir)throws Exception{
        KeyStore.PrivateKeyEntry e=identity();
        return project.build(dir,e.getPrivateKey(),(X509Certificate)e.getCertificate());
    }
}
