const fs=require('fs'),path=require('path'),{marked}=require('marked'),JSZip=require('jszip'),sharp=require('sharp')
process.chdir(__dirname)
const {mark,screenList,css,meta}=require('./design.cjs')
const art=file=>fs.readFileSync('art/'+file).toString('base64')
const raw=fs.readFileSync('../Research-BN.md','utf8')
const body=marked.parse(raw).replaceAll('<table>','<div class="wrap"><table>').replaceAll('</table>','</table></div>').replace('<h1>Rakho · ','<h1>').replace('<h2>প্রথম সংস্করণে',`<figure><img alt="চারটি স্ক্রিনে এক্সপোর্ট চেক, থেমে যাওয়া, কপি তৈরি ও আবার শুরু করার ধাপ" src="data:image/png;base64,${fs.readFileSync('../Export-Rescue.png').toString('base64')}"></figure><h2>প্রথম সংস্করণে`)
const style=`@font-face{font-family:Manrope;src:url(data:font/ttf;base64,${art('Manrope.ttf')})}@font-face{font-family:Bangla;src:url(data:font/ttf;base64,${art('Bangla.ttf')})}
*{box-sizing:border-box}body{margin:0;background:#f6f6f1;color:#1c1d21;font:470 17px/1.76 Manrope,Bangla,sans-serif}article{max-width:1010px;padding:40px 36px 90px;margin:auto}header{display:flex;align-items:center;gap:10px;font:800 29px Manrope;letter-spacing:-1.6px;padding-bottom:25px;border-bottom:1px solid #caccc8}
.icon{width:43px;height:43px;background:#101113;display:grid;place-items:center;border-radius:13px}h1,h2{line-height:1.32;letter-spacing:-.7px}h1{font-size:clamp(32px,5vw,46px);margin:49px 0 0}h1+p{color:#656869;font-size:14px;margin:10px 0 30px}h2{margin:46px 0 12px;font-size:25px}a{color:#345638;font-weight:650;text-decoration-thickness:1px;text-underline-offset:4px}figure{margin:36px 0}img{width:100%;border-radius:15px;display:block}table{border-collapse:collapse;min-width:620px;width:100%;font-size:15px;text-align:left}th,td{padding:15px 18px;vertical-align:top}th{color:#d2fc57;background:#17181c}td{background:white;border-bottom:1px solid #e0e2df}tr:last-child td{border-bottom:0}.wrap{overflow:auto;border:1px solid #e0e2df;border-radius:14px;margin:23px 0}table:first-child:not(:last-child){width:100%}td:first-child{width:22%}ul{padding-left:1.2em}li{margin-bottom:14px}strong{font-weight:750}@media(max-width:660px){article{padding:22px 19px}h1{margin-top:32px}table,tr,td{display:block;min-width:0}thead{display:none}tr{border-bottom:4px solid #eee}td,td:first-child{width:auto;padding:8px 14px;border:0}td:first-child{font-weight:750;background:#eff2e9}td:last-child{padding-bottom:19px;color:#3d5c35}}`
fs.writeFileSync('../Research-BN.html',`<!doctype html><html lang="bn"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Rakho · প্লে স্টোরের রিভিউ ও পণ্যের প্রস্তাব</title><style>${style}</style><body><article><header><span class="icon">${mark(30)}</span>Rakho</header>${body}</article></body></html>`)
async function pack(){
 const zip=new JSZip(),root=path.resolve('..')
 const files=fs.readdirSync(root,{recursive:true}).filter(f=>fs.statSync(path.join(root,f)).isFile())
 for(const file of files)zip.file('Rakho/'+file.split(path.sep).join('/'),fs.readFileSync(path.join(root,file)))
 const screens=files.filter(f=>f.startsWith('Screens')&&f.endsWith('.png'))
 if(screens.length!==24)throw Error('Missing screens')
 for(const f of files.filter(f=>f.endsWith('.png'))){
 let m=await sharp(path.join(root,f)).metadata()
 if(f.startsWith('Screens')&&(m.width!==1236||m.height!==2676))throw Error(f)
 if(!f.startsWith('Screens')&&!f.includes('Source'))console.log(f,m.width,m.height)
 }
 const data=await zip.generateAsync({type:'nodebuffer',compression:'DEFLATE',compressionOptions:{level:4}})
 const checked=await JSZip.loadAsync(data,{checkCRC32:true})
 if(!checked.file("Rakho/Rakho.html")||!checked.file("Rakho/Screens/16-export-rescue.png"))throw Error('Invalid archive')
 fs.writeFileSync('../../Rakho-Android-Design.zip',data)
 console.log('Verified zip',files.length,'files,',data.length,'bytes,',screens.length,'individual screens')
}
pack().catch(e=>{console.error(e);process.exitCode=1})
