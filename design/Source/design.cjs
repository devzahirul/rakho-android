const fs=require("fs"),path=require("path"),lucide=require("lucide")
process.chdir(__dirname)
const icons=new Set()
const i=(name,n=22,stroke=1.85,fill=false)=>{
 const items=lucide[name]
 if(!items)throw Error('missing icon '+name)
 icons.add(name)
 return `<svg aria-hidden="true" viewBox="0 0 24 24" width="${n}" height="${n}" stroke="currentColor" stroke-width="${stroke}" fill="${fill?'currentColor':'none'}" stroke-linecap="round" stroke-linejoin="round">${items.map(([k,v])=>`<${k} ${Object.entries(v).map(([a,b])=>`${a}="${b}"`).join(' ')}/>`).join('')}</svg>`
}
const D=(c,t,s='',go='')=>`<div class="${c}" style="${s}"${go?` data-go="${go}"`:''}>${t}</div>`, a=(t,x,y,w='',s='',go='')=>D('a',t,`left:${x}px;top:${y}px;${w?`width:${w}px;`:''}${s}`,go),box=(y,t,x=22,s='',go='')=>a(t,x,y,412-x*2,s,go)
const gap=(n)=>`gap:${n}px;`, row=(t,g=9,s='',go='')=>D('row',t,gap(g)+s,go),mid=(t,g=8,s='',go='')=>D('mid',t,gap(g)+s,go), bt=(t,s='',go='')=>D('bt',t,s,go), col=(t,g=8,s='',go='')=>D('col',t,gap(g)+s,go),stack=(t,g=8,s='',go='')=>D('stack',t,gap(g)+s,go),tx=(t,size=14,weight=700,color='inherit',s='')=>D('',t,`font-size:${size}px;font-weight:${weight};color:${color};`+s),sub=(t)=>`<p>${t}</p>`, h=(t)=>`<h2>${t}</h2>`,h3=t=>`<h3>${t}</h3>`,title=t=>`<h1>${t}</h1>`,lil=t=>D('tiny',t),label=(t,c='var(--mut)')=>D('eyebrow',t,`color:${c}`),green=t=>`<span class="hi">${t}</span>`,dark='var(--ink)',fg='var(--fg)',lime='var(--hi)',vio='var(--vio)',mut='var(--mut)',peach='var(--peach)',surf='var(--surf)',raised='var(--raised)',blue='var(--blue)'
const rule=D('rule',''),chev=D('mut',i('ChevronRight',19)),toggle=(on=true)=>D('switch'+(on?'':' off'),'<i></i>'),btn=(t,go='',ic='',c='',s='')=>D('btn '+c,(ic?i(ic,c.includes('small')?17:20,2.25):'')+t,s,go),dot=(ico,go='',bg='',c=fg,n=22,sz=44)=>D('ic',i(ico,n),`color:${c};background:${bg||'transparent'};width:${sz}px;height:${sz}px`,go),tag=(t,ic='',bg=raised,c=fg,s='',go='')=>D('tag',(ic?i(ic,15,2.1):'')+t,`color:${c};background:${bg};`+s,go),shade=D('shade','')
const mark=(s=36,c=lime)=>`<svg viewBox="0 0 40 40" width="${s}" height="${s}"><path fill="${c}" d="M12 3h11.3c9.7 0 15.1 6 13.5 13.8-1.1 5.4-4.9 8.9-10.6 10l7.6 10.1H21.6l-9.1-13.3 12.6-7.4c1.2-.7 1.2-2.2 0-2.9l-8.6-5.1L9.7 37H.9L8.2 6.1C8.7 4 9.7 3 12 3Z"/></svg>`
const brand=row(mark(34)+D('brand','Rakho'),6),status=bt('<span>9:41</span>'+row(`<svg width="17" height="14" viewBox="0 0 17 14" fill="currentColor"><path d="M1 12.5 15 1v11.5z"/></svg>`+i('Wifi',16,2.7)+`<svg width="21" height="13" viewBox="0 0 22 13" fill="currentColor"><rect x=".8" y="1.3" width="18" height="10.4" rx="2.7" stroke="currentColor" stroke-width="1.3" fill="none"/><rect x="2.5" y="3" width="14" height="7" rx="1.5"/><path d="M20.3 4v5q3-2.5 0-5Z"/></svg>`,5)).replace('class="bt"','class="bt status"')
const bar=(t,b=2,extra='',back='ArrowLeft')=>D('appbar bt',dot(back,b)+h(t)+extra),nav=(active)=>D('bnav bt',[['House','Studio',2],['FolderClosed','Projects',21],['ArrowUpFromLine','Exports',20],['Settings2','Settings',24]].map(([ic,t,j])=>col(mid(i(ic,21,2),0,active===j?'background:#333b22;color:var(--hi)':'')+t,5,`color:${active===j?lime:mut}`,j)).join(''))
function pic(k,w,ht,r=12,t='',s='',go='',p=50,z=1){
 let size=Math.max(w,ht)*z*1.013,css=k===0?`background-position:50% ${p}%;`:`background-size:${size*3}px ${size*3}px;background-position:${(w-size)/2-size*((k-1)%3)}px ${(ht-size)*p/100-size*Math.floor((k-1)/3)}px;`
 return D('tile'+(k?'':' roof'),t,`width:${w}px;height:${ht}px;border-radius:${r}px;`+css+s,go)
}
const chip=(t,on=false,go='',ic='')=>tag(t,ic,on?fg:'#212227',on?dark:'#c6c7cf','height:36px;border-radius:30px;padding:0 16px;font-size:13px',go),timecode=t=>D('tag badge time',t,'position:absolute;bottom:7px;right:7px')
const selection=(arr,idx)=>D('select',arr.map((t,k)=>D('opt'+(idx===k?' on':''),t)).join('')),progress=(active,error=false,num=10)=>D('progress',Array.from({length:num},(_,j)=>`<i style="background:${j<active?lime:j===active&&error?peach:'#35373d'}"></i>`).join('')),slider=(pct,c=lime)=>D('slider',`<div style="width:${pct}%;background:${c}"></div><i style="left:${pct}%"></i>`)
const menu=(ic,t,d='',end=chev,go='',color=fg,s='')=>D('row menurow',(ic?D('',i(ic,22),`color:${color}`):'')+D('grow',tx(t,15,720)+(d?sub(d):''))+end,s,go),panel=(t,s='',go='')=>D('panel',t,s,go)
const tools=(arr,selected=-1)=>bt(arr.map(([ic,t,j],k)=>D('tool','<i style="'+(k===selected?'background:#353d23;color:var(--hi)':'')+'">'+i(ic,23)+'</i>'+t,k===selected?'color:var(--hi)':'',j)).join(''))
function wave(len=120,ht=27,color=vio){
 return `<svg viewBox="0 0 ${len*3} ${ht}" width="100%" height="${ht}" preserveAspectRatio="none">${Array.from({length:len},(_,x)=>{let h=Math.min(ht-1,2+Math.abs(Math.sin(x*.091)+.42*Math.cos(x*.75))*ht*.7*(.26+.74*Math.pow(Math.cos(x*72.354),2)));return `<rect x="${3*x}" width="1.8" y="${(ht-h)/2}" height="${h}" rx=".9" fill="${color}"/>`}).join('')}</svg>`
}
const cap=(size=20)=>D('cap','পুরান '+green('ঢাকার')+' আকাশে',`font-size:${size}px`),play=(sz=44)=>mid(i('Play',sz*.39,2,true),0,`width:${sz}px;height:${sz}px;border-radius:50%;background:#10111587;color:white;backdrop-filter:blur(9px);border:1px solid #ffffff38;margin:auto`)
const info=(t,ic='Info',c=mut)=>row(i(ic,16)+t,7,`font-size:12.5px;color:${c};font-weight:600`),movie='Dhaka Diaries',screenList=[]
function screen(name,body,desc){
 let no=screenList.length+1
 let html=`<section class="screen" aria-label="${name}" id="s${no}">${status}${body}<div class="gesture"></div></section>`
 screenList.push({name,html,desc,no,slug:String(no).padStart(2,'0')+'-'+name.toLowerCase().replace(/[^a-z0-9]+/g,'-')})
}


