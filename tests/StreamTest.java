package com.ahmet.bravser;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

class StreamTest {
    public static void main(String[] a)throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        Map<String,byte[]> files=new HashMap<>();
        files.put("/main.m3u8","#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=300000,RESOLUTION=1280x720\nv/720.m3u8".getBytes());
        files.put("/v/720.m3u8","#EXTM3U\n#EXTINF:2,\n1.ts\n#EXTINF:2,\n2.ts\n#EXT-X-ENDLIST".getBytes());
        byte[] ts=new byte[376];ts[0]=ts[188]=71;
        files.put("/v/1.ts",ts);files.put("/v/2.ts",ts);
        server.createContext("/",e->{
            byte[] b=files.get(e.getRequestURI().getPath());
            if(b==null){e.sendResponseHeaders(404,-1);}else{e.sendResponseHeaders(200,b.length);e.getResponseBody().write(b);}e.close();
        });
        server.start();File tmp=File.createTempFile("vod","tmp");
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort()+"/";
            Stream s=Stream.read(base+"main.m3u8","test");
            assert s.variants.get(0).label.equals("720p");
            Stream v=Stream.read(s.variants.get(0).url,"test");
            assert v.save(tmp,"test",(i,n,b)->{}).equals(".ts");
            assert tmp.length()==752;
            for(String bad:new String[]{"#EXTM3U\n#EXT-X-KEY:METHOD=AES-128\nseg.ts\n#EXT-X-ENDLIST","#EXTM3U\nlive.ts","<html>"," #EXTM3U\nfile:///a.ts\n#EXT-X-ENDLIST"}){
                try{Stream.parse(new URL(base),bad);throw new AssertionError("invalid stream accepted");}catch(IOException expected){}
            }
            System.out.println("PASS: HTTP HLS quality, two segments, relative paths and four invalid playlists");
        }finally{tmp.delete();server.stop(0);}
    }
}
