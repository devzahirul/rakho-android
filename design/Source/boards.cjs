const sharp=require("sharp"),fs=require("fs"),path=require("path")
module.exports=async (browser,{screenList,groups,meta,css,mark,i,root})=>{
 const fmt=k=>String(k).padStart(2,'0')
 function makeDevice(s,sc=1,title,hero=false,grid=false){
 const scale=sc*(hero&&s.no===5?1.055:1)
 let w=428*scale,h=908*scale
 return `<div class="unit" style="width:${w}px">
 <div style="width:${w}px;height:${h}px;position:relative">
 <div class="frame" style="transform:scale(${scale})">
 <div class="sw"></div><div class="sw pow"></div><div class="lens"></div>
 <div class="shell">${s.html}</div></div></div>
 <div class="legend" style="font-size:${grid?17:hero?22:21}px;margin-top:${grid?24:hero?37:34}px"><span>${fmt(s.no)}</span>${title||s.name}</div></div>`
 }
 function boardContent(items,w,h,mode=0,j=0){
 const hero=mode===1,grid=mode===2,demo=mode===3
 const left=hero?86:grid?73:85
 const motif=`<div class="emblem">${mark(39)}</div>Rakho`
 const headline=hero?'Android video editor':grid?'All 24 screens':demo?'Export Rescue':groups[j]
 const side=hero?'Video editing for Android':grid?'Android video editor':demo?'Dhaka Diaries   /   00:40':`Android   /   ${fmt(j+1)} of 06`
 const captions=hero?['স্টুডিও','ভিডিও এডিটর','এক্সপোর্ট রেসকিউ']:demo?['এক্সপোর্টের আগে পরীক্ষা','সমস্যার ক্লিপ শনাক্ত','কপির প্রিভিউ','শেষ সেভ থেকে রেন্ডার']:[]
 const sheet=items.map((page,k)=>makeDevice(page,hero?.955:grid?.65:.93,captions[k],hero,grid)).join('')
 const header=`<div class="head">
 <div class="brandHead">${motif}</div>
 <div class="divider"></div>
 <div class="pageName">${headline}</div>
 <div class="idx">${hero?'২৪টি স্ক্রিন  ·  অ্যান্ড্রয়েড অ্যাপ ডিজাইন':side}</div></div>`
 return `${meta}<base href="${root}"><style>${css}
 body{background:#e5e7e4;color:#121416;width:${w}px;height:${h}px;overflow:hidden}
 .board{position:relative;width:${w}px;height:${h}px;background:${hero?'radial-gradient(ellipse at 48% 38%,#fbfbf7 0%,#edeee9 52%,#dedfdd 100%)':'linear-gradient(125deg,#f1f1ec,#e5e7e4)'};padding:0 ${left}px}
 .head,.brandHead,.emblem,.legend,.strip{display:flex;align-items:center}
 .head{height:${hero?149:grid?157:156}px;gap:28px}
 .brandHead{font-size:44px;letter-spacing:-2.8px;font-weight:800;gap:13px}
 .emblem{background:#111315;width:58px;height:58px;justify-content:center;border-radius:17px;padding-left:2px}
 .pageName{font-size:29px;letter-spacing:-1.2px;font-weight:700}
 .idx{margin-left:auto;color:#555a5e;font-size:20px;white-space:pre;font-weight:620;letter-spacing:-.3px}
 .divider{width:1.5px;height:30px;background:#b7bbb7}
 .strip{position:absolute;left:${left}px;right:${left}px;justify-content:space-between;top:${hero?173:grid?194:180}px;${grid?'display:grid;grid-template-columns:repeat(6,max-content);row-gap:49px;align-items:start':''}}
 .frame{position:absolute;top:0;left:0;transform-origin:0 0;width:428px;height:908px;border-radius:49px;background:#08090b;box-shadow:0 0 0 1px #0d0e11,0 0 0 2px #55565a,0 2px 0 2px #181818,1px 4px 8px #10121828,0 14px 22px -14px #16182059,0 32px 44px -26px #22263059;z-index:0}
 .shell{border-radius:41px;width:412px;height:892px;position:absolute;top:8px;left:8px;overflow:hidden;color:#f7f8f9}
 .lens{position:absolute;width:15px;height:15px;top:19px;left:206.5px;border-radius:50%;z-index:20;background:radial-gradient(circle,#12131b 17%,#171927 22%,#010203 39%);box-shadow:0 0 0 1px #20212455}
 .sw{position:absolute;width:4px;height:103px;right:-5px;top:183px;border-radius:0 4px 4px 0;background:linear-gradient(180deg,#434548,#090b0d 8%,#27292a 96%,#555)}.pow{height:64px;top:322px}
 .legend{gap:13px;justify-content:center;font-weight:720;letter-spacing:-.4px;white-space:nowrap}.legend span{font-weight:750;color:#696e72;font-size:.78em;font-variant-numeric:tabular-nums;border-right:1px solid #b4b7b7;padding-right:12px;letter-spacing:.2px}
 </style><body><div class="board">${header}<div class="strip">${sheet}</div></div></body></html>`
 }
 const page=await browser.newPage({viewport:{width:1920,height:1200},deviceScaleFactor:2})
 await page.goto(root+'studio.css')
 const draw=async(names,width,height,mode,fn,j)=>{
 const items=names.map(n=>screenList[n-1])
 await page.setViewportSize({width,height})
 await page.setContent(boardContent(items,width,height,mode,j))
 await page.evaluate(()=>document.fonts.ready)
 const ok=await page.evaluate(()=>[...document.querySelectorAll('.legend')].every(e=>{let r=e.getBoundingClientRect();return r.bottom<=innerHeight&&r.right<=innerWidth}))
 if(!ok)throw Error('Board overflow '+fn)
 const buf=await page.screenshot({path:'../'+fn+'.png'})
 const scaled=await sharp(buf).resize(mode===2?1160:1360).png().toBuffer()
 if(mode===1)fs.writeFileSync('../Preview.png',scaled)
 fs.writeFileSync(path.join(process.env.TEMP,`Rakho-board-${mode}-${j||0}.png`),scaled)
 console.log('Board',fn)
 }
 await draw([2,5,16],1504,1212,1,'Overview')
 await draw([14,16,17,18],1920,1180,3,'Export-Rescue')
 for(let j=0;j<6;j++)await draw([1,2,3,4].map(n=>n+4*j),1920,1180,0,'Boards/'+fmt(j+1)+'-'+groups[j].toLowerCase().replace(/[^a-z]+/g,'-'),j)
 await draw(Array.from({length:24},(_,k)=>k+1),2040,2968,2,'All-24-screens')
 await page.close()
}