const projects=[['Sylhet in bloom',7,'01:15','Yesterday'],['Cha break',9,'00:28','Dec 8'],['By the sea',8,'00:52','Dec 6'],['Street bites',4,'00:21','Dec 2']]
const duration=[9,7,8,8,11,14,8,12,18,6]
screen('Welcome',
 a(pic(0,412,723,0,D('a','','inset:0;background:linear-gradient(180deg,#09111463,transparent 24%,transparent 54%,#101113 99%)')),0,0)+
 box(55,bt(brand+tag('English','Languages','#1011136b',fg,'height:35px;padding:0 13px;border-radius:24px',24)))+
 box(533,stack([D('','Make the cut.<br>'+green('Keep the work.'),'font-size:46px;line-height:1.06;letter-spacing:-2.6px;font-weight:800'),tx('If an export stops, pick up from the last saved section. Your original clips stay intact.',15,540,'#c2c3cc','line-height:1.54;letter-spacing:-.2px;max-width:340px')].join(''),18),25)+
 box(754,btn('Get started'+i('ArrowRight',21),2)+mid('No account needed',6,'margin-top:13px;color:var(--mut);font-size:13px'),24),'অ্যাকাউন্ট ছাড়াই কাজ শুরু করা যাবে। প্রথম স্ক্রিনেই জানানো হবে, এক্সপোর্ট থামলে কীভাবে ফিরবেন।')
const projectRow=([name,k,d,when],go=5)=>row(pic(k,72,63,13)+D('grow',h3(name)+D('tiny',d+'　·　'+when,'margin-top:5px;font-size:13px'))+dot('EllipsisVertical',21,'',mut,21,34),14,'',go)
screen('Studio',
 box(52,bt(brand+row(dot('Search',21,surf,fg,20,40)+pic(5,39,39,50,'','',24),12)))+
 box(122,bt(h('Continue editing')+D('hi row','All projects'+i('ChevronRight',16),'font-size:13px;gap:4px',21)))+
 box(165,pic(0,368,224,23,shade+ a(tag('Draft','PencilLine','#111214a8',fg,'backdrop-filter:blur(8px)'),16,15)+a(tx(movie,24,800,fg,'letter-spacing:-1.05px')+tx('00:40   ·   5 clips   ·   2 min ago',13,630,'#e4e4e7','white-space:pre'),18,151)+a(dot('ArrowUpRight',5,'#fafafa',dark,25,46),304,159),'',5,39))+
 box(407,btn('New project',3,'Plus')+mid(i('CircleCheck',15)+'Free 1080p export  ·  No watermark',6,'margin-top:11px;color:#bfc1c6;font-size:12.5px'))+
 box(529,bt(h('Recent drafts')+dot('ListFilter',21,'',mut,21,32)))+
 box(582,stack(projects.slice(0,2).map(p=>projectRow(p)).join(''),19))+nav(2),'পরের বার খুললেই সর্বশেষ ড্রাফট ও নতুন প্রজেক্ট একসঙ্গে পাওয়া যাবে। ফ্রি এক্সপোর্টের শর্ত শুরুতেই দেখা যাবে।')
const order=[1,2,0,6,3]
const chosen=(idx,sz=24)=>mid(idx>=0?idx+1:'',0,'font-size:13px;font-weight:850;width:'+sz+'px;height:'+sz+'px;background:'+(idx>=0?lime:'#17191e62')+';border:'+(idx>=0?'none':'1.7px solid white')+';border-radius:50%;color:var(--ink)')
const two=x=>('0'+x).slice(-2)
screen('Select media',
 bar('Select media',2,dot('Camera',3),'X')+
 box(108,bt(row(chip('Videos',true)+chip('Photos'),7)+row('Recents'+i('ChevronDown',17),6)))+
 box(167,D('',[0,2,1,4,5,3,6,9,7].map(k=>pic(k,129.3,150,7,a(chosen(order.indexOf(k)),96,8)+timecode('00:'+two(duration[k])),order.includes(k)?'box-shadow:inset 0 0 0 2.4px var(--hi)':'',4,39)).join(''),'display:grid;grid-template-columns:repeat(3,1fr);gap:5px'),7)+
 box(655,bt(h3('5 clips selected')+tx('00:40 total',14,640,mut)))+
 box(695,row(order.map((k,idx)=>pic(k,61,64,10,a(mid(i('X',12,2.7),0,'background:#090a0caa;width:19px;height:19px;border-radius:50%'),38,4))).join(''),10))+
 box(792,btn('Arrange clips'+i('ArrowRight',19,2.25),4)),'প্রতিটি ক্লিপে নম্বর দিয়ে নির্বাচনের ক্রম দেখানো হয়েছে। নিচে পুরো তালিকা ও মোট সময় থাকবে।')
