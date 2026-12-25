package com.ahmet.bravser;

import java.net.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

/** Finite, unencrypted HLS with muxed TS or one fMP4 initialization section. */
final class Stream {
    static final class Variant {
        final String url,label;
        Variant(URL url,String label){this.url=url.toString();this.label=label;}
    }
    final List<Variant> variants=new ArrayList<>();
    final List<URL> chunks=new ArrayList<>();
    URL init;
    interface Sink { void progress(int segment,int count,int bytes) throws IOException; }
    static boolean playlist(String url){
        return url.toLowerCase(Locale.ROOT).split("[?#]",2)[0].endsWith(".m3u8");
    }
    static void validate(URL url)throws IOException{
        if(!Arrays.asList("http","https").contains(url.getProtocol())||url.getHost().isEmpty()||url.getUserInfo()!=null)
            throw new IOException("Video adresi geçersiz.");
    }
    static HttpURLConnection open(URL u,String agent,String range,String validator)throws IOException{
        for(int i=0;i<7;i++){
            validate(u);
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent",agent);
            c.setRequestProperty("Accept-Encoding","identity");
            if(range!=null)c.setRequestProperty("Range",range);
            if(validator!=null)c.setRequestProperty("If-Range",validator);
            int status;
            try{status=c.getResponseCode();}catch(IOException e){c.disconnect();throw e;}
            if(status==301||status==302||status==303||status==307||status==308){
                String loc=c.getHeaderField("Location");c.disconnect();
                if(loc==null)break;
                URL next=new URL(u,loc);
                if("https".equals(u.getProtocol())&&!"https".equals(next.getProtocol()))throw new IOException("Güvensiz yönlendirme.");
                u=next;continue;
            }
            return c;
        }
        throw new IOException("Video yönlendirmesi tamamlanamadı.");
    }
    static IOException http(int code){
        return new IOException(switch(code){
            case 401,403->"Site indirmeye izin vermedi veya oturum gerekiyor.";
            case 404,410->"Video kaldırılmış veya bağlantı eskimiş. Sayfayı yenile.";
            case 429->"Site istekleri sınırladı. Daha sonra tekrar dene.";
            default->"Sunucu yanıtı HTTP "+code;
        });
    }
    static Stream read(String url,String agent)throws IOException{
        HttpURLConnection c=open(new URL(url),agent,null,null);
        try{
            if(c.getResponseCode()!=200)throw http(c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(bytes.size()+n>2097152)throw new IOException("Yayın listesi çok büyük.");bytes.write(b,0,n);}
                return parse(c.getURL(),bytes.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
    static Stream parse(URL base,String body)throws IOException{
        Stream s=new Stream();String variant=null;boolean ended=false;
        if(!body.replace("\ufeff","").trim().startsWith("#EXTM3U"))throw new IOException("Yayın listesi okunamadı.");
        for(String item:body.split("\n")){
            String l=item.trim();
            if(l.startsWith("#EXT-X-KEY:")&&!l.equals("#EXT-X-KEY:METHOD=NONE")||l.startsWith("#EXT-X-SESSION-KEY:"))
                throw new IOException("Şifreli yayın desteklenmiyor.");
            if(l.startsWith("#EXT-X-BYTERANGE")||l.startsWith("#EXT-X-DISCONTINUITY")||l.contains("BYTERANGE=")||l.startsWith("#EXT-X-MEDIA:")&&l.contains("TYPE=AUDIO")&&l.contains("URI="))
                throw new IOException("Bu yayının ayrı ses veya parça biçimi desteklenmiyor.");
            if(l.startsWith("#EXT-X-MAP:")){
                Matcher m=Pattern.compile("URI=\"([^\"]+)\"").matcher(l);
                if(!m.find()||s.init!=null||!s.chunks.isEmpty())throw new IOException("Uyumsuz yayın biçimi.");
                s.init=new URL(base,m.group(1));validate(s.init);
            }
            if(l.startsWith("#EXT-X-STREAM-INF:"))variant=l;
            if(l.equals("#EXT-X-ENDLIST"))ended=true;
            if(l.isEmpty()||l.startsWith("#"))continue;
            URL u=new URL(base,l);validate(u);
            if(variant!=null){
                Matcher m=Pattern.compile("RESOLUTION=\\d+x(\\d+)").matcher(variant);
                s.variants.add(new Variant(u,m.find()?m.group(1)+"p":"Akış "+(s.variants.size()+1)));variant=null;
            }else s.chunks.add(u);
        }
        if(s.variants.isEmpty()&&(!ended||s.chunks.isEmpty()))throw new IOException("Canlı veya eksik yayın kaydedilemiyor.");
        return s;
    }
    String save(File file,String agent,Sink sink)throws IOException{
        if(!variants.isEmpty())throw new IOException("Önce yayın kalitesini seç.");
        List<URL> all=new ArrayList<>();if(init!=null)all.add(init);all.addAll(chunks);
        try(FileOutputStream out=new FileOutputStream(file)){
            int index=0;
            for(URL u:all){
                sink.progress(++index,all.size(),0);
                HttpURLConnection c=open(u,agent,null,null);
                try{
                    if(c.getResponseCode()!=200)throw http(c.getResponseCode());
                    try(BufferedInputStream in=new BufferedInputStream(c.getInputStream())){
                        in.mark(512);byte[] head=new byte[189];int size=0;
                        while(size<head.length){int n=in.read(head,size,head.length-size);if(n<0)break;size+=n;}
                        String tag=size<8?"":new String(head,4,4,StandardCharsets.US_ASCII);
                        if(init==null?(size<189||head[0]!=71||head[188]!=71):!Arrays.asList("ftyp","moof","styp","sidx","moov","emsg","free").contains(tag))
                            throw new IOException("Yayın parçası geçersiz veya desteklenmiyor.");
                        in.reset();byte[] buf=new byte[65536];int n;long sum=0;
                        while((n=in.read(buf))!=-1){sink.progress(index,all.size(),n);out.write(buf,0,n);sum+=n;}
                        if(c.getContentLengthLong()>=0&&sum!=c.getContentLengthLong())throw new IOException("Video parçası eksik.");
                    }
                }finally{c.disconnect();}
            }
        }
        return init==null?".ts":".mp4";
    }
}
