const {chromium}=require("playwright")
const sharp=require("sharp"),fs=require("fs"),{pathToFileURL}=require('url'),path=require('path')
process.chdir(__dirname)
const {screenList,groups,meta,css,mark,i}=require('./design.cjs')
const args=process.argv.slice(2),indiv=args.includes('png'),pre=args.includes('proof'),boards=args.includes('boards')
const root=pathToFileURL(__dirname+path.sep).href
async function paint(){
 const b=await chromium.launch({channel:'msedge',headless:true})
 try{
 const pg=await b.newPage({viewport:{width:412,height:892},deviceScaleFactor:indiv?3:1})
 await pg.goto(pathToFileURL(path.resolve('studio.css')).href)
 const entries=screenList.filter(m=>!args.some(a=>+a>0)||args.includes(''+m.no))
 let proof=[]
 for(const {html,name,slug,no} of entries){
 if(!pre&&!indiv)break
 await pg.setContent(`${meta}<base href="${root}"><style>${css}</style><body>${html}</body></html>`,{waitUntil:'load'})
 await pg.evaluate(()=>document.fonts.ready)
 const errors=await pg.evaluate(()=>[...document.querySelectorAll('p,h1,h2,h3,.opt,.tiny,.cap,.btn,.tag,.tool,.menurow')].filter(el=>el.scrollWidth>el.clientWidth+2||el.getBoundingClientRect().bottom>874).map(el=>el.textContent.substring(0,65)))
 if(errors.length)console.log('check layout',no,errors)
 let buf=await pg.screenshot(indiv?{path:'../Screens/'+slug+'.png'}:{})
 if(pre)proof.push(await sharp(buf).resize(322).png().toBuffer())
 console.log('Rendered',no,name)
 }
 if(pre){
 let cols=Math.min(4,proof.length),N=proof.length
 for(let j=0;j<N;j+=8)await sharp({create:{width:336*cols+14,height:714*Math.ceil(Math.min(8,N-j)/cols)+14,channels:3,background:'#c5c5cc'}}).composite(proof.slice(j,j+8).map((input,k)=>({input,left:14+336*(k%cols),top:14+714*Math.floor(k/cols)}))).png().toFile(path.join(process.env.TEMP,'Rakho-review-'+j+'.png'))
 }
 if(boards)await require('./boards.cjs')(b,{screenList,groups,meta,css,mark,i,root})
 const v=await b.newPage({viewport:{width:1160,height:860}})
 let errs=[]
 v.on('pageerror',e=>errs.push(e.message))
 await v.goto(pathToFileURL(path.resolve('../Rakho.html')).href)
 await v.evaluate(()=>document.fonts.ready)
 if(screenList.length>=20){
 const check=async n=>{if(!await v.locator('#s'+n).isVisible())throw Error('Missing step '+n)}
 await check(2)
 if(pre)await v.screenshot({path:path.join(process.env.TEMP,'Rakho-browser.png')})
 for(const n of [3,4,5,13,14,15,16,17,18,19]){
 await v.locator('section:visible [data-go="'+n+'"]').first().click({timeout:3000})
 await check(n)
 }
 await v.locator('#s19 .btn').last().click()
 if(!await v.locator('#s19').getByText('এখানে Android-এর',{exact:false}).isVisible())throw Error('Share demo did not open')
 await v.setViewportSize({width:384,height:816})
 await v.keyboard.press('ArrowRight')
 await check(20)
 if(pre)await v.screenshot({path:path.join(process.env.TEMP,'Rakho-mobile.png')})
 const test=await v.evaluate(()=>({width:document.body.scrollWidth,height:document.body.scrollHeight,total:document.querySelectorAll('section').length,broken:[...document.querySelectorAll('[data-go]')].filter(l=>!document.getElementById('s'+l.dataset.go)).length}))
 console.log('Gallery',test,'JS errors',errs)
 }
 }finally{await b.close()}
}
paint().catch(e=>{console.error(e);process.exitCode=1})
