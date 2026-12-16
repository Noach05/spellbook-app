// Renders docs/icon/spellbook.svg to the icon files of the Android app and the web version, with Chrome or Edge.
// Usage: node tools/render_icon.mjs "C:\Program Files\Google\Chrome\Application\chrome.exe"
import { execFileSync } from 'node:child_process'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const browser = process.argv[2]
if (!browser) { console.error('Give the path of Chrome or Edge.'); process.exit(1) }
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..')
const svg = fs.readFileSync(path.join(root, 'docs/icon/spellbook.svg'), 'utf8')
// The book is drawn in the middle of 512 x 512; a smaller view makes it fill more of the icon
const view = (size, w, h) => svg.replace('viewBox="0 0 512 512"', `viewBox="${(512 - size) / 2} ${(512 - size) / 2 - 6} ${size} ${size}" width="${w}" height="${h ?? w}"`)
const res = 'android/app/src/main/res/'
const files = [
  ['pwa/public/icon-512.png', 512, view(430, 512)],
  ['pwa/public/icon-192.png', 192, view(430, 192)],
  ['pwa/public/favicon.png', 64, view(390, 64).replace(/<rect id="back".*\n/, '')],
  [res + 'mipmap-xxxhdpi/ic_launcher.png', 192, view(430, 192)],
  // Android shows the middle 2/3 of this layer, in any shape
  [res + 'mipmap-xxxhdpi/ic_launcher_foreground.png', 432, view(730, 432).replace(/<rect id="back".*\n/, '')],
]
const page = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'icon-')), 'icon.html')
for (const [file, size, art] of files) {
  fs.writeFileSync(page, `<body><script>
    const i = new Image(); i.onload = () => { const c = document.createElement('canvas'); c.width = c.height = ${size}; c.getContext('2d').drawImage(i, 0, 0, ${size}, ${size}); document.body.textContent = c.toDataURL() }
    i.src = 'data:image/svg+xml;base64,${Buffer.from(art).toString('base64')}'</script></body>`)
  const dom = execFileSync(browser, ['--headless=new', '--disable-gpu', '--virtual-time-budget=4000', '--user-data-dir=' + path.join(path.dirname(page), 'profile'), '--dump-dom', pathToFileURL(page).href], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], maxBuffer: 1 << 26 })
  const out = path.join(root, file)
  fs.mkdirSync(path.dirname(out), { recursive: true })
  fs.writeFileSync(out, Buffer.from(dom.match(/base64,([\w+/=]+)<\/body>/)[1], 'base64'))
  console.log(file)
}