const ratios=[['9:16',13,21],['1:1',19,19],['16:9',23,13],['4:5',16,20]]
const ratioPicks=()=>bt(ratios.map(([t,x,y],j)=>col(mid(D('','','width:'+x+'px;height:'+y+'px;border:1.8px solid;border-radius:3px'),0,'height:23px')+t,7,'width:84px;height:76px;border-radius:14px;font-size:13px;justify-content:center;background:'+(j===0?'#292f1f':'#232428')+';box-shadow:inset 0 0 0 1.3px '+(j===0?lime:'transparent')+';color:'+(j===0?lime:fg))).join(''))
screen('Arrange clips',bar('New project',3)+
 box(115,bt(title(movie)+dot('Pencil',4,raised,fg,17,37)))+
 box(180,stack(h3('Canvas size')+ratioPicks(),14))+
 box(324,bt(h3('Clip order')+lil('5 clips  ·  00:40')))+
 box(370,stack(order.map((k,j)=>row(tx(two(j+1),13,700,mut)+pic(k,66,54,10,'','','',40)+D('grow',tx(['Rickshaw ride','Rooftop','Golden hour','Old town','River crossing'][j],15)+lil('00:'+two(duration[k])+'  ·  '+(k===3?'4K':'1080p')))+D('mut',i('GripVertical',20)),15)).join(''),14))+
 box(726,info('Drag a handle to reorder clips.','GripVertical'))+
 box(792,btn('Start editing'+i('ArrowRight',20),5)),'এডিট শুরুর আগেই ফ্রেমের মাপ বেছে নেওয়া ও ক্লিপের ক্রম বদলানো যাবে।')



const editBar=box(43,bt(row(dot('ArrowLeft',2,'',fg,23,35)+stack(tx(movie,15,800)+row(i('CircleCheck',14)+'Saved locally',4,'font-size:11px;color:var(--mut);font-weight:600'),2,'',22),8)+row(dot('History',22,'',mut,21,35)+btn('Export'+i('ArrowUpRight',16,2.4),13,'','small'),9)),15)
function preview(y,ht,caption=true,body='',go=9,k=0){
 const w=ht*.5625
 return a(pic(k,w,ht,11,(caption?mid(cap(w*.092),0,'position:absolute;bottom:19%;left:0;width:100%'):'')+body,'',go),206-w/2,y)
}
const transport=y=>box(y,bt(row(D('time','00:18'+D('mut',' / 00:40','display:inline;font-size:12px'),'font-size:13px'))+row(i('Undo2',21)+D('',i('Redo2',21),'color:#73757f')+D('',i('Maximize',19),'margin-left:4px',11),18),'height:40px')+a(mid(i('Play',22,2,true),0,'height:40px'),163,0,42),22)
const playhead=(h=165)=>D('a',D('a','','left:-3px;top:-1px;width:8px;height:8px;border-radius:50%;background:white'),'width:2px;height:'+h+'px;background:white;left:205px;top:16px;box-shadow:0 1px 3px #0009;z-index:6;border-radius:3px')
const film=(k,len,w,h,round=7)=>row(Array.from({length:len},(_,idx)=>pic(k,w,h,0,'','','',34+(idx%4)*6,1+(idx%3)/20)).join(''),0,'border-radius:'+round+'px;overflow:hidden;width:max-content')
const handle=(side='left')=>D('a mid',D('','','width:2.5px;height:18px;border-radius:2px;background:#38441b'),'z-index:3;top:0;bottom:0;'+side+':0;width:12px;background:var(--hi)')
const trimBox=(width,height,body='')=>D('a',handle()+handle('right')+body,'left:0;top:0;width:'+width+'px;height:'+height+'px;box-shadow:inset 0 0 0 2.5px var(--hi);border-radius:8px;overflow:hidden')
function timeline(trim=false){
 const ruler=bt([12,14,16,18,20,22,24].map(t=>tx('00:'+t,10,650,'#a0a2ab')).join(''),'height:23px;background:radial-gradient(circle,#5c5e67 .95px,transparent 1.2px) 8px bottom/15.8px 6px repeat-x;align-items:start')
 const notes=(text,len)=>row(i('Captions',16)+text,6,'background:#47385f;color:#e1d4ff;font-family:Bangla;font-weight:600;font-size:12px;height:32px;width:'+len+'px;flex-shrink:0;padding:0 10px;border-radius:6px;white-space:nowrap')
 const clipThumbs=a(film(2,3,35,65),6,31)+a(film(0,7,39,65)+(trim?trimBox(273,65,a(tag('9.0s','','#1011139a'),18,6)):''),111,31,273,'',6)+a(film(6,2,35,65),386,31)
 return a(box(0,ruler,0)+clipThumbs+
 (trim?'':a(mid(i('Plus',17,2.4),0,'width:30px;height:30px;background:white;border-radius:8px;color:#17181a'),370,49,30,'',3))+
 a(row(notes('চলো ঘুরে দেখি',125)+notes('পুরান ঢাকার আকাশে',174)+notes('সন্ধ্যা নামে',142),4),-9,103,456,'',9)+
 a(row(i('Music2',15)+D('grow',wave(110,23,lime)),7,'height:36px;padding:0 10px;border-radius:7px;background:#30391f;color:'+lime),5,142,414,'',7)+playhead(168),0,trim?523:533,412)
}
const sideIcons=a(col(dot('Crop',11,surf,fg,19,40)+dot('Image',12,surf,fg,19,40)+dot('Volume2',7,surf,fg,19,40),12),354,315)
screen('Timeline',editBar+preview(107,365)+a(tag('9:16','',surf,fg,'height:28px',11),17,107)+sideIcons+transport(481)+timeline()+
 box(731,rule,16)+box(757,tools([['Scissors','Trim',6],['Music2','Audio',7],['Captions','Captions',9],['Blend','Looks',8],['Crop','Canvas',11],['Image','Cover',12]]),16),
 'ভিডিও, বাংলা ক্যাপশন ও অডিও আলাদা ট্র্যাকে। ক্লিপ ছুঁয়ে ট্রিম ও ওপরের Export থেকে এক্সপোর্টের সেটিংস খোলা যাবে।')
screen('Trim and split',editBar+preview(101,357)+transport(470)+timeline(true)+
 box(716,bt(row(i('X',19)+tx('Clip 3 of 5',14,760),11,'',5)+row(tx('9.0 s',14,750,lime)+dot('Check',5,lime,dark,20,34),14)))+
 box(771,tools([['Scissors','Split',5],['Gauge','Speed',6],['Volume2','Volume',7],['Copy','Duplicate',6],['Replace','Replace',3],['Trash2','Delete',6]],0),16),
 'দুই পাশের হ্যান্ডেল দিয়ে ক্লিপ ছোট করা যায়। কাটার আগে নির্বাচিত ক্লিপের সময় ও অডিওর অবস্থান দেখা যাবে।')
