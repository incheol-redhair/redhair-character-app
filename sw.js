/* 빨간 머리 캐릭터 PWA - service worker (v4.0.0: 빨간 머리 3D + 한복 캐릭터 2종) */
const CACHE_NAME = "redhair-character-v6";
const CORE_ASSETS = [
  "./",
  "./index.html",
  "./manifest.json",
  "./icon-192.png",
  "./icon-512.png",
  "./character.png",
  "./hanbok.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(CORE_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(
        keys.filter((key) => key !== CACHE_NAME).map((key) => caches.delete(key))
      ))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;

  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;

  // 큰 영상 파일(character.mp4 · hanbok.mp4)은 Range 요청을 깨뜨리지 않도록
  // 서비스 워커를 거치지 않고 브라우저가 네트워크로 직접 요청하게 둡니다.
  if (url.pathname.endsWith(".mp4")) return;

  // 페이지(HTML)는 네트워크 우선, 오프라인이면 캐시된 앱 셸로 응답합니다.
  if (
    request.mode === "navigate" ||
    url.pathname.endsWith("/") ||
    url.pathname.endsWith("/index.html")
  ) {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response && response.ok) {
            const copy = response.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(request, copy)).catch(() => {});
          }
          return response;
        })
        .catch(() =>
          caches.match(request).then((cached) =>
            cached || caches.match("./index.html").then((fallback) => fallback || caches.match("./"))
          )
        )
    );
    return;
  }

  // 나머지 앱 셸 자산은 캐시 우선, 없으면 네트워크에서 받아 캐시에 저장합니다.
  event.respondWith(
    caches.match(request).then((cached) => {
      if (cached) return cached;
      return fetch(request).then((response) => {
        if (response && response.ok && response.type === "basic") {
          const copy = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(request, copy)).catch(() => {});
        }
        return response;
      });
    })
  );
});
