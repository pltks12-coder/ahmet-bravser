package com.ahmet.bravser;

/** Reads only ordinary HTML media elements and their declared source choices. */
final class MediaProbe {
    static String script(double ratioX,double ratioY,boolean hit,boolean full){
        return "(function(){const HIT="+hit+",FULL="+full+",RX="+ratioX+",RY="+ratioY+";"+CORE+"})()";
    }
    private static final String CORE="""
      const results=[];
      function quality(s){
        if(!s)return '';
        let m=String(s).match(/(?:^|[^0-9])(2160|1440|1080|960|720|540|480|360|240|144)(?:p|[^0-9]|$)/i);
        return m ? m[1]+'p' : '';
      }
      function label(s){return quality(s.getAttribute('data-quality'))||quality(s.getAttribute('quality'))||quality(s.getAttribute('label'))||quality(s.getAttribute('res'))||quality(s.getAttribute('height'))||quality(s.getAttribute('data-height'))||quality(s.getAttribute('title'))||quality(s.getAttribute('data-res'));}
      function valid(s){return /^https?:\\/\\//i.test(s||'');}
      function visit(doc, x,y,path, depth){
        if(!doc||depth>3||results.length>=150)return;
        const win=doc.defaultView;
        let visibleTarget=null;
        if(HIT&&!FULL&&x!==null){try{visibleTarget=doc.elementFromPoint(x,y);}catch(e){}}
        const vs=Array.from(doc.querySelectorAll('video'));
        vs.forEach((v,index)=>{
          if(results.length>=150||v.mediaKeys)return;
          const rect=v.getBoundingClientRect();
          let selected=false;
          if(FULL) selected=Boolean(doc.fullscreenElement&&(doc.fullscreenElement===v||doc.fullscreenElement.contains(v)))||(!v.paused&&v.readyState>0);
          else if(HIT&&x!==null)selected=rect.width>0&&rect.height>0&&x>=rect.left&&x<=rect.right&&y>=rect.top&&y<=rect.bottom;
          const choices=[];
          function add(url,q){if(!valid(url))return;let old=choices.find(i=>i.url===url);if(old){if(!old.q&&q)old.q=q;return;}choices.push({url:url,q:q||''});}
          for(const s of v.querySelectorAll('source')){let type=(s.type||'').toLowerCase();if(type.includes('mpegurl')||type.includes('dash'))continue;add(s.src,label(s));}
          add(v.src,label(v));
          add(v.currentSrc, v.videoHeight>0?quality(v.videoHeight):label(v));
          if(choices.length||selected)results.push({id:path+'v'+index,title:(v.getAttribute('title')||v.getAttribute('aria-label')||doc.title||'Video').slice(0,150),selected,choices:choices.slice(0,20)});
        });
        Array.from(doc.querySelectorAll('iframe')).slice(0,40).forEach((f,i)=>{
          try{const child=f.contentDocument;if(!child)return;const r=f.getBoundingClientRect();let cx=null,cy=null;
            if(x!==null&&x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom){cx=x-r.left;cy=y-r.top;}
            visit(child,cx,cy,path+'f'+i+'/',depth+1);
          }catch(e){}
        });
      }
      visit(document,HIT?RX*window.innerWidth:null,HIT?RY*window.innerHeight:null,'',0);
      return results;
    """;
}