const dr=(t,y,body,go=5,back=5)=>D('drawer',bt(dot('X',back,'',mut,22,32)+h(t)+dot('Check',go,lime,dark,20,34),'height:39px')+body,'top:'+y+'px')
const tabrow=(list,active=0)=>bt(list.map((s,k)=>tx(s,14,720,k===active?lime:mut,'padding:0 5px 10px;border-bottom:2px solid '+(k===active?lime:'transparent'))).join(''),'border-bottom:1px solid var(--line)')
const ctl=(t,x,p,ic='',c=lime)=>stack(bt((ic?row(i(ic,18)+t):tx(t,14,700))+tx(x,14,750,c))+slider(p,c),12)
screen('Audio mixer',editBar+preview(104,316)+transport(432)+dr('Audio',490,
 stack(tabrow(['Music','Extract audio','Voiceover'])+
 row(pic(8,53,53,10,mid(play(30),0,'height:100%'))+D('grow',h3('Slow afternoon')+lil('Local file  ·  02:14'))+tag('Replace','RefreshCcw','#303136',fg,'height:32px'),13)+
 row(wave(105,29,vio),0,'background:#302b41;padding:8px 12px;border-radius:10px')+
 ctl('Music volume','32%',32,'AudioLines')+bt(row(i('Mic',19)+'Lower music during speech')+toggle()),21,'margin-top:17px')),
 'ভিডিও থেকে সাউন্ড নেওয়ার অপশন সামনে থাকবে। কথা বলার সময় ব্যাকগ্রাউন্ড মিউজিক কমানো যায়।')
const looks=['Original','Citrus','Dusk','Film','Mono'],filters=['none','saturate(1.35) contrast(1.12)','hue-rotate(-24deg) contrast(1.1)','sepia(.52) brightness(.96)','grayscale(1)']
screen('Color and looks',editBar+preview(102,350)+transport(464)+dr('Looks',522,
 stack(tabrow(['Filters','Adjust','My presets'])+
 bt(looks.map((t,k)=>col(D('',pic(0,62,76,9,'','filter:'+filters[k],8,40),k===1?'outline:2px solid var(--hi);outline-offset:3px;border-radius:10px':'')+tx(t,12,650,k===1?lime:fg),9)).join(''))+
 ctl('Intensity','65',65,'SlidersHorizontal')+bt(row(i('Layers',18)+'Apply to all 5 clips')+toggle(false)),24,'margin-top:18px')),
 'সব ক্লিপে একই রং বা একটিতে আলাদা ফিল্টার ব্যবহার করা যাবে।')
const swatches=(which=0)=>row([lime,'#fafafa',vio,'#ff9958','#71d9e8','#ffc857'].map((c,k)=>mid(k===which?i('Check',15,3):'',0,'width:26px;height:26px;border-radius:50%;background:'+c+';color:#121316;'+(k===which?'outline:1px solid white;outline-offset:3px':''))).join(''),13)
const lines=[['00:12','চলো ঘুরে দেখি'],['00:16','পুরান ঢাকার আকাশে'],['00:21','সন্ধ্যা নামে ধীরে ধীরে।']]
screen('Bangla captions',bar('Captions',5,btn('Done',5,'','small'))+preview(108,315)+transport(433)+
 box(498,bt(row(chip('বাংলা',true,9,'Languages')+chip('Edit style',false,10,'Palette'),9)+dot('Search',9,surf,fg,18,38)))+
 box(556,stack(lines.map(([ts,t],j)=>row(tx(ts,13,710,j===1?lime:mut,'font-variant-numeric:tabular-nums')+D('grow',tx(t,17,630,fg,'font-family:Bangla;line-height:1.6;margin-top:3px'))+D('mut',i(j===1?'Pencil':'Ellipsis',18)),17,'height:61px;border-radius:15px;background:'+(j===1?'#272d1f;box-shadow:inset 0 0 0 1.3px var(--hi)':surf)+';padding:0 16px',10)).join(''),9))+
 box(787,btn('Add caption',10,'Plus','secondary')),
 'সময়সহ বাংলা লাইন দেখা যাবে। কোনো লাইনে ট্যাপ করলে সেই অংশের প্রিভিউ, লেখা ও সময় ঠিক করা যাবে।')
const lettering=[['Clean','শব্দ','color:white'],['Pop','এক '+green('দিন'),'color:white'],['Block','শব্দ','background:white;color:black;padding:0 6px'],['Soft','শব্দ','color:#e7d7ff;text-shadow:0 0 8px #bb89ff']]
screen('Caption style',bar('Caption style',9,dot('RotateCcw',10,'',mut,20),'X')+
 preview(107,387,true,D('a',D('a','','inset:-4px auto auto -4px;width:7px;height:7px;border-radius:50%;background:white')+D('a','','inset:auto -6px -6px auto;width:11px;height:11px;border-radius:50%;background:white'),'bottom:17.8%;height:10%;left:7%;right:7%;border:1px solid white;border-radius:3px'),9)+
 dr('Text style',516,stack(
 bt(lettering.map(([n,t,s],k)=>col(mid(tx(t,21,800,fg,s),0,'width:83px;height:55px;background:#292b30;border-radius:13px;'+(k===1?'border:1.5px solid var(--hi)':''))+tx(n,12,680,k===1?lime:mut),6)).join(''))+
 bt(tx('Highlight',14,730)+swatches())+
 ctl('Text size','36 px',46,'Type')+
 bt(row(i('Captions',18)+'Apply to all captions')+toggle()),21,'margin-top:16px'),9,9),
 'একটি শব্দে রং দেওয়া, অক্ষরের মাপ বদলানো ও সব ক্যাপশনে একই স্টাইল দেওয়ার প্রিভিউ।')
const safeZone=D('a','','inset:12% 14% 20% 6%;border:1.5px dashed #ffffffd6;border-radius:3px;box-shadow:0 0 0 74px #08090935')+
 D('a',tag('Safe area','','#1414148a',fg,'height:23px;font-size:11px'),'top:14%;left:9%')+
 D('a',col(['Heart','MessageCircle','Send'].map(t=>i(t,17,2)).join(''),15),'right:3.5%;bottom:21%;opacity:.8')
screen('Canvas and safe area',bar('Canvas',5,btn('Done',5,'','small'))+preview(105,426,false,safeZone+mid(cap(18),0,'position:absolute;width:80%;bottom:24%;left:6%'),11)+
 box(557,bt(h3('Aspect ratio')+tx('Portrait',13,650,lime)))+box(600,ratioPicks())+
 box(702,selection(['Fit','Fill','Blur edges'],1))+
 box(775,menu('Scan','Show safe area','Keep text clear of social controls.',toggle())),
 'রিলের লাইক ও শেয়ার বাটনের জায়গা অনুমান করে গাইড দেখানো হয়েছে। পোস্টের আগে লেখা ঢেকে যাচ্ছে কি না বোঝা যাবে।')
