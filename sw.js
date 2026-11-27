// Versioned, complete local app shell. Maps are optional and are not precached.
const CACHE_NAME = "move-shell-v10";
const APP_ROOT = new URL("./", self.registration.scope);
const SHELL = ["index.html", "manifest.webmanifest", "move-header-logo.png", "move-icon-192.png", "move-icon-512.png"];
const shellURLs = SHELL.map(path => new URL(path, APP_ROOT).href);
const indexURL = shellURLs[0];
self.addEventListener("install", event => {
  event.waitUntil(caches.open(CACHE_NAME).then(cache =>
    cache.addAll(shellURLs.map(url => new Request(url,{cache:"reload"})))
  ));
  // Do not force activation or reload a rider's open application.
});
self.addEventListener("activate", event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key =>
    key.startsWith("move-shell-") && key !== CACHE_NAME
  ).map(key => caches.delete(key)))));
});
self.addEventListener("fetch", event => {
  const request=event.request;
  if(request.method!=="GET")return;
  const url=new URL(request.url);
  if(url.origin!==APP_ROOT.origin || !url.pathname.startsWith(APP_ROOT.pathname))return;
  // The currently activated shell is coherent and works immediately without internet.
  // The browser checks sw.js for updates independently of these navigation responses.
  const appNavigation=request.mode==="navigate" && (url.pathname===APP_ROOT.pathname || url.pathname===new URL(indexURL).pathname);
  const assetURL=new URL(url.pathname,url.origin).href;
  const key=appNavigation?indexURL:shellURLs.includes(assetURL)?assetURL:null;
  if(!key)return;
  event.respondWith(caches.open(CACHE_NAME).then(async cache => {
    const saved=await cache.match(key);
    return saved || fetch(request);
  }));
});
