package com.ahmet.bravser;

/** Reads only ordinary HTML media elements and their declared source choices. */
final class MediaProbe {
    static String script(double ratioX,double ratioY,boolean hit,boolean full){
        return "(function(){const HIT="+hit+",FULL="+full+",RX="+ratioX+",RY="+ratioY+";"+CORE+"})()";
    }
    private static final String CORE="""
const out=[],seen=new Set();
function absolute(raw,doc){
  if(typeof raw!=="string"||!raw.trim()||raw.trim().startsWith("#"))return "";
  try{let u=new URL(raw,doc.baseURI);if(/^https?:$/.test(u.protocol)&&!u.username&&!u.password&&!/\\.mpd$/i.test(u.pathname))return u.href;}catch(e){}
  return '';
}
function looks(u){return /\\.(mp4|webm|mov|m4v|mkv|mpeg|mpg|3gp|avi|m3u8)([?#]|$)/i.test(u||'');}
function q(el,u){
  for(const a of ['data-quality','label','res','quality','data-height','data-res','title']){
    let m=(el.getAttribute(a)||'').match(/\\b([1-9]\\d{2,3})p?\\b/i);if(m)return m[1]+'p';
  }
  let m=(u||'').split('?')[0].match(/(?:^|\\D)(\\d{3,4})p(?:\\D|$)/i);return m?m[1]+'p':'';
}
function visit(doc,root,x,y,depth){
  if(depth>4||out.length>=120)return;
  function push(el,arr,hit,title){
    let opts=[];
    for(let a of arr){
      const url=absolute(a[0],doc);if(!url||url.length>8192)continue;
      let old=opts.find(v=>v.url===url);
      if(old){if(!old.q)old.q=a[1];continue;}
      if(!hit&&seen.has(url))continue;
      seen.add(url);opts.push({url,q:a[1]||''});
    }
    if((hit||opts.length)&&out.length<120)out.push({id:String(out.length),title:(title||el.getAttribute('title')||el.getAttribute('aria-label')||doc.title||'Video').slice(0,95),selected:hit,choices:opts.slice(0,24)});
  }
  for(let v of root.querySelectorAll('video')){
    if(v.mediaKeys)continue;
    let r=v.getBoundingClientRect(),hit=HIT&&(FULL?(!v.paused||doc.fullscreenElement===v):x!=null&&r.width>0&&r.height>0&&x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom);
    let list=[[v.currentSrc,v.videoHeight?v.videoHeight+'p':q(v,v.currentSrc)],[v.src,q(v,v.src)]];
    for(let s of [v,...v.querySelectorAll('source')]){
      for(let key of ['src','data-src','data-video-src','data-lazy-src','data-hls']){
        let val=s.getAttribute(key);if(val)list.push([val,q(s,val)]);
      }
    }
    push(v,list,hit);
  }
  for(let el of root.querySelectorAll('a[href],meta[property^="og:video"],meta[name="twitter:player:stream"],[data-video-url],link[as="video"]')){
    const val=el.href||el.content||el.getAttribute('data-video-url');
    if(looks(val)||el.getAttribute('as')==='video'||el.getAttribute('name')==='twitter:player:stream'||(el.type||'').startsWith('video/'))push(el,[[val,q(el,val)]],false,(el.textContent||'').trim().slice(0,75));
  }
  for(let el of root.querySelectorAll('script[type="application/ld+json"]')){
    try{if(el.textContent.length>300000)continue;
      function parse(obj,d){if(!obj||d>6)return;if(Array.isArray(obj))obj.forEach(a=>parse(a,d+1));else if(typeof obj==='object'){if(obj['@type']==='VideoObject'&&typeof obj.contentUrl==='string')push(el,[[obj.contentUrl,'']],false,String(obj.name||''));for(let k of ['@graph','video','mainEntity','itemListElement','item'])parse(obj[k],d+1);}}
      parse(JSON.parse(el.textContent),0);
    }catch(e){}
  }
  for(let f of root.querySelectorAll('iframe')){try{let d=f.contentDocument,r=f.getBoundingClientRect();if(d)visit(d,d,x==null?null:x-r.left,y==null?null:y-r.top,depth+1);}catch(e){}}
  for(let el of Array.from(root.querySelectorAll('*')).slice(0,1800))if(el.shadowRoot)visit(doc,el.shadowRoot,x,y,depth+1);
}
let vv=window.visualViewport;
visit(document,document,HIT?RX*(vv?vv.width:innerWidth)+(vv?vv.offsetLeft:0):null,HIT?RY*(vv?vv.height:innerHeight)+(vv?vv.offsetTop:0):null,0);
return out;
""";
}