const covertext=(scale=1)=>D('a',D('','DHAKA','font-size:'+40*scale+'px;line-height:1.04;letter-spacing:-2px;font-weight:800;color:white')+D('','Diaries','font-family:Georgia,serif;font-weight:400;font-style:italic;font-size:'+43*scale+'px;line-height:.95;color:var(--hi);letter-spacing:-2px'),'bottom:12%;left:0;width:100%;text-align:center;text-shadow:0 2px 15px #220b00a6')
screen('Choose cover',bar('Cover',5,btn('Save',5,'','small'))+
 preview(107,440,false,shade+covertext(),12)+
 box(575,bt(h3('Pick a frame')+tag('00:18','Clock3')))+
 box(623,bt([1,2,0,6,3].map((k,j)=>pic(k,68,85,9,'',j===2?'outline:2px solid var(--hi);outline-offset:2px':'',12,36)).join('')))+
 box(747,bt([['Type','Add text'],['ImagePlus','From gallery'],['GalleryHorizontal','Save frame']].map(([ic,t])=>col(dot(ic,12,raised,fg,22,49)+tx(t,13,690),9,'width:112px',12)).join(''))),
 'ভিডিওর ফ্রেম থেকে কভার তৈরি, নিজের ছবি বসানো বা একটি ফ্রেম আলাদা ছবি হিসেবে সেভ করার উপায়।')



const summary=(dims='5 clips  ·  00:40  ·  9:16',extra='',thumb=0)=>row(pic(thumb,65,76,12,'','','',37)+D('grow',h3(movie)+D('tiny',dims,'font-size:13px;margin-top:6px'))+extra,14)
const textLink=(s,go)=>mid(s,8,'height:48px;font-size:14px;font-weight:730;color:#c9cbd1',go)
screen('Export settings',
 bar('Export video',5,dot('Info',14,'',mut,20))+
 box(115,summary(undefined,tag('Free','','#2c341f',lime)))+
 box(226,stack(bt(h3('Resolution')+tx('Full HD',13,700,mut))+selection(['720p','1080p','4K'],1),13))+
 box(342,stack(h3('Frames per second')+selection(['24','25','30','60'],2),13))+
 box(453,stack(bt(h3('Quality')+tx('8 Mbps',13,700,lime))+slider(58)+bt(lil('Smaller file')+lil('More detail')),14))+
 box(558,menu('FileVideo','Format','',row(tx('MP4  ·  H.264',14,620,mut)+chev,8),13)+rule+menu('ShieldCheck','Export Rescue','Save progress every 4 seconds.',toggle(),14,lime,'margin-top:6px'))+
 box(737,bt(tx('About 41 MB',14,650,mut)+tx('৳0  ·  No watermark',14,750,lime)))+
 box(792,btn('Check before export',14,'ScanLine')),
 'ভিডিওর রেজল্যুশন ও ফাইলের আনুমানিক আকার বাছাই করুন। এখানে ৪ সেকেন্ড পরপর সম্পূর্ণ হওয়া অংশ যাচাই করে রাখার প্রস্তাব দেখানো হয়েছে।')
const checkitem=(ic,t,d)=>row(dot(ic,'','#292b30','#dddfe6',21,43)+D('grow',tx(t,15,770)+D('copy',d,'font-size:13px;margin-top:4px'))+D('hi',i('CircleCheck',21,2)),14,'min-height:80px')
const ruler=(from=0,to=40,what='')=>bt(tx('00:'+two(from),12,650,mut)+tx(what,12,700,lime)+tx('00:'+two(to),12,650,mut),'margin-top:9px')
screen('Export check',bar('Export check',13)+
 box(109,stack(row(i('CircleCheckBig',24,2.4)+label('4 checks passed',lime),10,'color:var(--hi)')+title('Ready to export')+
 sub('We tested short samples from the most demanding parts of your video.'),13))+
 box(269,checkitem('Files','Original clips','All 5 files are available.')+rule+checkitem('HardDrive','Phone storage','1.8 GB free  ·  About 128 MB needed')+rule+
 checkitem('Film','Sample renders','3 previews passed at 1080p.')+rule+
 checkitem('Receipt','Export cost','Free with no watermark.'))+
 box(632,panel(row(i('ShieldCheck',26,1.8)+D('grow',tx('Export Rescue is on',15,800,fg)+D('copy','If a later frame fails, you can resume from the last saved section.','margin-top:5px;font-size:13.5px')),14,'color:var(--hi);align-items:flex-start'),'background:#20251c;border:1px solid #343e27'))+
 box(792,btn('Export video  ·  ৳0',15,'Download')),
 'ফাইল, ফাঁকা জায়গা, নমুনা রেন্ডার ও খরচ আগে যাচাই হবে। কয়েক সেকেন্ডের পরীক্ষা পাস করলেও পুরো ভিডিওতে ত্রুটি হতে পারে।')
const ring=(percent,r=140)=>'<svg width="'+(r*2+24)+'" height="'+(r*2+24)+'" viewBox="0 0 '+(r*2+24)+' '+(r*2+24)+'">'+Array.from({length:80},(_,j)=>'<path transform="rotate('+(4.5*j)+' '+(r+12)+' '+(r+12)+')" d="M'+(r+12)+' 5v'+(j%10===0?18:12)+'" stroke="'+(j<percent*0.8?lime:'#3a3d43')+'" stroke-width="4" stroke-linecap="round"/>').join('')+'</svg>'
const progressHero=(pct,k)=>box(126,mid(ring(pct))+a(pic(k,228,228,170, D('a mid col',tx(pct+'%',54,800,fg,'letter-spacing:-2.7px;line-height:1.24')+tx(pct===60?'Exporting':'Resumed',14,760,fg),'inset:0;background:#08091168;backdrop-filter:blur(1.5px)'),'','',39),70,38))
const exportControl=(state)=>box(754,btn('Continue in background',20,'PanelsTopLeft','secondary')+textLink(state?'View saved video':'Pause export',state?19:16))
screen('Export progress',bar('Exporting',20,dot('Minimize2',20,'',mut,20),'ChevronDown')+
 progressHero(60,6)+
 box(465,col(title(movie)+tx('1080p  ·  30 fps  ·  MP4',14,620,mut),8))+
 box(584,stack(bt(tx('24 of 40 seconds saved',14,760)+tx('~12s left',14,700,lime))+progress(6)+info('You can leave this screen while Rakho exports.','ShieldCheck'),17))+
 box(757,btn('Continue in background',20,'PanelsTopLeft','secondary')+textLink('Pause export',20))+
 a(D('','', 'height:305px'),52,126,308,'cursor:pointer',16),
 '২৪ সেকেন্ড পর্যন্ত কাজ শেষ। প্রগ্রেসে ট্যাপ করলে এই ডেমোতে ৩৪ সেকেন্ডে হঠাৎ ব্যর্থ হওয়ার উদাহরণ দেখা যাবে।')
