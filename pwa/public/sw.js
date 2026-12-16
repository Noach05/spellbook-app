// Minimal app-shell cache. API calls are network-first and not cached.
const C='shell-v2'
self.addEventListener('install',e=>e.waitUntil(caches.open(C).then(c=>c.addAll(['./']))))
self.addEventListener('fetch',e=>{ if(e.request.url.includes('/api/'))return
  e.respondWith(fetch(e.request).then(r=>{const k=r.clone();caches.open(C).then(c=>c.put(e.request,k));return r}).catch(()=>caches.match(e.request)))})
