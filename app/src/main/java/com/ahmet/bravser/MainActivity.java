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
    TextView browserTab,downloadsTab,libraryTab,tabsButton; FrameLayout webSlot;
    final ArrayList<BrowserTab> tabs=new ArrayList<>(); int activeTab=0; long tabId=0;
    final LinkedHashMap<String,MediaGroup> siteMedia=new LinkedHashMap<>();
    Runnable holdAction; boolean holding=false; float holdX,holdY;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Map<DownloadEngine.Task,JobRow> rows=new LinkedHashMap<>();
    String screen="browser", scanPage=""; int parts=8; boolean unlocked=false, lockVisible=false, pickerOpen=false, stopped=false;
    View fullScreen; WebChromeClient.CustomViewCallback fullCallback; VideoView player;
    final ArrayList<String> pendingUrls=new ArrayList<>();

    @Override public void onCreate(Bundle b) {
        super.onCreate(b); prefs=getSharedPreferences("settings",MODE_PRIVATE); engine=new DownloadEngine(this);
        parts=prefs.getInt("parts",8); String stored=prefs.getString("folder",null); if(stored!=null) folder=Uri.parse(stored);
        buildUI(); restoreTabs(); home(); if(hasPin()) showLock(); else unlocked=true;
        handler.post(tick);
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
    TextView radar; ProgressBar loading;
    final Set<String> playlists=new HashSet<>();
    final java.util.concurrent.ExecutorService inspect=java.util.concurrent.Executors.newFixedThreadPool(2);
    final Set<DownloadEngine.Task> reported=new HashSet<>();
    int displayed=-1;
    void countVideos(int n){
        if(displayed==n)return;displayed=n;updateFloating();
        radar.setText(n==0?"▷":"▶ "+n);radar.setTextSize(n==0?23:14);
        radar.setTextColor(n==0?TEXT:BG);radar.setBackground(bg(n==0?CARD:ACCENT,18));
        radar.setContentDescription(n+" video • Tara");
    }
    void buildUI(){
        frame=new FrameLayout(this);root=col();root.setBackgroundColor(BG);
        frame.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(frame);
        content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        browser=col();browser.setBackgroundColor(BG);
        LinearLayout top=row();top.setPadding(dp(10),dp(7),dp(10),dp(7));
        address=new EditText(this);address.setSingleLine(true);address.setTextColor(TEXT);address.setHintTextColor(MUTED);address.setTextSize(14);address.setPadding(dp(15),0,dp(10),0);
        address.setBackground(bg(CARD,22));address.setHint("Ara veya adres yaz");address.setSelectAllOnFocus(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);address.setImeOptions(EditorInfo.IME_ACTION_GO);
        top.addView(address,new LinearLayout.LayoutParams(0,dp(42),1));
        top.addView(icon("↻","Yenile",()->web.reload()),new LinearLayout.LayoutParams(dp(43),dp(42)));
        radar=icon("▷","Videoları tara",()->requestVideo(false,0,0,fullScreen!=null,null));countVideos(0);
        top.addView(radar,new LinearLayout.LayoutParams(dp(60),dp(39)));browser.addView(top);
        loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        loading.setProgressTintList(ColorStateList.valueOf(ACCENT));browser.addView(loading,new LinearLayout.LayoutParams(-1,dp(3)));
        webSlot=new FrameLayout(this);browser.addView(webSlot,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=row();nav.setPadding(dp(6),dp(6),dp(6),dp(6));
        browserTab=icon("‹","Geri",()->{if(!screen.equals("browser"))showBrowser();else if(web.canGoBack())web.goBack();});
        TextView forward=icon("›","İleri",()->{showBrowser();if(web.canGoForward())web.goForward();});
        TextView home=icon("⌂","Başlangıç",()->home());
        downloadsTab=icon("↓","İndirmeler",()->showDownloads());
        tabsButton=icon("1","Sekmeler",()->showTabs());tabsButton.setTextSize(16);tabsButton.setBackground(bg(CARD,14));
        libraryTab=icon("•••","Menü",()->showMenu());libraryTab.setTextSize(16);
        for(TextView t:new TextView[]{browserTab,forward,home,downloadsTab,tabsButton,libraryTab})nav.addView(t,new LinearLayout.LayoutParams(0,dp(44),1));
        root.addView(nav);
        floating=text("↓  İndir",14,BG);floating.setGravity(Gravity.CENTER);
        floating.setTypeface(Typeface.DEFAULT,Typeface.BOLD);floating.setPadding(dp(16),0,dp(16),0);
        floating.setElevation(dp(7));floating.setBackground(bg(ACCENT,22));
        floating.setContentDescription("Video indirme menüsü");floating.setVisibility(View.GONE);
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.END);
        fp.setMargins(0,0,dp(14),dp(76));frame.addView(floating,fp);
        floating.setOnClickListener(v->requestVideo(false,0,0,fullScreen!=null,null));
        address.setOnEditorActionListener((v,a,e)->{navigate();return true;});
        address.setOnFocusChangeListener((v,f)->{if(!f&&web!=null&&web.getUrl()!=null)address.setText(web.getUrl());});
    }
    void home(){
        select("home");LinearLayout l=makePage("Ahmet bravser","");l.removeAllViews();gap(l,18);
        LinearLayout hero=col();hero.setPadding(dp(21),dp(24),dp(21),dp(23));
        GradientDrawable grad=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff214756,0xff203456,0xff34275e});
        grad.setCornerRadius(dp(26));hero.setBackground(grad);
        TextView name=heading("Ahmet bravser",27);hero.addView(name);gap(hero,18);
        EditText search=new EditText(this);search.setSingleLine(true);search.setBackground(bg(0xff101d30,22));search.setHint("Web’de ara veya adres yaz");search.setHintTextColor(MUTED);search.setTextColor(TEXT);search.setTextSize(15);search.setPadding(dp(15),0,dp(10),0);search.setImeOptions(EditorInfo.IME_ACTION_GO);
        hero.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
        search.setOnEditorActionListener((v,a,e)->{String u=search.getText().toString();showBrowser();address.setText(u);navigate();return true;});
        gap(hero,12);Button link=button("Bağlantıdan indir",true);link.setOnClickListener(v->pasteLink());hero.addView(link,new LinearLayout.LayoutParams(-1,dp(47)));l.addView(hero);
        gap(l,24);l.addView(heading("Hızlı erişim",18));gap(l,10);
        LinearLayout sites=row();
        for(String site:new String[]{"Google","Instagram","TikTok"}){
            Button b=button(site,false);b.setPadding(0,0,0,0);addButton(sites,b,51,true);b.setOnClickListener(v->{showBrowser();web.loadUrl("https://www."+site.toLowerCase(Locale.ROOT)+".com/");});
        }
        l.addView(sites);gap(l,16);
        action(l,"↓","İndirmeler",engine.tasks().size()+" kayıt",()->showDownloads());
        action(l,"▶","Videolarım",folderName(),()->showLibrary());
        action(l,"＋","Yeni sekme",tabs.size()+" sekme açık",()->newTab("https://www.google.com",true));
        action(l,"⚙","Ayarlar","PIN, klasör ve indirme hızı",()->showSettings());
    }
    void action(LinearLayout l,String glyph,String title,String desc,Runnable run){
        LinearLayout item=row();item.setBackground(bg(CARD,17));item.setPadding(dp(13),dp(13),dp(14),dp(13));
        TextView mark=text(glyph,20,ACCENT);mark.setGravity(Gravity.CENTER);mark.setBackground(bg(0xff163c42,14));item.addView(mark,new LinearLayout.LayoutParams(dp(43),dp(43)));
        LinearLayout labels=col();labels.setPadding(dp(14),0,dp(8),0);labels.addView(heading(title,15));TextView sub=text(desc,12,MUTED);sub.setSingleLine(true);labels.addView(sub);
        item.addView(labels,new LinearLayout.LayoutParams(0,-2,1));item.addView(text("›",24,MUTED));item.setOnClickListener(v->run.run());l.addView(item);gap(l,9);
    }
    TextView icon(String glyph,String desc,Runnable run){TextView v=text(glyph,24,TEXT);v.setGravity(Gravity.CENTER);v.setContentDescription(desc);v.setOnClickListener(x->run.run());return v;}
    void select(String name){if(fullScreen!=null)hideFullScreen();if(player!=null){player.stopPlayback();player=null;}if(web!=null&&!name.equals("browser"))web.onPause();screen=name;updateFloating();content.removeAllViews();downloadsTab.setTextColor(name.equals("downloads")?ACCENT:TEXT);}
    void showBrowser(){select("browser");content.addView(browser,new FrameLayout.LayoutParams(-1,-1));if(web!=null)web.onResume();}
    void navigate(){String s=address.getText().toString().trim();if(s.isEmpty()||web==null)return;if(!s.matches("(?i)^https?://.*")){if(s.contains(".")&&!s.contains(" ")&&!s.contains(":"))s="https://"+s;else s="https://www.google.com/search?q="+Uri.encode(s);}address.clearFocus();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);web.loadUrl(s);}
    boolean isHttp(String u){if(u==null)return false;Uri parsed=Uri.parse(u);return ("https".equalsIgnoreCase(parsed.getScheme())||"http".equalsIgnoreCase(parsed.getScheme()))&&parsed.getHost()!=null;}
    static final class BrowserTab {final LinkedHashSet<String> network=new LinkedHashSet<>(); final long id;String url,title;WebView view;Bundle state;BrowserTab(long id,String url){this.id=id;this.url=url;this.title="Yeni sekme";}}
    void restoreTabs(){try{JSONArray a=new JSONArray(prefs.getString("tabs","[]"));for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);String url=j.optString("url");if(!isHttp(url))continue;BrowserTab t=new BrowserTab(++tabId,url);t.title=j.optString("title","Yeni sekme");tabs.add(t);}}catch(Exception ignored){}if(tabs.isEmpty())tabs.add(new BrowserTab(++tabId,"https://www.google.com"));activate(Math.max(0,Math.min(tabs.size()-1,prefs.getInt("activeTab",0))));}
    void persistTabs(){JSONArray a=new JSONArray();for(BrowserTab t:tabs){try{JSONObject j=new JSONObject();j.put("url",t.url);j.put("title",t.title);a.put(j);}catch(Exception ignored){}}prefs.edit().putString("tabs",a.toString()).putInt("activeTab",activeTab).apply();}
    WebView createWeb(BrowserTab tab){
        WebView w=new WebView(this);w.setBackgroundColor(Color.WHITE);WebSettings ws=w.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setMediaPlaybackRequiresUserGesture(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setSafeBrowsingEnabled(true);ws.setSupportMultipleWindows(true);ws.setJavaScriptCanOpenWindowsAutomatically(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                String u=r.getUrl().toString(),path=r.getUrl().getPath();
                if("GET".equals(r.getMethod())&&isHttp(u)&&u.length()<8192&&path!=null&&path.matches("(?i).*\\.(mp4|webm|m4v|mov|mkv|m3u8)")&&!path.matches("(?i).*/(?:seg(?:ment)?|chunk|fragment|init)[-_]?[0-9]*\\.mp4"))
                    handler.post(()->{if(tab.view==v&&tab.network.size()<100)tab.network.add(u);});
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){String url=r.getUrl().toString();if(!isHttp(url))return true;return false;}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){tab.url=url;tab.network.clear();if(v==web){countVideos(0);cancelHold();if(!address.hasFocus())address.setText(url);}}
            @Override public void onPageFinished(WebView v,String url){tab.url=url;if(v==web&&!address.hasFocus())address.setText(url);persistTabs();if(v==web)scan(v,false,0,0,false,false);}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){if(v.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)v.getParent()).removeView(v);v.destroy();tab.view=null;tab.state=null;if(web==v){web=null;activate(tabs.indexOf(tab));toast("Sekme yeniden açıldı.");}return true;}
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int n){if(v==web){loading.setProgress(n);loading.setVisibility(n>=100?View.INVISIBLE:View.VISIBLE);}}
            @Override public void onReceivedTitle(WebView v,String title){tab.title=title==null?"Sekme":title;persistTabs();}
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,Message msg){if(!gesture)return false;BrowserTab t=new BrowserTab(++tabId,"https://www.google.com");tabs.add(t);t.view=createWeb(t);WebView.WebViewTransport transport=(WebView.WebViewTransport)msg.obj;transport.setWebView(t.view);msg.sendToTarget();activate(tabs.size()-1);return true;}
            @Override public void onCloseWindow(WebView v){int i=tabs.indexOf(tab);if(i>=0)closeTab(i);}
            @Override public void onShowCustomView(View v,CustomViewCallback c){if(w!=web||fullScreen!=null){c.onCustomViewHidden();return;}fullScreen=v;fullCallback=c;frame.addView(v,new FrameLayout.LayoutParams(-1,-1));root.setVisibility(View.GONE);updateFloating();getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);}
            @Override public void onHideCustomView(){hideFullScreen();}
        });
        w.setOnLongClickListener(v->{
            WebView.HitTestResult result=w.getHitTestResult();
            if(result!=null&&isHttp(result.getExtra())&&(result.getType()==WebView.HitTestResult.SRC_ANCHOR_TYPE||result.getType()==WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)){
                if(holding)anchor=result.getExtra();
            }
            return true;
        });
        w.setDownloadListener((url,ua,cd,mime,len)->{if(w==web&&unlocked)confirmDownload(url);});return w;
    }
    void activate(int index){if(index<0||index>=tabs.size())return;cancelHold();if(fullScreen!=null)hideFullScreen();if(web!=null)web.onPause();webSlot.removeAllViews();countVideos(0);activeTab=index;BrowserTab tab=tabs.get(index);if(tab.view==null){tab.view=createWeb(tab);if(tab.state==null||tab.view.restoreState(tab.state)==null)tab.view.loadUrl(tab.url);}web=tab.view;webSlot.addView(web,new FrameLayout.LayoutParams(-1,-1));address.setText(tab.url);address.clearFocus();tabsButton.setText(String.valueOf(tabs.size()));showBrowser();trimTabs();persistTabs();}
    void trimTabs(){int live=0;for(BrowserTab t:tabs)if(t.view!=null)live++;for(BrowserTab t:tabs){if(live<=6)break;if(t.view==null||t.view==web)continue;t.state=new Bundle();t.view.saveState(t.state);if(t.view.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)t.view.getParent()).removeView(t.view);t.view.destroy();t.view=null;live--;}}
    void newTab(String url,boolean activate){BrowserTab t=new BrowserTab(++tabId,isHttp(url)?url:"https://www.google.com");tabs.add(t);if(activate)activate(tabs.size()-1);else{tabsButton.setText(String.valueOf(tabs.size()));persistTabs();}}
    void closeTab(int i){if(i<0||i>=tabs.size())return;BrowserTab t=tabs.remove(i);if(t.view!=null){if(t.view==web)web=null;if(t.view.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)t.view.getParent()).removeView(t.view);t.view.destroy();}if(tabs.isEmpty())tabs.add(new BrowserTab(++tabId,"https://www.google.com"));activate(Math.max(0,Math.min(tabs.size()-1,i<=activeTab?activeTab-1:activeTab)));showTabs();}
    void showTabs(){select("tabs");LinearLayout l=makePage("Sekmeler",tabs.size()+" açık sekme");Button create=button("＋ Yeni sekme",true);l.addView(create,new LinearLayout.LayoutParams(-1,dp(45)));create.setOnClickListener(v->newTab("https://www.google.com",true));gap(l,12);for(int i=tabs.size()-1;i>=0;i--){final int index=i;BrowserTab t=tabs.get(i);LinearLayout entry=row();entry.setPadding(dp(12),dp(8),dp(5),dp(8));entry.setBackground(bg(i==activeTab?0xff244438:CARD,12));LinearLayout labels=col();TextView h=heading(t.title,15);h.setSingleLine(true);labels.addView(h);TextView label=text(t.url,11,MUTED);label.setSingleLine(true);labels.addView(label);entry.addView(labels,new LinearLayout.LayoutParams(0,-2,1));labels.setOnClickListener(v->activate(index));TextView close=icon("×","Sekmeyi kapat",()->closeTab(index));entry.addView(close,new LinearLayout.LayoutParams(dp(44),dp(42)));l.addView(entry,new LinearLayout.LayoutParams(-1,-2));gap(l,7);}}
    void showMenu(){String[] options={"Tarayıcı","Sayfadaki videolar","Bağlantıdan indir","Yeni sekme","Videolarım","Ayarlar"};new AlertDialog.Builder(this).setItems(options,(d,w)->{switch(w){case 0:showBrowser();break;case 1:showBrowser();requestVideo(false,0,0,fullScreen!=null,null);break;case 2:pasteLink();break;case 3:newTab("https://www.google.com",true);break;case 4:showLibrary();break;case 5:showSettings();break;}}).show();}
    String anchor;
    AlertDialog discovery;
    TextView discoveryStatus;
    TextView floating;
    int inquiry;
    void cancelHold(){
        if(holdAction!=null)handler.removeCallbacks(holdAction);
        holdAction=null;holding=false;anchor=null;
    }
    void linkMenu(String link){
        if(!isHttp(link)||!unlocked||stopped)return;
        new AlertDialog.Builder(this).setItems(new String[]{"Arka sekmede aç","Yeni sekmede aç","Video olarak indir"},
            (d,i)->{if(i==2)confirmDownload(link);else newTab(link,i==1);}).show();
    }
    void closeDiscovery(){
        if(discovery!=null)discovery.dismiss();
        discovery=null;
    }
    void requestVideo(boolean hit,double rx,double ry,boolean full,String link){
        if(!unlocked||stopped||isFinishing()||web==null)return;
        closeDiscovery();
        int token=++inquiry;
        LinearLayout box=col();box.setPadding(dp(20),dp(16),dp(20),dp(16));
        TextView title=heading("Videoyu indir",22);box.addView(title);gap(box,10);
        discoveryStatus=text("Oynatıcı ve bağlantılar taranıyor…",14,MUTED);
        box.addView(discoveryStatus);gap(box,14);
        Button retry=button("Tekrar tara",true);retry.setOnClickListener(v->requestVideo(hit,rx,ry,full,link));
        box.addView(retry,new LinearLayout.LayoutParams(-1,dp(48)));
        Button paste=button("Bağlantıdan indir",false);
        paste.setOnClickListener(v->{closeDiscovery();pasteLink();});
        box.addView(paste,new LinearLayout.LayoutParams(-1,dp(48)));
        if(isHttp(link)){
            Button more=button("Bağlantı seçenekleri",false);
            more.setOnClickListener(v->{closeDiscovery();linkMenu(link);});box.addView(more);
        }
        AlertDialog d=new AlertDialog.Builder(this).setView(box).create();
        discovery=d;
        d.setOnDismissListener(q->{if(discovery==d){discovery=null;inquiry++;}});
        d.show();Window win=d.getWindow();
        if(win!=null){win.setGravity(Gravity.BOTTOM);win.setBackgroundDrawable(bg(BG,22));win.setLayout(-1,-2);}
        handler.postDelayed(()->{
            if(token==inquiry&&discovery==d)
                discoveryStatus.setText("Kaynak alınamadı. Videoyu oynatıp tekrar tara. Korumalı yayınlar desteklenmez.");
        },2800);
        scan(web,hit,rx,ry,full,true);
    }
    void updateFloating(){
        if(floating==null)return;
        boolean full=fullScreen!=null;
        floating.setText(displayed>0?"↓  İndir  ·  "+displayed:"↓  İndir");
        floating.setVisibility(unlocked&&!stopped&&screen.equals("browser")&&(full||displayed>0)?View.VISIBLE:View.GONE);
        if(full)floating.bringToFront();
    }
    boolean swallowed;
    @Override public boolean dispatchTouchEvent(MotionEvent ev){
        int a=ev.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){cancelHold();swallowed=false;}
        if(swallowed)return true;
        if(unlocked&&!stopped&&screen.equals("browser")&&web!=null){
            if(a==MotionEvent.ACTION_DOWN){
                View target=fullScreen==null?web:fullScreen;
                int[] pos=new int[2];target.getLocationOnScreen(pos);
                float x=ev.getRawX()-pos[0],y=ev.getRawY()-pos[1];
                android.graphics.Rect bounds=new android.graphics.Rect();
                boolean onButton=floating.getGlobalVisibleRect(bounds)&&bounds.contains((int)ev.getRawX(),(int)ev.getRawY());
                if(!onButton&&x>=0&&y>=0&&x<target.getWidth()&&y<target.getHeight()){
                    holding=true;holdX=ev.getRawX();holdY=ev.getRawY();
                    double rx=x/target.getWidth(),ry=y/target.getHeight();
                    boolean full=fullScreen!=null;WebView pressed=web;
                    long start=ev.getDownTime();float px=ev.getX(),py=ev.getY();
                    holdAction=()->{
                        if(!holding||!unlocked||stopped||pressed!=web||!screen.equals("browser"))return;
                        holding=false;swallowed=true;
                        MotionEvent cancel=MotionEvent.obtain(start,SystemClock.uptimeMillis(),MotionEvent.ACTION_CANCEL,px,py,0);
                        super.dispatchTouchEvent(cancel);cancel.recycle();
                        target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        requestVideo(true,rx,ry,full,anchor);
                    };
                    handler.postAtTime(holdAction,start+2000);
                }
            }else if(a==MotionEvent.ACTION_MOVE&&holding){
                if(Math.hypot(ev.getRawX()-holdX,ev.getRawY()-holdY)>dp(26))cancelHold();
            }else if(a==MotionEvent.ACTION_UP){
                String link=anchor;boolean show=holding&&isHttp(link);cancelHold();
                if(show){handler.post(()->linkMenu(link));}
            }else if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_DOWN)cancelHold();
        }
        return super.dispatchTouchEvent(ev);
    }
    static final class Choice{final String url,q;Choice(String url,String q){this.url=url;this.q=q.isEmpty()?"Orijinal":q;}}
    static final class MediaGroup{final String key,host,title;final boolean selected;final ArrayList<Choice> choices=new ArrayList<>();MediaGroup(String key,String host,String title,boolean selected){this.key=key;this.host=host;this.title=title;this.selected=selected;}}
    void scan(WebView view,boolean hit,double rx,double ry,boolean full,boolean show){
        final int token=inquiry;
        if(view==null||!isHttp(view.getUrl())){if(show&&discovery!=null)discoveryStatus.setText("Önce bir video sayfası aç.");return;}
        String url=view.getUrl(),host=Uri.parse(url).getHost();
        BrowserTab tab=tabs.get(activeTab);
        view.evaluateJavascript(MediaProbe.script(rx,ry,hit,full),raw->{
            if(view!=web||!Objects.equals(url,view.getUrl())||!unlocked||stopped||!screen.equals("browser"))return;
            ArrayList<MediaGroup> found=new ArrayList<>();Set<String> seen=new HashSet<>();MediaGroup selected=null;
            try{
                JSONArray data=new JSONArray(raw);
                for(int i=0;i<data.length();i++){
                    JSONObject j=data.getJSONObject(i);
                    MediaGroup g=new MediaGroup(url+"#"+j.optString("id"),host,j.optString("title","Video"),j.optBoolean("selected"));
                    JSONArray opts=j.optJSONArray("choices");
                    if(opts!=null)for(int k=0;k<opts.length();k++){
                        JSONObject o=opts.getJSONObject(k);String u=o.optString("url");
                        if(isHttp(u)){g.choices.add(new Choice(u,o.optString("q")));seen.add(u);}
                    }
                    if(g.selected)selected=g;
                    if(!g.choices.isEmpty())found.add(g);
                }
            }catch(Exception ignored){}
            for(String u:new ArrayList<>(tab.network)){
                if(!seen.add(u))continue;
                String name=Uri.parse(u).getLastPathSegment();
                MediaGroup g=new MediaGroup(u,host,(Stream.playlist(u)?"HLS  •  ":"Video  •  ")+(name==null?host:name),false);
                g.choices.add(new Choice(u,""));found.add(g);
            }
            for(MediaGroup g:found)siteMedia.put(host+"|"+g.choices.get(0).url,g);
            while(siteMedia.size()>500)siteMedia.remove(siteMedia.keySet().iterator().next());
            countVideos(found.size());if(!show||token!=inquiry||discovery==null||!discovery.isShowing())return;
            if(found.isEmpty()){
                discoveryStatus.setText("İndirilebilir dosya bulunamadı. Videoyu oynatıp tekrar tara. Site erişimi kısıtlamış veya farklı bir yayın biçimi kullanıyor olabilir.");
                return;
            }
            closeDiscovery();
            if(hit&&selected!=null&&!selected.choices.isEmpty()){showVideoSheet(selected);return;}

            if(found.size()==1)showVideoSheet(found.get(0));else showMediaList(found);
        });
    }
    void showMediaList(ArrayList<MediaGroup> found){
        LinearLayout panel=col();panel.setPadding(dp(16),dp(14),dp(16),dp(14));
        panel.addView(heading("Bulunan videolar  ·  "+found.size(),20));gap(panel,14);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);AlertDialog dialog=new AlertDialog.Builder(this).setView(scroll).create();
        for(MediaGroup g:found){
            Choice c=g.choices.get(0);
            action(panel,"▶",g.title,Uri.parse(c.url).getHost()+"  •  "+(Stream.playlist(c.url)?"HLS":g.choices.size()>1?g.choices.size()+" seçenek":c.q),()->{dialog.dismiss();showVideoSheet(g);});
        }
        dialog.show();
    }
    void showVideoSheet(MediaGroup g){
        boolean hls=false;for(Choice c:g.choices)if(Stream.playlist(c.url))hls=true;
        if(!hls){sheet(g);return;}
        AlertDialog wait=new AlertDialog.Builder(this).setMessage("Yayın kaliteleri okunuyor…").setNegativeButton("Vazgeç",null).show();
        inspect.execute(()->{
            MediaGroup expanded=new MediaGroup(g.key,g.host,g.title,true);String failure="Yayın okunamadı.";
            for(Choice c:g.choices){
                if(!Stream.playlist(c.url)){expanded.choices.add(c);continue;}
                try{
                    Stream list=Stream.read(c.url,engine.agent);
                    if(list.variants.isEmpty())expanded.choices.add(c);
                    for(Stream.Variant v:list.variants)expanded.choices.add(new Choice(v.url,v.label));
                }catch(Exception e){failure=e.getMessage();}
            }
            String problem=failure;
            handler.post(()->{
                if(isDestroyed()||isFinishing()||!wait.isShowing())return;wait.dismiss();
                if(!unlocked||stopped)return;
                if(expanded.choices.isEmpty()){toast(problem);return;}
                for(Choice c:expanded.choices)if(!g.choices.contains(c)||Stream.playlist(c.url))playlists.add(c.url);
                sheet(expanded);
            });
        });
    }
    void sheet(MediaGroup g){
        LinearLayout p=col();p.setPadding(dp(21),dp(20),dp(21),dp(18));p.addView(heading("Videoyu indir",22));gap(p,8);
        TextView t=text(g.title,14,MUTED);t.setMaxLines(2);p.addView(t);gap(p,10);
        RadioGroup rg=new RadioGroup(this);int id=100;
        for(Choice c:g.choices){
            RadioButton b=new RadioButton(this);b.setId(id++);b.setTextColor(TEXT);
            String path=Uri.parse(c.url).getLastPathSegment();
            String type=playlists.contains(c.url)||Stream.playlist(c.url)?"HLS":path!=null&&path.matches("(?i).*\\.(mp4|webm|mov|mkv|m4v)")?path.substring(path.lastIndexOf('.')+1).toUpperCase(Locale.ROOT):"Video";
            b.setText(c.q+"   ·   "+type+"   ·   "+Uri.parse(c.url).getHost());b.setSingleLine(true);rg.addView(b,new RadioGroup.LayoutParams(-1,dp(48)));
        }
        rg.check(100);p.addView(rg);gap(p,10);
        Button one=button("İndir",true),batch=button("Aynı kalitede en fazla 20 video",false);
        p.addView(one,new LinearLayout.LayoutParams(-1,dp(49)));p.addView(batch,new LinearLayout.LayoutParams(-1,dp(48)));
        p.addView(text(folder==null?"İlk indirmede klasör seç":"Kayıt  ·  "+folderName(),12,MUTED));
        ScrollView sc=new ScrollView(this);sc.addView(p);AlertDialog dialog=new AlertDialog.Builder(this).setView(sc).create();
        one.setOnClickListener(v->{dialog.dismiss();enqueue(g.choices.get(rg.getCheckedRadioButtonId()-100).url);});
        batch.setOnClickListener(v->{Choice choice=g.choices.get(rg.getCheckedRadioButtonId()-100);
            if(!choice.q.matches("[0-9]+p")){toast("Çözünürlük belirtilmediği için aynı kalite doğrulanamıyor.");return;}
            dialog.dismiss();batchQuality(g,choice);
        });
        dialog.show();Window window=dialog.getWindow();if(window!=null){window.setGravity(Gravity.BOTTOM);window.setBackgroundDrawable(bg(BG,22));window.setLayout(-1,-2);}
    }
    void batchQuality(MediaGroup selected,Choice c){LinkedHashSet<String> urls=new LinkedHashSet<>();urls.add(c.url);{ArrayList<MediaGroup> groups=new ArrayList<>(siteMedia.values());Collections.reverse(groups);for(MediaGroup g:groups){if(!Objects.equals(g.host,selected.host))continue;for(Choice alt:g.choices){if(alt.q.equals(c.q)){urls.add(alt.url);break;}}if(urls.size()>=20)break;}}List<String> list=new ArrayList<>(urls);new AlertDialog.Builder(this).setTitle(list.size()+" video • "+c.q).setMessage("Bu sitede açtığın sayfalardan "+list.size()+" video bulundu. 20'ye kadar eklenir. "+(c.q.equals("Orijinal")?"Orijinal dosyaların çözünürlükleri farklı olabilir. ":"Aynı kalite: "+c.q+". ")+"Yalnızca kaydetme iznin olan videoları indir.").setPositiveButton("İndir",(d,w)->enqueueMany(list)).setNegativeButton("İptal",null).show();}
    void pasteLink(){EditText e=new EditText(this);e.setHint("https://…/video.mp4");e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);e.setSingleLine(true);
        android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cb!=null&&cb.hasPrimaryClip()){CharSequence p=cb.getPrimaryClip().getItemAt(0).coerceToText(this);if(p!=null&&isHttp(p.toString().trim()))e.setText(p);}
        new AlertDialog.Builder(this).setTitle("Video bağlantısı").setMessage("Doğrudan video dosyasının adresini gir.").setView(e).setPositiveButton("Devam",(d,w)->confirmDownload(e.getText().toString().trim())).setNegativeButton("İptal",null).show();
    }
    void confirmDownload(String u){if(isHttp(u)&&Stream.playlist(u)){MediaGroup g=new MediaGroup(u,Uri.parse(u).getHost(),"HLS",true);g.choices.add(new Choice(u,""));showVideoSheet(g);return;}if(!isHttp(u)){toast("Bu bağlantı doğrudan HTTP(S) video dosyası değil.");return;}new AlertDialog.Builder(this).setTitle("Video indir").setMessage("Yalnızca sana ait veya kaydetmene izin verilen videoları indir.\n\n"+Uri.parse(u).getHost()).setPositiveButton("İndir",(d,w)->enqueue(u)).setNegativeButton("İptal",null).show();}
    void enqueue(String u){enqueueMany(Collections.singletonList(u));}
    void enqueueMany(List<String> urls){if(folder==null){pendingUrls.clear();pendingUrls.addAll(urls);chooseFolder();return;}int count=0;for(String u:urls){try{engine.enqueue(u,folder,parts,playlists.contains(u));count++;}catch(Exception e){toast(e.getMessage());}}if(count>0)showDownloads();}
    void chooseFolder(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);try{pickerOpen=true;startActivityForResult(i,PICK_FOLDER);}catch(Exception e){pickerOpen=false;toast("Klasör seçici açılamadı.");}}
    @Override protected void onActivityResult(int req,int res,Intent data){super.onActivityResult(req,res,data);if(req!=PICK_FOLDER)return;pickerOpen=false;if(res==RESULT_OK&&data!=null&&data.getData()!=null){try{Uri selected=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);getContentResolver().takePersistableUriPermission(selected,flags);folder=selected;prefs.edit().putString("folder",folder.toString()).apply();toast("İndirme klasörü seçildi");ArrayList<String> batch=new ArrayList<>(pendingUrls);pendingUrls.clear();if(!batch.isEmpty())enqueueMany(batch);if(screen.equals("library"))showLibrary();}catch(Exception e){toast("Klasör izni alınamadı.");}}else pendingUrls.clear();}
    String folderName(){if(folder==null)return "Henüz seçilmedi";try{return DocumentsContract.getTreeDocumentId(folder);}catch(Exception e){return "Seçili klasör";}}
    LinearLayout makePage(String title,String subtitle){page=col();page.setPadding(dp(13),dp(10),dp(13),dp(12));page.addView(heading(title,25));gap(page,4);page.addView(text(subtitle,13,MUTED));gap(page,12);ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.addView(page);content.addView(sc,new FrameLayout.LayoutParams(-1,-1));return page;}
    void showDownloads(){select("downloads");LinearLayout l=makePage("İndirmeler","Aynı anda 3 dosya • desteklenen kaynaklarda en fazla "+parts+" parça");rows.clear();List<DownloadEngine.Task> tasks=engine.tasks();if(tasks.isEmpty()){l.addView(text("Henüz indirme yok. Tarayıcıda bir video seç veya bağlantı yapıştır.",15,MUTED));gap(l,14);Button b=button("Bağlantıdan indir",true);l.addView(b,new LinearLayout.LayoutParams(-1,dp(46)));b.setOnClickListener(v->pasteLink());return;}for(DownloadEngine.Task job:tasks){JobRow r=new JobRow(job);rows.put(job,r);l.addView(r.card);gap(l,8);}refreshJobs();}
    final class JobRow {final LinearLayout card;final TextView title,status;final ProgressBar progress;final Button action;final DownloadEngine.Task job;JobRow(DownloadEngine.Task j){job=j;card=col();card.setPadding(dp(12),dp(11),dp(12),dp(11));card.setBackground(bg(CARD,14));title=heading(j.name,15);title.setMaxLines(2);card.addView(title);gap(card,6);progress=new ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(ColorStateList.valueOf(ACCENT));card.addView(progress,new LinearLayout.LayoutParams(-1,dp(9)));gap(card,5);status=text("",12,MUTED);card.addView(status);action=button("İptal",false);gap(card,5);card.addView(action,new LinearLayout.LayoutParams(-1,dp(39)));action.setOnClickListener(v->{if(job.active()){job.cancel();toast("İptal isteniyor");}else if(job.saved!=null)play(job.saved,job.name);else{try{engine.enqueue(job.url,job.tree,job.requestedParts,job.hls);showDownloads();}catch(Exception e){toast(e.getMessage());}}});}void refresh(){title.setText(job.name);progress.setIndeterminate(job.active()&&job.total<=0);progress.setProgress(job.percent());String info=job.state+" • "+pretty(job.done.get());if(job.total>0)info+=" / "+pretty(job.total)+" • %"+job.percent();if(job.state.equals("İndiriliyor"))info+=" • "+pretty(job.speed())+"/sn • "+job.parts+" bağlantı";if(!job.detail.isEmpty())info+="\n"+job.detail;status.setText(info);action.setText(job.active()?"İptal":job.saved!=null?"Oynat":"Tekrar indir");}}
    String pretty(long bytes){if(bytes<1024)return bytes+" B";if(bytes<1024*1024)return String.format(Locale.ROOT,"%.1f KB",bytes/1024.0);return String.format(Locale.ROOT,"%.1f MB",bytes/(1024.0*1024));}
    void refreshJobs(){if(screen.equals("downloads")){if(rows.size()!=engine.tasks().size()){showDownloads();return;}for(JobRow r:rows.values())r.refresh();}long count=0;for(DownloadEngine.Task j:engine.tasks())if(j.active())count++;else if(reported.add(j)&&!screen.equals("downloads")&&j.state.equals("Hata"))toast("İndirme başarısız. "+j.detail);downloadsTab.setText(count==0?"↓":"↓"+count);downloadsTab.setContentDescription(count==0?"İndirmeler":count+" aktif indirme");}
    void showLibrary(){select("library");LinearLayout l=makePage("Videolar",folderName());Button choose=button("Klasör seç",false);l.addView(choose,new LinearLayout.LayoutParams(-1,dp(44)));choose.setOnClickListener(v->chooseFolder());gap(l,12);if(folder==null){l.addView(text("İndirdiğin videoları görmek için klasörünü seç.",15,MUTED));return;}
        String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE};
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder));int count=0;
        try(Cursor c=getContentResolver().query(children,cols,null,null,null)){if(c!=null)while(c.moveToNext()){String mime=c.getString(2),name=c.getString(1);if((mime!=null&&mime.startsWith("video/"))||(name!=null&&name.matches("(?i).*\\.(mp4|webm|m4v|mkv|mov|mpeg|mpg|3gp|avi|ts)$"))){Uri file=DocumentsContract.buildDocumentUriUsingTree(folder,c.getString(0));LinearLayout card=col();card.setBackground(bg(CARD,13));card.setPadding(dp(13),dp(9),dp(13),dp(9));card.addView(heading(name,15));card.addView(text(pretty(c.getLong(3))+" • Oynatmak için dokun",12,MUTED));card.setOnClickListener(v->play(file,name));l.addView(card,new LinearLayout.LayoutParams(-1,-2));gap(l,8);count++;}}}catch(Exception e){l.addView(text("Klasör açılamadı. Yeniden seçmeyi dene.",15,MUTED));return;}if(count==0)l.addView(text("Bu klasörde video bulunamadı.",15,MUTED));}
    void play(Uri uri,String name){select("player");LinearLayout l=col();l.setPadding(dp(8),dp(8),dp(8),dp(8));l.setBackgroundColor(BG);Button back=button("‹ Videolara dön",false);l.addView(back,new LinearLayout.LayoutParams(-1,dp(42)));back.setOnClickListener(v->showLibrary());TextView h=heading(name,16);h.setPadding(dp(8),dp(8),dp(8),dp(8));l.addView(h);FrameLayout area=new FrameLayout(this);area.setBackgroundColor(Color.BLACK);l.addView(area,new LinearLayout.LayoutParams(-1,0,1));player=new VideoView(this);area.addView(player,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);player.setVideoURI(uri);player.setOnErrorListener((m,a,b)->{toast("Bu video biçimi cihazın oynatıcısında desteklenmiyor.");return true;});player.setOnPreparedListener(m->player.start());content.addView(l,new FrameLayout.LayoutParams(-1,-1));}
    void hideFullScreen(){if(fullScreen!=null){frame.removeView(fullScreen);fullScreen=null;updateFloating();root.setVisibility(View.VISIBLE);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);if(fullCallback!=null)fullCallback.onCustomViewHidden();fullCallback=null;}}
    void showSettings(){String[] options={"İndirme klasörü: "+folderName(),"Parça sayısı: "+parts,hasPin()?"PIN değiştir veya kaldır":"Uygulama PIN'i oluştur","Tarayıcı geçmişi ve oturum verilerini temizle"};new AlertDialog.Builder(this).setTitle("Ayarlar").setItems(options,(d,w)->{if(w==0)chooseFolder();else if(w==1)chooseParts();else if(w==2)pinSettings();else new AlertDialog.Builder(this).setTitle("Tarayıcı verileri silinsin mi?").setMessage("Web oturumların kapanabilir. İndirilen videolar silinmez.").setNegativeButton("İptal",null).setPositiveButton("Temizle",(a,b)->{siteMedia.clear();playlists.clear();for(BrowserTab t:tabs)t.network.clear();web.clearCache(true);web.clearHistory();CookieManager.getInstance().removeAllCookies(null);WebStorage.getInstance().deleteAllData();toast("Tarayıcı verileri temizlendi");}).show();}).setNegativeButton("Kapat",null).show();}
    void chooseParts(){int[] values={1,4,8,16};String[] labels={"1 — standart","4 — dengeli","8 — hızlı","16 — desteklenirse"};int index=2;for(int i=0;i<values.length;i++)if(parts==values[i])index=i;new AlertDialog.Builder(this).setTitle("Dosya başına bağlantı").setSingleChoiceItems(labels,index,(d,w)->{parts=values[w];prefs.edit().putInt("parts",parts).apply();d.dismiss();if(screen.equals("downloads"))showDownloads();}).setNegativeButton("Kapat",null).show();}
    boolean hasPin(){return prefs.contains("pinHash")&&prefs.contains("pinSalt");}
    EditText pinField(){EditText e=new EditText(this);e.setHint("4–8 rakam");e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);return e;}
    byte[] hash(String pin,byte[] salt)throws Exception{PBEKeySpec spec=new PBEKeySpec(pin.toCharArray(),salt,100000,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}}
    boolean valid(String pin){try{byte[] salt=Base64.decode(prefs.getString("pinSalt",""),Base64.NO_WRAP);byte[] expected=Base64.decode(prefs.getString("pinHash",""),Base64.NO_WRAP);return MessageDigest.isEqual(expected,hash(pin,salt));}catch(Exception e){return false;}}
    void savePin(String pin){try{byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);prefs.edit().putString("pinSalt",Base64.encodeToString(salt,Base64.NO_WRAP)).putString("pinHash",Base64.encodeToString(hash(pin,salt),Base64.NO_WRAP)).apply();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);toast("PIN kaydedildi");}catch(Exception e){toast("PIN kaydedilemedi.");}}
    void newPin(){LinearLayout fields=col();fields.setPadding(dp(20),0,dp(20),0);EditText first=pinField(),second=pinField();second.setHint("PIN tekrar");fields.addView(first);fields.addView(second);AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Yeni PIN").setMessage("PIN uygulamaya girişte sorulur. İndirilen dosyaları şifrelemez.").setView(fields).setNegativeButton("İptal",null).setPositiveButton("Kaydet",null).create();dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String s=first.getText().toString();if(!s.matches("[0-9]{4,8}")){first.setError("4–8 rakam gir");return;}if(!s.equals(second.getText().toString())){second.setError("PIN eşleşmiyor");return;}savePin(s);dlg.dismiss();}));dlg.show();}
    void pinSettings(){if(!hasPin()){newPin();return;}EditText e=pinField();AlertDialog d=new AlertDialog.Builder(this).setTitle("Mevcut PIN").setView(e).setNegativeButton("İptal",null).setPositiveButton("Devam",null).create();d.setOnShowListener(q->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(!valid(e.getText().toString())){e.setError("PIN yanlış");return;}d.dismiss();new AlertDialog.Builder(this).setTitle("PIN ayarları").setItems(new String[]{"PIN değiştir","PIN kaldır"},(a,b)->{if(b==0)newPin();else{prefs.edit().remove("pinSalt").remove("pinHash").apply();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);toast("PIN kaldırıldı");}}).show();}));d.show();}
    void showLock(){if(lockVisible||!hasPin())return;lockVisible=true;unlocked=false;getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);root.setVisibility(View.INVISIBLE);EditText e=pinField();AlertDialog d=new AlertDialog.Builder(this).setTitle("Ahmet bravser kilitli").setMessage("Devam etmek için PIN gir.").setView(e).setCancelable(false).setPositiveButton("Aç",null).setNegativeButton("Çık",(a,b)->finish()).create();d.setOnShowListener(q->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(!valid(e.getText().toString())){e.setError("PIN yanlış");return;}unlocked=true;lockVisible=false;updateFloating();root.setVisibility(View.VISIBLE);d.dismiss();}));d.show();}
    final Runnable tick=new Runnable(){public void run(){if(!isFinishing()&&!isDestroyed()){if(unlocked&&!stopped){if(screen.equals("browser")&&discovery==null)scan(web,false,0,0,fullScreen!=null,false);refreshJobs();}handler.postDelayed(this,1500);}}};
    @Override protected void onStart(){super.onStart();stopped=false;updateFloating();if(hasPin()&&!pickerOpen&&!unlocked)showLock();}
    @Override protected void onStop(){super.onStop();stopped=true;cancelHold();closeDiscovery();updateFloating();if(hasPin()&&!pickerOpen){unlocked=false;if(player!=null)player.pause();hideFullScreen();root.setVisibility(View.INVISIBLE);}}
    @Override public void onBackPressed(){if(fullScreen!=null){hideFullScreen();return;}if(screen.equals("home")){super.onBackPressed();return;}if(!screen.equals("browser")){showBrowser();return;}if(web!=null&&web.canGoBack())web.goBack();else home();}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW){for(BrowserTab t:tabs)if(t.view!=null&&t.view!=web){t.state=new Bundle();t.view.saveState(t.state);t.view.destroy();t.view=null;}}}
    @Override protected void onDestroy(){inspect.shutdownNow();handler.removeCallbacks(tick);if(player!=null)player.stopPlayback();cancelHold();persistTabs();for(BrowserTab t:tabs)if(t.view!=null){t.view.stopLoading();t.view.destroy();t.view=null;}super.onDestroy();}
}