const segmentRow=(t='80% saved')=>stack(bt(tx(t,15,780,lime)+tx('32s / 40s',14,670,mut))+progress(8,true),12)
const segment=(n=3)=>pic(n,368,189,19,shade+a(tag('Clip 05','','#101113ab',fg,'backdrop-filter:blur(8px)'),13,13)+a(tag('00:34','TriangleAlert',peach,dark),275,13)+a(tx('River crossing',17,800),17,148),'',17,47)
screen('Export Rescue',
 bar('Export Rescue',20,dot('CircleHelp',14,'',mut,20),'ChevronDown')+
 box(110,stack(title('Paused at '+D('peach','00:34','display:inline'))+sub('Your phone couldn’t process a frame in clip 5. The first 32 seconds are saved.'),11))+
 box(236,segment())+
 box(454,segmentRow())+
 box(547,panel(row(dot('WandSparkles',17,'#38402a',lime,21,39)+D('grow',tx('Fix just this clip',16,800)+D('copy','Try a 1080p copy for the last 8 seconds. Your 4K original stays untouched.','margin-top:6px;font-size:14px')),14,'align-items:start'),'padding:19px 17px',17))+
 box(709,mid(i('ShieldCheck',16)+'Your edit is saved on this phone.',7,'font-size:13px;color:#b5b7bf'))+
 box(756,btn('Preview fix',17,'Play')+textLink('Open in timeline',5)),
 '৩৪ সেকেন্ডে রেন্ডার আটকে গেছে। ৩২ সেকেন্ডের কাজ যাচাই করে রাখা আছে। শুধু শেষ ক্লিপের একটি কপি তৈরি করে দেখা যাবে।')



const compare=pic(3,368,319,20,
 a(D('','', 'height:319px;background:#12213610;border-right:2px solid #fff'),0,0,185)+
 a(tag('Original','','#131419ad'),13,14)+a(tag('Preview','','#131419ad'),273,14)+
 a(mid(i('ChevronsLeftRight',21,2.5),0,'width:42px;height:42px;border-radius:22px;background:white;color:#111214;box-shadow:0 2px 10px #23110047'),163,140)+
 a(tag('00:34','Play','#17181ab8'),13,276),'',17,56)
screen('Preview fix',bar('Preview fix',16)+box(112,compare)+
 box(459,stack(bt(h('River crossing')+tag('Clip 05','','#28292e',fg))+
 bt(sub('00:32 – 00:40')+tx('8 seconds',13,670,mut)),5))+
 box(550,stack(bt(tx('Original clip',14,620,mut)+tx('4K  ·  HEVC',15,750))+rule+bt(tx('Copy for export',14,620,mut)+tx('1080p  ·  H.264',15,750,lime)),14))+
 box(662,info('Only this export will use the copy. You can keep editing with your original 4K clip.','ShieldCheck'))+
 box(757,btn('Use copy & resume',18,'Play')+textLink('Keep original',16)),
 'শুধু এক্সপোর্টের জন্য 4K ক্লিপের একটি 1080p কপি প্রস্তাব করা হয়েছে। মূল ফুটেজ ও টাইমলাইন বদলাবে না। এখানে একই ফ্রেম দিয়ে তুলনার ডিজাইন দেখানো হয়েছে।')
screen('Resume export',bar('Export Rescue',20,dot('Minimize2',20,'',mut,20),'ChevronDown')+
 progressHero(90,3)+
 box(464,col(title('Back on track')+tx('Finishing the last clip  ·  ~3s left',14,620,mut),9))+
 box(578,stack(bt(tx('36 of 40 seconds saved',14,760)+tx('90%',14,750,lime))+progress(9)+info('The first 32 seconds were reused.','CircleCheck',lime),16))+
 box(749,btn('Continue in background',20,'PanelsTopLeft','secondary')+textLink('View result',19))+
 a(D('','','height:305px'),52,126,308,'cursor:pointer',19),
 'আগের ৩২ সেকেন্ড আবার রেন্ডার করার দরকার হয়নি। শেষের ৮ সেকেন্ডের মধ্যে ৪ সেকেন্ড শেষ হয়েছে। প্রগ্রেসে ট্যাপ করে ফল দেখুন।')
const savedHero=pic(0,197,350,18,shade+covertext(.76)+mid(play(47),0,'height:100%')+timecode('00:40'),'box-shadow:0 16px 48px #0004',19)
screen('Saved to gallery',bar('',2,btn('Done',2,'','small'),'X')+
 box(97,col(row(i('CircleCheck',19,2.5)+label('Export complete',lime),8,'color:var(--hi)')+title('Saved to gallery'),9))+
 box(195,mid(savedHero))+
 box(571,col(tx('Dhaka Diaries.mp4',18,770)+tx('1080p  ·  30 fps  ·  40.8 MB',14,630,mut),6))+
 box(669,mid(i('ShieldCheck',18)+'Export Rescue reused 32 seconds.',7,'color:var(--hi);font-size:13.5px'))+
 box(748,btn('Share video',19,'Share2')+textLink('Back to editor',5)),
 'সম্পূর্ণ ভিডিওর নাম, রেজল্যুশন ও আকার এখানে দেখা যাবে। শেয়ার বোতামটি সত্যিকারের ভিডিও পাঠায় না।')
const historyItem=(k,t,detail,j=19)=>row(pic(k,73,66,12,'','','',39)+D('grow',tx(t,15,770)+D('tiny',detail,'margin-top:6px;font-size:12.5px'))+dot('Share2',19,raised,fg,18,39),15,'',j)
screen('Exports',box(60,bt(title('Exports')+dot('ListFilter',20,surf,fg,19,39)))+
 box(133,row(chip('All',true)+chip('In progress')+chip('Completed'),9))+
 box(205,bt(h3('Needs attention')+tag('1','','#392d24',peach)))+
 box(253,panel(stack(row(pic(3,67,67,13)+D('grow',h3(movie)+tx('Clip 5 paused at 00:34',13,680,peach,'margin-top:4px'))+i('ChevronRight',18),13)+
 progress(8,true)+bt(tx('80% saved',13,750,mut)+btn('Review fix',16,'WandSparkles','small')),18),'',16))+
 box(505,h('Completed'))+
 box(562,stack(historyItem(7,'Sylhet in bloom','1080p  ·  01:15  ·  Yesterday')+historyItem(9,'Cha break','1080p  ·  00:28  ·  Dec 8'),20))+nav(20),
 'এক্সপোর্ট থেমে থাকা অবস্থায় এই তালিকা থেকে সমাধানে ফেরা যায়। নিচে আগের সফল এক্সপোর্টগুলো থাকে।')



