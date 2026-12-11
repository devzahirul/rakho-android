const fs = require('node:fs')
const path = require('node:path')
const crypto = require('node:crypto')
const assert = require('node:assert/strict')
const JSZip = require('jszip')
const root = path.resolve(__dirname, '..')
const design = path.join(root, 'design')
const output = path.join(root, 'release-assets')
const full = 'Rakho-Android-Design.zip'
const digest = data => crypto.createHash('sha256').update(data).digest('hex')
const list = dir => fs.readdirSync(path.join(design, dir)).filter(s => s.endsWith('.png')).sort().map(s => `${dir}/${s}`)
const screens = list('Screens')
const boards = list('Boards')
const read = file => fs.readFileSync(path.join(design, file))

async function main() {
  assert.equal(screens.length, 24)
  assert.equal(boards.length, 6)
  const manifest = []
  const all = fs.readdirSync(design, {recursive:true}).filter(f => fs.statSync(path.join(design,f)).isFile()).map(f => f.replaceAll('\\','/')).sort()
  fs.mkdirSync(output, {recursive:true})
  async function prepare(name, entries, data) {
    if (!data) {
      const zip = new JSZip()
      for (const e of entries) zip.file(`Rakho/${e}`, read(e), {date: new Date('2026-12-12T00:00:00Z')})
      data = await zip.generateAsync({type:'nodebuffer',compression:'STORE'})
    }
    const archive = await JSZip.loadAsync(data, {checkCRC32:true})
    const members = Object.keys(archive.files).filter(k => !archive.files[k].dir).sort()
    assert.deepEqual(members, entries.map(e => `Rakho/${e}`).sort(), `Unexpected content in ${name}`)
    for (const entry of entries) assert.equal(digest(await archive.file(`Rakho/${entry}`).async('nodebuffer')),digest(read(entry)),entry)
    fs.writeFileSync(path.join(output, name), data)
    manifest.push(`${digest(data)}  ${name}`)
    console.log(name, entries.length, 'files checked')
  }
  await prepare(full, all, fs.readFileSync(path.join(root,full)))
  await prepare('Rakho-All-24-Screens.zip', screens)
  for (const [i, board] of boards.entries()) {
    await prepare(`Rakho-${path.basename(board,'.png')}.zip`, [board,...screens.slice(i*4,i*4+4)])
  }
  const text=manifest.join('\n')+'\n'
  fs.writeFileSync(path.join(output,'SHA256SUMS.txt'),text)
}
main().catch(error => { console.error(error);process.exitCode = 1 })
