package com.ahmet.bravser;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.*;

final class DownloadEngine {
    private static final Pattern RANGE = Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final int BUFFER = 64 * 1024;
    private final Context context;
    final String agent;
    private final ExecutorService queue = Executors.newFixedThreadPool(3);
    private final List<Task> jobs = new CopyOnWriteArrayList<>();

    static final class Task {
        final String url; final Uri tree; final int requestedParts;
        final AtomicLong done = new AtomicLong();
        volatile long total = -1, start = 0;
        volatile String name = "Video", state = "Sırada", detail = "";
        volatile boolean cancelled; boolean hls;
        volatile int parts = 1;
        volatile Uri saved;
        Task(String url, Uri tree, int parts) { this.url=url; this.tree=tree; requestedParts=parts; }
        boolean active() { return state.equals("Sırada") || state.equals("İndiriliyor") || state.equals("Kaydediliyor"); }
        void cancel() { if (active()) cancelled=true; }
        long speed() { return start==0 ? 0 : done.get()*1000L/Math.max(1L, System.currentTimeMillis()-start); }
        int percent() { return total>0 ? (int)Math.min(100, done.get()*100.0/total) : 0; }
    }
    DownloadEngine(Context c) { context=c.getApplicationContext(); agent=android.webkit.WebSettings.getDefaultUserAgent(c); }
    List<Task> tasks() { return new ArrayList<>(jobs); }
    Task enqueue(String raw, Uri tree, int parts) {return enqueue(raw,tree,parts,false);}
    Task enqueue(String raw, Uri tree, int parts, boolean hls) {
        String url=raw.trim();
        try { validate(new URL(url)); } catch(Exception e) { throw new IllegalArgumentException("Geçerli bir HTTP(S) video adresi girin."); }
        if(tree==null) throw new IllegalArgumentException("Önce bir indirme klasörü seçin.");
        Task t=new Task(url, tree, parts);
        t.hls=hls;t.name=baseName(url); jobs.add(0,t); queue.execute(()->run(t)); return t;
    }
    private static void validate(URL url) throws IOException {
        if(!"https".equalsIgnoreCase(url.getProtocol()) && !"http".equalsIgnoreCase(url.getProtocol())) throw new IOException("Desteklenmeyen bağlantı.");
        if(url.getHost().isEmpty() || url.getUserInfo()!=null) throw new IOException("Geçersiz video adresi.");
    }
    private static String baseName(String url) {
        try { String s=Uri.parse(url).getLastPathSegment(); if(s!=null && !s.isEmpty()) return s.replaceAll("[^\\p{L}\\p{N}._ -]","_"); } catch(Exception ignored){}
        return "Video";
    }
    private static String extension(String mime, String url) throws IOException {
        String path=Uri.parse(url).getPath(); path=path==null?"":path.toLowerCase(Locale.ROOT);
        String type=mime==null?"":mime.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
        if(type.equals("video/mp4") || type.equals("video/x-m4v")) return ".mp4";
        if(type.equals("video/webm")) return ".webm";
        if(type.equals("video/quicktime")) return ".mov";
        if(type.equals("video/x-matroska")) return ".mkv";
        if(type.equals("video/mpeg")) return ".mpeg";
        if(type.equals("video/3gpp")) return ".3gp";
        if(type.equals("video/x-msvideo")) return ".avi";
        if(type.startsWith("video/") || type.equals("application/octet-stream") || type.isEmpty()) {
            for(String ext:new String[]{".mp4",".webm",".mov",".m4v",".mkv",".mpeg",".mpg",".3gp",".avi"}) if(path.endsWith(ext)) return ext;
            if(type.equals("video/mp2t"))return ".ts"; if(type.startsWith("video/")) return ".mp4"; return ".bin";
        }
        throw new IOException("Doğrudan video dosyası bulunamadı; web sayfası, akış listesi veya korumalı kaynak olabilir.");
    }
    private static void check(Task t) throws IOException { if(t.cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("İptal edildi"); }
    private HttpURLConnection open(URL u,String range,String validator)throws IOException{
        return Stream.open(u,agent,range,validator);
    }
    private static void safeResponse(HttpURLConnection c) throws IOException {
        validate(c.getURL()); String encoding=c.getHeaderField("Content-Encoding");
        if(encoding!=null && !encoding.equalsIgnoreCase("identity")) throw new IOException("Sunucu sıkıştırılmış yanıt verdi.");
    }
    private void run(Task t) {
        File tmp=null; Uri destination=null;
        try {
            check(t); t.state="İndiriliyor"; t.start=System.currentTimeMillis();
            tmp=File.createTempFile("ahmet-", ".part", context.getCacheDir());
            URL url=new URL(t.url);
            String ext=null, mime=null, validator=null; long length=-1; boolean range=false;
            if(Stream.playlist(t.url)||t.hls){
                Stream stream=Stream.read(t.url,agent);
                ext=stream.save(tmp,agent,(i,n,bytes)->{check(t);if(bytes==0)t.detail="Parça "+i+" / "+n;t.done.addAndGet(bytes);});
                t.total=t.done.get();mime=ext.equals(".ts")?"video/mp2t":"video/mp4";
            }else if(t.requestedParts>1) {
                HttpURLConnection c=open(url,"bytes=0-0",null);
                try {
                    int code=c.getResponseCode(); safeResponse(c);
                    if(code==206) {
                        Matcher m=RANGE.matcher(String.valueOf(c.getHeaderField("Content-Range")));
                        if(m.matches() && Long.parseLong(m.group(1))==0 && Long.parseLong(m.group(2))==0) {
                            length=Long.parseLong(m.group(3));
                            mime=c.getContentType(); ext=extension(mime,c.getURL().toString());
                            String etag=c.getHeaderField("ETag");
                            validator=etag!=null && !etag.startsWith("W/") ? etag : c.getHeaderField("Last-Modified");
                            range=validator!=null && length>=4L*1024*1024;
                            url=c.getURL();
                        }
                    } else if(code==200) {
                        mime=c.getContentType(); ext=extension(mime,c.getURL().toString());
                        t.total=c.getContentLengthLong(); t.parts=1;
                        sequentialFrom(t,c,tmp); length=t.done.get();
                    }
                } finally { c.disconnect(); }
            }
            if(t.done.get()==0) {
                if(range) {
                    t.total=length;
                    try { parallel(t,url,tmp,length,validator); }
                    catch(IOException failure) { check(t); t.detail="Sunucu parçalı indirmeyi tamamlamadı. Tek bağlantı deneniyor."; t.done.set(0); t.parts=1; ext=null; }
                }
                if(!range || ext==null) {
                    HttpURLConnection c=open(url,null,null);
                    try {
                        if(c.getResponseCode()!=200) throw Stream.http(c.getResponseCode());
                        safeResponse(c); mime=c.getContentType(); ext=extension(mime,c.getURL().toString());
                        t.total=c.getContentLengthLong(); t.parts=1; sequentialFrom(t,c,tmp);
                    } finally { c.disconnect(); }
                }
            }
            check(t);
            if(tmp.length()==0) throw new IOException("Boş video yanıtı.");
            if(t.total>0 && tmp.length()!=t.total) throw new IOException("Video eksik indirildi.");
            if(ext==null) throw new IOException("Video biçimi tanınmadı.");
            if(ext.equals(".bin")){
                try(RandomAccessFile f=new RandomAccessFile(tmp,"r")){
                    int first=f.readInt(), next=f.readInt();
                    if(next==0x66747970) ext=".mp4";
                    else if(first==0x1a45dfa3)ext=".webm";
                    else throw new IOException("Bu adres video dosyası döndürmedi.");
                }
            }
            String base=baseName(t.url).replaceFirst("(?i)\\.(mp4|webm|mov|m4v|mkv|mpeg|mpg|3gp|avi|m3u8)$", "");
            if(base.length()>80) base=base.substring(0,80);
            String filename=base+"_"+System.currentTimeMillis()+ext;
            t.name=filename; t.state="Kaydediliyor";
            ContentResolver resolver=context.getContentResolver();
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(t.tree,DocumentsContract.getTreeDocumentId(t.tree));
            String saveMime=mime!=null && mime.startsWith("video/") ? mime.split(";",2)[0] : "video/"+(ext.equals(".webm")?"webm":"mp4");
            destination=DocumentsContract.createDocument(resolver,parent,saveMime,filename);
            if(destination==null) throw new IOException("Klasörde dosya oluşturulamadı.");
            try(InputStream in=new FileInputStream(tmp); OutputStream out=resolver.openOutputStream(destination,"w")) {
                if(out==null) throw new IOException("Dosya açılamadı.");
                byte[] buf=new byte[BUFFER]; int n; while((n=in.read(buf))!=-1) { check(t); out.write(buf,0,n); }
            }
            check(t); t.saved=destination; t.state="Tamamlandı"; t.detail="";
        } catch(Exception error) {
            if(destination!=null && t.saved==null) try { DocumentsContract.deleteDocument(context.getContentResolver(),destination); } catch(Exception ignored){}
            t.state=t.cancelled?"İptal edildi":"Hata"; t.detail=t.cancelled?"":(error.getMessage()==null?"İndirme başarısız.":error.getMessage());
        } finally { if(tmp!=null) tmp.delete(); }
    }
    private static void sequentialFrom(Task t,HttpURLConnection c,File file) throws IOException {
        check(t);
        try(InputStream in=c.getInputStream(); OutputStream out=new BufferedOutputStream(new FileOutputStream(file))) {
            byte[] b=new byte[BUFFER]; int n; while((n=in.read(b))!=-1) { check(t); out.write(b,0,n); t.done.addAndGet(n); }
        }
        if(t.total>=0 && t.done.get()!=t.total) throw new IOException("Sunucu yanıtı eksik.");
    }
    private void parallel(Task t,URL url,File file,long size,String validator) throws IOException {
        int count=(int)Math.min(t.requestedParts, Math.max(1,size/(1024*1024L)));
        t.parts=count;
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")) { out.setLength(size); }
        ExecutorService workers=Executors.newFixedThreadPool(count);
        CompletionService<Void> completion=new ExecutorCompletionService<>(workers);
        List<Future<Void>> futures=new ArrayList<>();
        for(int i=0;i<count;i++) {
            final long from=i*size/count,to=(i+1)*size/count-1;
            futures.add(completion.submit(()->{ downloadPart(t,url,file,from,to,size,validator); return null; }));
        }
        try {
            for(int i=0;i<count;i++) { check(t); completion.take().get(); }
            if(t.done.get()!=size) throw new IOException("Parça boyutları eşleşmedi.");
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException("İptal edildi"); }
        catch(ExecutionException e) { throw new IOException("Parçalı indirme başarısız.",e.getCause()); }
        finally {
            for(Future<Void> f:futures) f.cancel(true); workers.shutdownNow();
            try { if(!workers.awaitTermination(40,TimeUnit.SECONDS)) throw new IOException("Parçalı bağlantılar kapatılamadı."); }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); throw new InterruptedIOException("İptal edildi"); }
        }
    }
    private void downloadPart(Task t,URL url,File file,long from,long to,long total,String validator) throws IOException {
        HttpURLConnection c=open(url,"bytes="+from+"-"+to,validator);
        try {
            if(c.getResponseCode()!=206) throw new IOException("Sunucu aralığı kabul etmedi.");
            safeResponse(c);
            Matcher m=RANGE.matcher(String.valueOf(c.getHeaderField("Content-Range")));
            if(!m.matches() || Long.parseLong(m.group(1))!=from || Long.parseLong(m.group(2))!=to || Long.parseLong(m.group(3))!=total) throw new IOException("Sunucu yanlış aralık döndürdü.");
            String returned=validator.startsWith("\"")?c.getHeaderField("ETag"):c.getHeaderField("Last-Modified");
            if(returned!=null && !returned.equals(validator)) throw new IOException("Video sunucuda değişti.");
            try(InputStream in=c.getInputStream(); RandomAccessFile out=new RandomAccessFile(file,"rw")) {
                out.seek(from); byte[] buf=new byte[BUFFER]; long remain=to-from+1;
                while(remain>0) { check(t); int n=in.read(buf,0,(int)Math.min(remain,buf.length)); if(n<0) throw new EOFException("Parça eksik."); out.write(buf,0,n); remain-=n; t.done.addAndGet(n); }
                if(in.read()!=-1) throw new IOException("Fazla parça verisi.");
            }
        } finally { c.disconnect(); }
    }
}