screen('Projects',box(60,bt(title('Projects')+dot('Plus',3,lime,dark,23,42)))+
 box(132,row(D('mut',i('Search',20))+tx('Search your projects',14,590,mut),12,'height:50px;background:#202125;border-radius:15px;padding:0 15px'))+
 box(211,bt(row(chip('Drafts',true)+chip('Archived'),7)+row('Recent'+i('ArrowDownWideNarrow',17),7,'font-size:13px;color:#c6c8cd'))) +
 box(282,stack([[movie,0,'00:40','2 min ago'],...projects].map((p,k)=>row(pic(p[1],78,69,12,timecode(p[2]),'',5,40)+D('grow',h3(p[0])+D('tiny',k===3?row(i('TriangleAlert',14)+'1 missing clip',5,'color:var(--peach);margin-top:5px'):p[3]+'  ·  '+[5,12,4,6,3][k]+' clips','margin-top:5px;font-size:13px'))+dot('EllipsisVertical',k===3?23:22,'',mut,21,32),15,'',k===3?23:5)).join(''),22))+
 nav(21),'সর্বশেষ ড্রাফটের পাশাপাশি কোন প্রজেক্টে ক্লিপ নেই সেটিও এখানে চোখে পড়বে। By the sea খুলে ফাইল আবার যুক্ত করার উদাহরণ দেখুন।')
const versions=[['Captions adjusted','9:41 AM',0],['Added music','9:34 AM',2],['Trimmed rooftop clip','9:20 AM',0],['Imported 5 clips','9:06 AM',1]]
screen('Version history',bar('Version history',5)+
 box(114,summary('5 clips  ·  00:40',tag('Local','HardDrive')))+
 box(233,bt(h('Today')+tx('4 versions',13,680,mut)))+
 a(D('','','background:#363940;height:311px'),35,318,2)+
 box(285,stack(versions.map(([t,dt,k],j)=>row(mid(D('','','height:10px;width:10px;border-radius:50%;background:'+(j===0?lime:j===1?lime:'var(--mut)')),0,'width:28px;height:28px;background:var(--ink);border-radius:50%;color:var(--mut)')+
 row(pic(k,52,54,10,'','','',40)+D('grow',tx(t,14,760)+D('tiny',dt,'margin-top:4px'))+(j===0?tag('Current','','#313822',lime,'font-size:11px'):j===1?D('hi',i('CircleCheck',18)):chev),12,'background:'+(j===1?'#272f1f;box-shadow:inset 0 0 0 1.2px var(--hi)':surf)+';padding:12px;border-radius:16px;flex:1'),9,'position:relative')).join(''),21))+
 box(712,info('Restore as a new draft to keep both versions.','Copy'))+
 box(792,btn('Restore a copy',21,'History')),
 'আগের এডিট ফেরানোর সময় নতুন ড্রাফট তৈরি হবে। সোর্স ফাইল আলাদা করে রাখতে হবে।')
screen('Relink media',bar('Relink media',21)+
 box(112,stack(title('Find the missing clip')+sub('One file in “By the sea” moved or was deleted. Choose the original to restore your edits.'),12))+
 box(242,pic(8,368,222,20,shade+a(tag('Last preview','Image','#131417a8',fg),15,15)+a(tx('Cox’s Bazar  ·  00:12',16,790,fg),17,179)))+
 box(496,label('Original file'))+
 box(527,row(dot('FileVideo',23,surf,fg,24,49)+stack(tx('VID_1206_1621.mp4',15,760)+lil('1080p  ·  30 fps  ·  12.0 seconds'),4),14))+
 box(621,panel(row(i('Link2',24)+D('grow',tx('Your cuts are still here',15,790,fg)+D('copy','Rakho will check the replacement’s length and resolution before linking it.','margin-top:5px;font-size:13px')),14,'align-items:flex-start;color:var(--hi)')))+
 box(757,btn('Choose original file',3,'FolderOpen')+textLink('Back to projects',21)),
 'আগের প্রিভিউ, ফাইলের নাম, দৈর্ঘ্য ও রেজল্যুশন দেখে মূল ফাইলটি আবার বাছাই করা যাবে। মুছে ফেলা ফাইল নিজে থেকে ফিরবে না।')
const val=(t)=>row(tx(t,13,650,mut)+chev,5)
screen('Settings',box(60,title('Settings'))+
 box(129,label('Editor'))+
 box(158,panel(menu('Languages','App language','',val('English'),1)+rule+menu('Captions','Caption language','',val('বাংলা'),9)+rule+menu('MonitorPlay','Preview quality','',val('Auto'),8),'padding:4px 16px'))+
 box(396,label('Export & storage'))+
 box(424,panel(menu('ShieldCheck','Export Rescue','On supported projects',toggle(),14,lime,'min-height:76px')+rule+menu('FileVideo','Default export','',val('1080p'),13)+rule+menu('History','Keep edit history','',val('7 days'),22)+rule+menu('HardDrive','Temporary files','',val('182 MB'),20),'padding:4px 16px'))+
 box(731,mid(i('LockKeyhole',15)+'Drafts stay on this device.',7,'color:var(--mut);font-size:13px'))+
 nav(24),'এডিটের ভাষা, প্রিভিউর মান, এক্সপোর্ট সেটিংস ও পুরোনো ভার্সন কতদিন রাখা হবে, এক জায়গা থেকে দেখা যাবে।')
