// Builds the rules logic of the Android app (android/core) as JavaScript and puts it in pwa/core. Needs a JDK (17 or newer).
// Run with "npm run core": the first time, and after a change in android/core or android/web-core.
import { spawnSync } from 'node:child_process'
import fs from 'node:fs'
import { fileURLToPath } from 'node:url'

const android = fileURLToPath(new URL('../android/', import.meta.url))
const out = fileURLToPath(new URL('./core/', import.meta.url))
const windows = process.platform === 'win32'
const r = spawnSync(windows ? '.\\gradlew.bat' : 'sh', [...(windows ? [] : ['gradlew']), ':web-core:jsBrowserProductionLibraryDistribution', '--configure-on-demand', '-q'],
  { cwd: android, stdio: 'inherit', shell: windows })
if (r.status !== 0) process.exit(r.status ?? 1)
fs.rmSync(out, { recursive: true, force: true })
fs.mkdirSync(out)
const built = android + 'web-core/build/dist/js/productionLibrary/'
for (const f of fs.readdirSync(built).filter(f => f.endsWith('.mjs'))) {
  fs.writeFileSync(out + f, fs.readFileSync(built + f, 'utf8').split('\n').filter(l => !l.startsWith('//# sourceMappingURL=')).join('\n'))
}
console.log('pwa/core is up to date')
