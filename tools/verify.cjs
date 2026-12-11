const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const { createHash } = require('node:crypto')
process.chdir(path.join(__dirname, '..'))
const text = name => fs.readFileSync(name, 'utf8')
const names = (dir,count,w,h) => {
  const files = fs.readdirSync('design/'+dir).filter(f => f.endsWith('.png')).sort()
  assert.equal(files.length,count)
  files.forEach((f,index) => {
    assert.ok(f.startsWith(String(index+1).padStart(2,'0')+'-'), f)
    const bytes = fs.readFileSync(`design/${dir}/${f}`)
    assert.equal(bytes.toString('hex',0,8),'89504e470d0a1a0a', f)
    assert.equal(bytes.readUInt32BE(16),w,f)
    assert.equal(bytes.readUInt32BE(20),h,f)
  })
  return files
}
const screens = names('Screens',24,1236,2676)
const boards = names('Boards',6,3840,2360)
const html=text('design/Rakho.html')
const ids=[...html.matchAll(/<section [^>]*id="s(\d+)"/g)].map(m=>Number(m[1]))
assert.deepEqual(ids,screens.map((_,i)=>i+1))
const links=[...html.matchAll(/data-go="(\d+)"/g)]
assert.ok(links.length>=24)
for(const [,id] of links)assert.ok(ids.includes(+id),`Bad prototype link ${id}`)
assert.ok(!/(?:src|href)="https?:|url\(['"]?https?:/i.test(html),'Prototype requires network assets')
const docs=['README.md','CONTRIBUTING.md','design/README.md','design/Research-BN.md',...fs.readdirSync('docs').filter(n=>n.endsWith('.md')).map(n=>'docs/'+n)]
for(const file of docs){
  for(const [,target] of text(file).matchAll(/\]\(([^)\s]+)\)/g)){
    if(/^(https?:|#)/.test(target))continue
    const resolved = path.resolve(path.dirname(file),decodeURIComponent(target.split('#')[0]))
    assert.ok(fs.existsSync(resolved),`${file} links to missing ${target}`)
  }
}
const sums=text('docs/SHA256SUMS.txt').trim().split(/\r?\n/)
const required=['Rakho-Android-Design.zip','Rakho-All-24-Screens.zip',...boards.map(b=>'Rakho-'+b.replace('.png','.zip'))]
assert.equal(sums.length,required.length)
for(const line of sums){
  const [,hash,name]=line.match(/^([0-9a-f]{64})  ([\w.-]+\.zip)$/)||[]
  assert.ok(required.includes(name)&&text('README.md').includes('/'+name),`Unexpected archive ${name}`)
  required.splice(required.indexOf(name),1)
  if(fs.existsSync('release-assets')){
    assert.equal(createHash('sha256').update(fs.readFileSync('release-assets/'+name)).digest('hex'),hash,name)
  }
}
assert.equal(required.length,0)
console.log(`Verified ${screens.length} screens, ${boards.length} boards, ${links.length} prototype links, ${docs.length} Markdown documents and ${sums.length} archive entries.`)