const groups=['Start a project','Edit the timeline','Style the story','Export & recover','Finish & share','Manage projects']
const css=fs.readFileSync('studio.css','utf8')
const vcss=`.desk{height:100dvh;display:flex;align-items:center;justify-content:center;gap:7vw;background:#e9e9e6;color:#101113;padding:16px}
aside{width:344px;padding:10px 0}aside h1{font-size:37px;letter-spacing:-1.8px}
aside p{color:#484a4c;font:500 16px/1.65 Bangla;min-height:88px;margin:18px 0}
.phone{position:relative;overflow:hidden;background:#101113;box-shadow:0 0 0 5px #242528,0 28px 58px #0002;border-radius:38px;color:var(--fg)}
.phone .screen{transform-origin:top left}
.desk button,.desk select{background:#fff;color:#18191b;font:700 14px Manrope;border-radius:13px;border:0;padding:13px 15px;cursor:pointer;display:flex;justify-content:center;align-items:center}
.desk select{width:100%;margin:0 0 12px}
.desk .prev,.desk .next{width:48px;height:48px}.desk .next{background:#101113;color:#fff}
.desk .jump{flex:1;background:var(--hi);height:48px}
.desk .kicker{font-size:11px;font-weight:800;letter-spacing:1.4px;text-transform:uppercase}
aside .brand{margin-bottom:48px}
.desk [data-go]:focus-visible{outline:2px solid var(--hi)}
.desk [data-go]:active{opacity:.72}
.desk .tracker{height:3px;border-radius:4px;background:#cecfcc;margin:26px 0 14px}.measure{height:100%;background:#121415}
@media(max-width:780px){.desk{flex-direction:column;gap:15px;padding:4px}.desk .wide{display:none}aside{width:min(94vw,412px);padding:0}.phone{border-radius:23px}.desk .jump{display:none}.actions{display:flex;flex-direction:row;gap:6px;height:43px}.desk .next,.desk .prev{width:40px;height:40px}.desk select{min-width:0;font-size:12px;padding:8px;margin:0;height:40px}}
`
function viewer(){
 const pane=document.querySelector('.phone'),aside=document.querySelector('aside'),select=document.querySelector('select'),list=[...document.querySelectorAll('section')]
 let idx=0,timer
 const compare=list[16].querySelector('.tile')
 compare.style.touchAction='none'
 compare.style.cursor='ew-resize'
 compare.setAttribute('aria-label','Slide to compare frames')
 function shift(e){
  const rect=compare.getBoundingClientRect()
  const pt=Math.min(330,Math.max(38,(e.clientX-rect.left)*368/rect.width))
  compare.children[0].style.width=pt+'px'
  compare.children[3].style.left=(pt-22)+'px'
 }
 compare.onpointerdown=e=>{compare.setPointerCapture(e.pointerId);shift(e)}
 compare.onpointermove=e=>{if(compare.hasPointerCapture(e.pointerId))shift(e)}
 compare.onclick=e=>e.stopPropagation()
 const message=document.createElement('div')
 message.style.cssText='position:absolute;z-index:30;left:24px;right:24px;bottom:161px;background:#f4f5f6;color:#121316;padding:16px;font:600 15px/1.55 Bangla;border-radius:17px;box-shadow:0 10px 42px #0009;text-align:center'
 message.textContent='এখানে Android-এর শেয়ার মেনু খুলবে। এই ডেমো থেকে কোনো ফাইল পাঠানো হয়নি।'
 message.hidden=true
 list[18].append(message)
 function render(n){
  clearTimeout(timer)
  message.hidden=true
  idx=(n+list.length)%list.length
  list.forEach((el,k)=>el.style.display=k===idx?'block':'none')
  select.value=idx
  aside.querySelector('h1').textContent=select.options[idx].textContent.slice(5)
  aside.querySelector('p').textContent=list[idx].getAttribute("data-desc")
  aside.querySelector('.num').textContent=(idx+1).toString().padStart(2,'0')+'  /  '+list.length
  aside.querySelector('.group').textContent=select.options[idx].parentNode.label
  aside.querySelector('.measure').style.width=(idx+1)/list.length*100+'%'
  history.replaceState(null,'','#'+(idx+1))
  resize()
 }
 function resize(){
  const scale=Math.min(1,(innerHeight-(innerWidth<=780?86:54))/892,(innerWidth<781?innerWidth-25:innerWidth-455)/412)
  pane.style.width=412*scale+'px'
  pane.style.height=892*scale+'px'
  list[idx].style.transform='scale('+scale+')'
 }
 select.onchange=()=>render(+select.value)
 aside.querySelector('.next').onclick=()=>render(idx+1)
 aside.querySelector('.prev').onclick=()=>render(idx-1)
 aside.querySelector('.jump').onclick=()=>render(15)
 document.addEventListener('click',e=>{
  let el=e.target.closest('[data-go]')
  if(!el)return
  let target=+el.dataset.go
  if(idx===18&&target===19&&el.textContent.includes('Share video')){
   message.hidden=false
   clearTimeout(timer)
   timer=setTimeout(()=>message.hidden=true,3100)
   return
  }
  if(idx===17&&target===20)target=19
  render(target-1)
  if(target===15||target===18)timer=setTimeout(()=>render(target),3600)
 })
 document.querySelectorAll('[data-go]').forEach(el=>{el.setAttribute('role','button');el.tabIndex=0})
 document.onkeydown=e=>{if(e.target.tagName==='SELECT')return;if(e.key==='ArrowRight')render(idx+1);if(e.key==='ArrowLeft')render(idx-1);if(e.key==='Enter'&&e.target.hasAttribute('data-go'))e.target.click()}
 onresize=resize
 render(Math.min(list.length,Number(location.hash.slice(1))||2)-1)
}
const meta=`<!doctype html><html lang="en"><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Rakho · Android video editor</title>`
const vhtml=`${meta}<style>${css.replace(/url\(art\/([^)]+)\)/g,(match,file)=>'url(data:'+(file.endsWith('png')?'image/png':'font/ttf')+';base64,'+fs.readFileSync('art/'+file).toString('base64')+')')}${vcss}</style><body><div class="desk"><main class="phone">${screenList.map(({html,desc})=>html.replace('<section',`<section data-desc="${desc}"`)).join('')}</main><aside><div class="wide">${row(mark(30,dark)+'Rakho',7,'','').replace('class="row"','class="row brand"')}${bt(D('kicker group','')+D('kicker num',''),'margin-bottom:12px')}<h1></h1><p lang="bn"></p>${D('tracker',D('measure',''))}</div><div class="actions"><select aria-label="Select screen">${groups.map((t,k)=>`<optgroup label="${t}">${screenList.slice(4*k,4*k+4).map(({no,name})=>`<option value="${no-1}">${two(no)} · ${name}</option>`).join('')}</optgroup>`).join('')}</select>${row('<button aria-label="Previous" class="prev">'+i('ArrowLeft',19)+'</button><button aria-label="Next" class="next">'+i('ArrowRight',19)+'</button><button class="jump">Try Export Rescue</button>',6)}</div><div class="wide" style="margin-top:23px;font:500 13px/1.6 Bangla;color:#5a5d63">এটি ডিজাইনের ডেমো। মূল বাটনে ট্যাপ করে বা তীরচিহ্ন দিয়ে স্ক্রিন দেখুন। এখানে ভিডিও এডিট বা এক্সপোর্ট হবে না।</div></aside></div><script>(${viewer.toString()})()</script></body></html>`
fs.writeFileSync('../Rakho.html',vhtml)
module.exports={screenList,groups,meta,css,mark,i}

