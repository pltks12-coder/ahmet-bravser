package com.ahmet.bravser;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.util.Base64;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class MainActivity extends Activity {
    static final int BG=0xff121823,CARD=0xff1d2837,TEXT=0xfff4f7fa,MUTED=0xff9eacc0,ACCENT=0xff49dbaf;
    static final int PICK_FOLDER=203;
    SharedPreferences prefs; Uri folder; DownloadEngine engine;
    FrameLayout frame, content; LinearLayout root, browser, page, toolbar; WebView web; EditText address;
    TextView badge, browserTab, downloadsTab, libraryTab, folderLabel; Button detectButton;
    final Handler handler=new Handler(Looper.getMainLooper());
    final LinkedHashSet<String> videos=new LinkedHashSet<>();
    final Map<DownloadEngine.Task,JobRow> rows=new LinkedHashMap<>();
    String screen="browser", scanPage=""; int parts=8; boolean unlocked=false, lockVisible=false, pickerOpen=false, stopped=false;
    View fullScreen; WebChromeClient.CustomViewCallback fullCallback; VideoView player;
    String pendingUrl;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b); prefs=getSharedPreferences("settings",MODE_PRIVATE); engine=new DownloadEngine(this);
        parts=prefs.getInt("parts",8); String stored=prefs.getString("folder",null); if(stored!=null) folder=Uri.parse(stored);
        buildUI(); showBrowser(); if(hasPin()) showLock(); else unlocked=true;
        web.loadUrl("https://www.google.com"); handler.post(tick);
    }
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    TextView heading(String s,int size){TextView t=text(s,size,TEXT);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setTextSize(13);b.setAllCaps(false);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(12),0,dp(12),0);b.setTextColor(primary?BG:TEXT);b.setBackgroundTintList(ColorStateList.valueOf(primary?ACCENT:CARD));return b;}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void addButton(LinearLayout l,Button b,int height,boolean weighted){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(weighted?0:-2,dp(height),weighted?1:0);p.setMargins(dp(3),0,dp(3),0);l.addView(b,p);}
    void gap(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void buildUI(){
        frame=new FrameLayout(this); root=col();root.setBackgroundColor(BG);frame.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(frame);
        LinearLayout brand=row();brand.setPadding(dp(16),dp(8),dp(8),dp(6));
        TextView title=heading("Ahmet bravser",21);brand.addView(title,new LinearLayout.LayoutParams(0,dp(42),1));
        Button settings=button("Ayarlar",false);addButton(brand,settings,40,false);settings.setOnClickListener(v->showSettings());root.addView(brand);
        content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout tabs=row();tabs.setPadding(dp(6),dp(5),dp(6),dp(7));
        browserTab=tab("Tarayıcı",()->showBrowser()); downloadsTab=tab("İndirmeler",()->showDownloads()); libraryTab=tab("Videolar",()->showLibrary());
        for(TextView t:new TextView[]{browserTab,downloadsTab,libraryTab})tabs.addView(t,new LinearLayout.LayoutParams(0,dp(49),1));root.addView(tabs);
        browser=col(); browser.setBackgroundColor(BG);
        LinearLayout urlbar=row();urlbar.setPadding(dp(9),0,dp(9),dp(6));
        address=new EditText(this);address.setSingleLine(true);address.setTextColor(TEXT);address.setHintTextColor(MUTED);address.setTextSize(14);address.setPadding(dp(12),0,dp(12),0);address.setBackground(bg(CARD,12));address.setHint("Adres veya arama");address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);address.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlbar.addView(address,new LinearLayout.LayoutParams(0,dp(46),1));Button go=button("Git",true);addButton(urlbar,go,46,false);browser.addView(urlbar);
        toolbar=row();toolbar.setPadding(dp(6),0,dp(6),dp(4));
        Button back=button("‹",false),forward=button("›",false),reload=button("↻",false);detectButton=button("Video bul",false);Button paste=button("Bağlantı",true);
        for(Button b:new Button[]{back,forward,reload}) addButton(toolbar,b,40,false);addButton(toolbar,detectButton,40,true);addButton(toolbar,paste,40,true);browser.addView(toolbar);
        badge=text("İzinli video dosyalarını algıla ve indir",12,MUTED);badge.setPadding(dp(12),0,dp(12),dp(6));browser.addView(badge);
        web=new WebView(this);web.setBackgroundColor(Color.WHITE);WebSettings ws=web.getSettings();
        ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setMediaPlaybackRequiresUserGesture(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setSafeBrowsingEnabled(true);ws.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r){String scheme=r.getUrl().getScheme();return !("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme));}
            @Override public void onPageStarted(WebView w,String url,android.graphics.Bitmap icon){videos.clear();scanPage=url;updateBadge();if(!address.hasFocus())address.setText(url);}
            @Override public void onPageFinished(WebView w,String url){if(!address.hasFocus())address.setText(url);scan(false);}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onShowCustomView(View v,CustomViewCallback c){if(fullScreen!=null){c.onCustomViewHidden();return;}fullScreen=v;fullCallback=c;frame.addView(v,new FrameLayout.LayoutParams(-1,-1));root.setVisibility(View.GONE);getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);}
            @Override public void onHideCustomView(){hideFullScreen();}
        });
        web.setDownloadListener((url,ua,cd,mime,len)->confirmDownload(url));
        browser.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        go.setOnClickListener(v->navigate());address.setOnEditorActionListener((v,a,e)->{navigate();return true;});
        back.setOnClickListener(v->{if(web.canGoBack())web.goBack();});forward.setOnClickListener(v->{if(web.canGoForward())web.goForward();});reload.setOnClickListener(v->web.reload());
        detectButton.setOnClickListener(v->scan(true));paste.setOnClickListener(v->pasteLink());
    }
    TextView tab(String s,Runnable run){TextView t=text(s,14,MUTED);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setOnClickListener(v->run.run());return t;}
    void select(String name){if(player!=null){player.stopPlayback();player=null;}screen=name;content.removeAllViews();for(TextView t:new TextView[]{browserTab,downloadsTab,libraryTab}){t.setTextColor(MUTED);t.setBackgroundColor(Color.TRANSPARENT);}TextView active=name.equals("browser")?browserTab:name.equals("downloads")?downloadsTab:libraryTab;active.setTextColor(ACCENT);active.setBackground(bg(CARD,12));}
    void showBrowser(){select("browser");content.addView(browser,new FrameLayout.LayoutParams(-1,-1));web.onResume();}
    void navigate(){String s=address.getText().toString().trim();if(s.isEmpty())return; if(!s.matches("(?i)^https?://.*")){if(s.contains(".")&&!s.contains(" ")&&!s.contains(":"))s="https://"+s;else s="https://www.google.com/search?q="+Uri.encode(s);}address.clearFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);web.loadUrl(s);}
    boolean isHttp(String u){if(u==null)return false;Uri parsed=Uri.parse(u);return ("https".equalsIgnoreCase(parsed.getScheme())||"http".equalsIgnoreCase(parsed.getScheme()))&&parsed.getHost()!=null;}
    void scan(boolean show){
        if(web==null)return;final String url=web.getUrl();if(!isHttp(url)){if(show)showVideos();return;}
        web.evaluateJavascript("(function(){var a=[];document.querySelectorAll('video').forEach(function(v){if(v.mediaKeys)return;if(v.currentSrc)a.push(v.currentSrc);if(v.src)a.push(v.src);v.querySelectorAll('source').forEach(function(s){if(s.src)a.push(s.src)});});return a.filter(function(x){return /^https?:\\/\\//i.test(x);}).slice(0,50);})()",value->{
            if(!Objects.equals(url,web.getUrl()))return;
            try{JSONArray data=new JSONArray(value);for(int i=0;i<data.length();i++){String u=data.optString(i);if(isHttp(u)&&videos.size()<50)videos.add(u);}}catch(Exception ignored){}
            updateBadge();if(show)showVideos();
        });
    }
    void updateBadge(){if(badge==null)return;int n=videos.size();badge.setText(n==0?"Doğrudan video bağlantıları otomatik taranıyor":n+" video bağlantısı bulundu");detectButton.setText(n==0?"Video bul":"Video ("+n+")");}
    void showVideos(){if(videos.isEmpty()){new AlertDialog.Builder(this).setTitle("Video bulunamadı").setMessage("Sayfada doğrudan video adresi bulunamadı. Videoyu oynatıp tekrar dene veya izinli, doğrudan video bağlantısını yapıştır. DRM, blob ve akış listeleri desteklenmez.").setPositiveButton("Tamam",null).show();return;}
        ArrayList<String> urls=new ArrayList<>(videos);String[] names=new String[urls.size()];for(int i=0;i<names.length;i++){Uri u=Uri.parse(urls.get(i));String name=u.getLastPathSegment();names[i]=(i+1)+". "+(name!=null&&!name.isEmpty()?name:u.getHost());if(names[i].length()>70)names[i]=names[i].substring(0,67)+"…";}
        new AlertDialog.Builder(this).setTitle("Bulunan videolar").setItems(names,(d,w)->confirmDownload(urls.get(w))).setNegativeButton("Kapat",null).setPositiveButton("Tümünü indir",(d,w)->confirmMany(urls)).show();
    }
    void pasteLink(){EditText e=new EditText(this);e.setHint("https://…/video.mp4");e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);e.setSingleLine(true);
        android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null&&cb.hasPrimaryClip()){CharSequence p=cb.getPrimaryClip().getItemAt(0).coerceToText(this);if(p!=null&&isHttp(p.toString().trim()))e.setText(p);}
        new AlertDialog.Builder(this).setTitle("Video bağlantısı").setMessage("Doğrudan video dosyasının adresini gir.").setView(e).setPositiveButton("Devam",(d,w)->confirmDownload(e.getText().toString().trim())).setNegativeButton("İptal",null).show();
    }
    void confirmDownload(String u){if(!isHttp(u)){toast("Bu bağlantı doğrudan HTTP(S) video dosyası değil.");return;}new AlertDialog.Builder(this).setTitle("Video indir").setMessage("Yalnızca sana ait veya kaydetmene izin verilen videoları indir.\n\n"+Uri.parse(u).getHost()).setPositiveButton("İndir",(d,w)->enqueue(u)).setNegativeButton("İptal",null).show();}
    void confirmMany(List<String> urls){new AlertDialog.Builder(this).setTitle(urls.size()+" video indir").setMessage("Bu videoları kaydetme iznin varsa tümünü kuyruğa ekle.").setPositiveButton("İndir",(d,w)->{if(folder==null){toast("Önce bir klasör seç, ardından videoları yeniden seç.");chooseFolder();return;}for(String u:urls)enqueue(u);}).setNegativeButton("İptal",null).show();}
    void enqueue(String u){if(folder==null){pendingUrl=u;chooseFolder();return;}try{engine.enqueue(u,folder,parts);toast("İndirme kuyruğa eklendi");if(screen.equals("downloads"))showDownloads();}catch(Exception e){toast(e.getMessage());}}
    void chooseFolder(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);try{pickerOpen=true;startActivityForResult(i,PICK_FOLDER);}catch(Exception e){pickerOpen=false;toast("Klasör seçici açılamadı.");}}
    @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(req!=PICK_FOLDER)return;pickerOpen=false;if(res==RESULT_OK&&data!=null&&data.getData()!=null){try{Uri selected=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);getContentResolver().takePersistableUriPermission(selected,flags);folder=selected;prefs.edit().putString("folder",folder.toString()).apply();toast("İndirme klasörü seçildi");String u=pendingUrl;pendingUrl=null;if(u!=null)enqueue(u);if(screen.equals("library"))showLibrary();}catch(Exception e){toast("Klasör izni alınamadı.");}}else pendingUrl=null;}
    String folderName(){if(folder==null)return "Henüz seçilmedi";try{return DocumentsContract.getTreeDocumentId(folder);}catch(Exception e){return "Seçili klasör";}}
    LinearLayout makePage(String title,String subtitle){page=col();page.setPadding(dp(13),dp(10),dp(13),dp(12));page.addView(heading(title,25));gap(page,4);page.addView(text(subtitle,13,MUTED));gap(page,12);ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.addView(page);content.addView(sc,new FrameLayout.LayoutParams(-1,-1));return page;}
    void showDownloads(){select("downloads");LinearLayout l=makePage("İndirmeler","Aynı anda 3 dosya • desteklenen kaynaklarda en fazla "+parts+" parça");rows.clear();List<DownloadEngine.Task> tasks=engine.tasks();if(tasks.isEmpty()){l.addView(text("Henüz indirme yok. Tarayıcıda bir video seç veya bağlantı yapıştır.",15,MUTED));gap(l,14);Button b=button("Bağlantıdan indir",true);l.addView(b,new LinearLayout.LayoutParams(-1,dp(46)));b.setOnClickListener(v->pasteLink());return;}for(DownloadEngine.Task job:tasks){JobRow r=new JobRow(job);rows.put(job,r);l.addView(r.card);gap(l,8);}refreshJobs();}
    final class JobRow {final LinearLayout card;final TextView title,status;final ProgressBar progress;final Button action;final DownloadEngine.Task job;JobRow(DownloadEngine.Task j){job=j;card=col();card.setPadding(dp(12),dp(11),dp(12),dp(11));card.setBackground(bg(CARD,14));title=heading(j.name,15);title.setMaxLines(2);card.addView(title);gap(card,6);progress=new ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(ColorStateList.valueOf(ACCENT));card.addView(progress,new LinearLayout.LayoutParams(-1,dp(9)));gap(card,5);status=text("",12,MUTED);card.addView(status);action=button("İptal",false);gap(card,5);card.addView(action,new LinearLayout.LayoutParams(-1,dp(39)));action.setOnClickListener(v->{if(job.active()){job.cancel();toast("İptal isteniyor");}else if(job.saved!=null)play(job.saved,job.name);else{try{engine.enqueue(job.url,job.tree,job.requestedParts);showDownloads();}catch(Exception e){toast(e.getMessage());}}});}void refresh(){title.setText(job.name);progress.setIndeterminate(job.active()&&job.total<=0);progress.setProgress(job.percent());String info=job.state+" • "+pretty(job.done.get());if(job.total>0)info+=" / "+pretty(job.total)+" • %"+job.percent();if(job.state.equals("İndiriliyor"))info+=" • "+pretty(job.speed())+"/sn • "+job.parts+" bağlantı";if(!job.detail.isEmpty())info+="\n"+job.detail;status.setText(info);action.setText(job.active()?"İptal":job.saved!=null?"Oynat":"Tekrar indir");}}
    String pretty(long bytes){if(bytes<1024)return bytes+" B";if(bytes<1024*1024)return String.format(Locale.ROOT,"%.1f KB",bytes/1024.0);return String.format(Locale.ROOT,"%.1f MB",bytes/(1024.0*1024));}
    void refreshJobs(){if(screen.equals("downloads")){if(rows.size()!=engine.tasks().size()){showDownloads();return;}for(JobRow r:rows.values())r.refresh();}long count=0;for(DownloadEngine.Task j:engine.tasks())if(j.active())count++;downloadsTab.setText(count==0?"İndirmeler":"İndirmeler ("+count+")");}
    void showLibrary(){select("library");LinearLayout l=makePage("Videolar",folderName());Button choose=button("Klasör seç",false);l.addView(choose,new LinearLayout.LayoutParams(-1,dp(44)));choose.setOnClickListener(v->chooseFolder());gap(l,12);if(folder==null){l.addView(text("İndirdiğin videoları görmek için klasörünü seç.",15,MUTED));return;}
        String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE};
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder));int count=0;
        try(Cursor c=getContentResolver().query(children,cols,null,null,null)){if(c!=null)while(c.moveToNext()){String mime=c.getString(2),name=c.getString(1);if((mime!=null&&mime.startsWith("video/"))||(name!=null&&name.matches("(?i).*\\.(mp4|webm|m4v|mkv|mov|mpeg|mpg|3gp|avi)$"))){Uri file=DocumentsContract.buildDocumentUriUsingTree(folder,c.getString(0));LinearLayout card=col();card.setBackground(bg(CARD,13));card.setPadding(dp(13),dp(9),dp(13),dp(9));card.addView(heading(name,15));card.addView(text(pretty(c.getLong(3))+" • Oynatmak için dokun",12,MUTED));card.setOnClickListener(v->play(file,name));l.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(l,8);count++;}}}catch(Exception e){l.addView(text("Klasör açılamadı. Yeniden seçmeyi dene.",15,MUTED));return;}if(count==0)l.addView(text("Bu klasörde video bulunamadı.",15,MUTED));}
    void play(Uri uri,String name){select("player");LinearLayout l=col();l.setPadding(dp(8),dp(8),dp(8),dp(8));l.setBackgroundColor(BG);Button back=button("‹ Videolara dön",false);l.addView(back,new LinearLayout.LayoutParams(-1,dp(42)));back.setOnClickListener(v->showLibrary());TextView h=heading(name,16);h.setPadding(dp(8),dp(8),dp(8),dp(8));l.addView(h);FrameLayout area=new FrameLayout(this);area.setBackgroundColor(Color.BLACK);l.addView(area,new LinearLayout.LayoutParams(-1,0,1));player=new VideoView(this);area.addView(player,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);player.setVideoURI(uri);player.setOnErrorListener((m,a,b)->{toast("Bu video biçimi cihazın oynatıcısında desteklenmiyor.");return true;});player.setOnPreparedListener(m->player.start());content.addView(l,new FrameLayout.LayoutParams(-1,-1));}
    void hideFullScreen(){if(fullScreen!=null){frame.removeView(fullScreen);fullScreen=null;root.setVisibility(View.VISIBLE);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);if(fullCallback!=null)fullCallback.onCustomViewHidden();fullCallback=null;}}
    void showSettings(){String[] options={"İndirme klasörü: "+folderName(),"Parça sayısı: "+parts,hasPin()?"PIN değiştir veya kaldır":"Uygulama PIN'i oluştur","Tarayıcı geçmişi ve oturum verilerini temizle"};new AlertDialog.Builder(this).setTitle("Ayarlar").setItems(options,(d,w)->{if(w==0)chooseFolder();else if(w==1)chooseParts();else if(w==2)pinSettings();else new AlertDialog.Builder(this).setTitle("Tarayıcı verileri silinsin mi?").setMessage("Web oturumların kapanabilir. İndirilen videolar silinmez.").setNegativeButton("İptal",null).setPositiveButton("Temizle",(a,b)->{web.clearCache(true);web.clearHistory();CookieManager.getInstance().removeAllCookies(null);WebStorage.getInstance().deleteAllData();toast("Tarayıcı verileri temizlendi");}).show();}).setNegativeButton("Kapat",null).show();}
    void chooseParts(){int[] values={1,4,8,16};String[] labels={"1 — standart","4 — dengeli","8 — hızlı","16 — desteklenirse"};int index=2;for(int i=0;i<values.length;i++)if(parts==values[i])index=i;new AlertDialog.Builder(this).setTitle("Dosya başına bağlantı").setSingleChoiceItems(labels,index,(d,w)->{parts=values[w];prefs.edit().putInt("parts",parts).apply();d.dismiss();if(screen.equals("downloads"))showDownloads();}).setNegativeButton("Kapat",null).show();}
    boolean hasPin(){return prefs.contains("pinHash")&&prefs.contains("pinSalt");}
    EditText pinField(){EditText e=new EditText(this);e.setHint("4–8 rakam");e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);return e;}
    byte[] hash(String pin,byte[] salt)throws Exception{PBEKeySpec spec=new PBEKeySpec(pin.toCharArray(),salt,100000,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}}
    boolean valid(String pin){try{byte[] salt=Base64.decode(prefs.getString("pinSalt",""),Base64.NO_WRAP);byte[] expected=Base64.decode(prefs.getString("pinHash",""),Base64.NO_WRAP);return MessageDigest.isEqual(expected,hash(pin,salt));}catch(Exception e){return false;}}
    void savePin(String pin){try{byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);prefs.edit().putString("pinSalt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("pinHash",Base64.encodeToString(hash(pin,salt),Base64.NO_WRAP)).apply();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);toast("PIN kaydedildi");}catch(Exception e){toast("PIN kaydedilemedi.");}}
    void newPin(){LinearLayout fields=col();fields.setPadding(dp(20),0,dp(20),0);EditText first=pinField(),second=pinField();second.setHint("PIN tekrar");fields.addView(first);fields.addView(second);AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Yeni PIN").setMessage("PIN uygulamaya girişte sorulur. İndirilen dosyaları şifrelemez.").setView(fields).setNegativeButton("İptal",null).setPositiveButton("Kaydet",null).create();dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String s=first.getText().toString();if(!s.matches("[0-9]{4,8}")){first.setError("4–8 rakam gir");return;}if(!s.equals(second.getText().toString())){second.setError("PIN eşleşmiyor");return;}savePin(s);dlg.dismiss();}));dlg.show();}
    void pinSettings(){if(!hasPin()){newPin();return;}EditText e=pinField();AlertDialog d=new AlertDialog.Builder(this).setTitle("Mevcut PIN").setView(e).setNegativeButton("İptal",null).setPositiveButton("Devam",null).create();d.setOnShowListener(q->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(!valid(e.getText().toString())){e.setError("PIN yanlış");return;}d.dismiss();new AlertDialog.Builder(this).setTitle("PIN ayarları").setItems(new String[]{"PIN değiştir","PIN kaldır"},(a,b)->{if(b==0)newPin();else{prefs.edit().remove("pinSalt").remove("pinHash").apply();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);toast("PIN kaldırıldı");}}).show();}));d.show();}
    void showLock(){if(lockVisible||!hasPin())return;lockVisible=true;unlocked=false;getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);root.setVisibility(View.INVISIBLE);EditText e=pinField();AlertDialog d=new AlertDialog.Builder(this).setTitle("Ahmet bravser kilitli").setMessage("Devam etmek için PIN gir.").setView(e).setCancelable(false).setPositiveButton("Aç",null).setNegativeButton("Çık",(a,b)->finish()).create();d.setOnShowListener(q->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(!valid(e.getText().toString())){e.setError("PIN yanlış");return;}unlocked=true;lockVisible=false;root.setVisibility(View.VISIBLE);d.dismiss();}));d.show();}
    final Runnable tick=new Runnable(){public void run(){if(!isFinishing()&&!isDestroyed()){if(unlocked&&!stopped){if(screen.equals("browser")&&fullScreen==null)scan(false);refreshJobs();}handler.postDelayed(this,1500);}}};
    @Override protected void onStart(){super.onStart();stopped=false;if(hasPin()&&!pickerOpen&&!unlocked)showLock();}
    @Override protected void onStop(){super.onStop();stopped=true;if(hasPin()&&!pickerOpen){unlocked=false;if(player!=null)player.pause();hideFullScreen();root.setVisibility(View.INVISIBLE);}}
    @Override public void onBackPressed(){if(fullScreen!=null){hideFullScreen();return;}if(!screen.equals("browser")){showBrowser();return;}if(web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);if(player!=null)player.stopPlayback();if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}
