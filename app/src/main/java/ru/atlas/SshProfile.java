package ru.atlas;
import java.net.URI;
import java.util.Base64;
final class SshProfile {
    static URI address(String host,String port,String user,String pin,String path)throws Exception{
        int n=Integer.parseInt(port);
        if(host.isEmpty()||n<1||n>65535||user.isEmpty()||user.matches("(?s).*\\p{Cntrl}.*")||
            !pin.matches("SHA256:[A-Za-z0-9+/]{43}")||!Base64.getEncoder().withoutPadding().encodeToString(Base64.getDecoder().decode(pin.substring(7))).equals(pin.substring(7))||
            !path.startsWith("/")||path.matches("(?s).*\\p{Cntrl}.*"))throw new IllegalArgumentException();
        URI u=new URI("sftp",null,host,n,path,null,null);
        if(u.getHost()==null||u.getRawUserInfo()!=null||u.getPort()!=n||!u.getPath().equals(path))throw new IllegalArgumentException();
        return u;
    }
}
