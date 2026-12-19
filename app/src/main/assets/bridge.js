/* Pour 앱 다리: 웹 화면의 navigator.bluetooth 등을 안드로이드 앱이 직접 처리 (제작 킨덜트) */
(function () {
  'use strict';
  var N = window.PourNative;
  if (!N || window.__pourApp) return;
  window.__pourApp = { ver: 1 };

  var seq = 0, pend = {}, devs = {}, chars = {}, vis = true;
  /* 앱이 보이는지는 앱이 알려 줌 (WebView가 늘 맞게 알려 주지 않음) */
  try {
    Object.defineProperty(document, 'visibilityState', { configurable: true, get: function () { return vis ? 'visible' : 'hidden'; } });
    Object.defineProperty(document, 'hidden', { configurable: true, get: function () { return !vis; } });
  } catch (_) { }
  function setVis(v) { if (v === vis) return; vis = v; document.dispatchEvent(new Event('visibilitychange')); }
  function call(m, a) {
    return new Promise(function (res, rej) {
      var id = ++seq;
      pend[id] = { res: res, rej: rej };
      N.postMessage(JSON.stringify({ id: id, m: m, a: a || {} }));
    });
  }
  /* 0.9 앱 버전 · 업데이트 직접 확인 (웹 화면 설정에서 씀) → 'new' | 'latest' | 'fail' */
  window.__pourApp.appVer = function () { return call('ver'); };
  window.__pourApp.checkUpdate = function () { return call('upd'); };
  /* 0.13 구글 드라이브 백업: 앱이 구글 권한을 받아 토큰을 웹에 줌 (ui=false면 창 없이만) → {t} */
  window.__pourApp.gdToken = function (ui) { return call('gd', { ui: !!ui }); };
  function err(name, msg) { try { return new DOMException(msg || name, name); } catch (_) { var e = new Error(msg || name); e.name = name; return e; } }
  function b64(u8) { var s = ''; for (var i = 0; i < u8.length; i += 0x8000) s += String.fromCharCode.apply(null, u8.subarray(i, i + 0x8000)); return btoa(s); }
  function unb64(s) { var b = atob(s || ''), u = new Uint8Array(b.length); for (var i = 0; i < b.length; i++) u[i] = b.charCodeAt(i); return u; }
  function bytes(v) {
    if (v instanceof ArrayBuffer) return new Uint8Array(v);
    if (ArrayBuffer.isView(v)) return new Uint8Array(v.buffer, v.byteOffset, v.byteLength);
    return new Uint8Array(v || []);
  }
  function uu(u) {
    if (typeof u === 'number') return ('00000000' + u.toString(16)).slice(-8) + '-0000-1000-8000-00805f9b34fb';
    u = String(u).toLowerCase();
    if (/^(0x)?[0-9a-f]{4}$/.test(u)) return '0000' + u.replace('0x', '') + '-0000-1000-8000-00805f9b34fb';
    if (/^(0x)?[0-9a-f]{8}$/.test(u)) return u.replace('0x', '') + '-0000-1000-8000-00805f9b34fb';
    return u;
  }

  N.onmessage = function (e) {
    var d; try { d = JSON.parse(e.data); } catch (_) { return; }
    if (d.id) {
      var p = pend[d.id]; if (!p) return; delete pend[d.id];
      if (d.ok) p.res(d.v); else p.rej(err(d.e || 'NetworkError', d.msg));
      return;
    }
    if (d.ev === 'vis') { setVis(!!d.v); return; }
    if (d.ev === 'mtu') { try { if (window.sigLog) sigLog('신호 크기 ' + (d.v || '기본')); } catch (_) {} return; }
    var dev = devs[d.d];
    if (d.ev === 'val') {
      var c = chars[d.d + '|' + d.k]; if (!c) return;
      var u = unb64(d.b); c.value = new DataView(u.buffer);
      c.dispatchEvent(new Event('characteristicvaluechanged'));
    } else if (d.ev === 'disc' && dev) {
      dev.gatt.connected = false;
      dev.dispatchEvent(new Event('gattserverdisconnected'));
    } else if (d.ev === 'adv' && dev) {
      var ev = new Event('advertisementreceived'); ev.rssi = d.rssi; ev.device = dev; ev.name = dev.name;
      dev.dispatchEvent(ev);
    }
  };

  class Char extends EventTarget {
    constructor(svc, o) {
      super(); this.service = svc; this.uuid = o.u; this._k = o.k; this.value = null;
      var p = o.p || {};
      this.properties = { broadcast: false, read: !!p.read, writeWithoutResponse: !!p.wnr, write: !!p.write, notify: !!p.notify, indicate: !!p.indicate, authenticatedSignedWrites: false, reliableWrite: false, writableAuxiliaries: false };
    }
    get _d() { return this.service.device.id; }
    startNotifications() { var s = this; return call('notify', { d: this._d, k: this._k, on: true }).then(function () { return s; }); }
    stopNotifications() { var s = this; return call('notify', { d: this._d, k: this._k, on: false }).then(function () { return s; }); }
    readValue() { var s = this; return call('read', { d: this._d, k: this._k }).then(function (b) { var u = unb64(b); s.value = new DataView(u.buffer); return s.value; }); }
    _w(v, resp) { return call('write', { d: this._d, k: this._k, b: b64(bytes(v)), r: resp }).then(function () { }); }
    writeValue(v) { return this._w(v, !this.properties.writeWithoutResponse || this.properties.write); }
    writeValueWithResponse(v) { return this._w(v, true); }
    writeValueWithoutResponse(v) { return this._w(v, false); }
  }
  class Svc {
    constructor(dev, o) { this.device = dev; this.uuid = o.u; this._k = o.k; this.isPrimary = true; }
    _list(u) {
      var s = this;
      return call('chars', { d: this.device.id, s: this._k, u: u ? uu(u) : null }).then(function (l) {
        return l.map(function (o) { var key = s.device.id + '|' + o.k; return chars[key] || (chars[key] = new Char(s, o)); });
      });
    }
    getCharacteristic(u) { return this._list(u).then(function (l) { if (!l.length) throw err('NotFoundError', 'No characteristic ' + u); return l[0]; }); }
    getCharacteristics(u) { return this._list(u).then(function (l) { if (u && !l.length) throw err('NotFoundError', 'No characteristic ' + u); return l; }); }
  }
  class Gatt {
    constructor(dev) { this.device = dev; this.connected = false; }
    connect() { var g = this; return call('connect', { d: this.device.id }).then(function () { g.connected = true; return g; }); }
    disconnect() { if (!this.connected) return; this.connected = false; call('disconnect', { d: this.device.id }).catch(function () { }); }
    _list(u) {
      var dev = this.device;
      return call('services', { d: dev.id, u: u ? uu(u) : null }).then(function (l) { return l.map(function (o) { return new Svc(dev, o); }); });
    }
    getPrimaryService(u) { return this._list(u).then(function (l) { if (!l.length) throw err('NotFoundError', 'No service ' + u); return l[0]; }); }
    getPrimaryServices(u) { return this._list(u).then(function (l) { if (u && !l.length) throw err('NotFoundError', 'No service ' + u); return l; }); }
  }
  class Dev extends EventTarget {
    constructor(o) { super(); this.id = o.id; this.name = o.name || null; this.gatt = new Gatt(this); this.watchingAdvertisements = false; }
    watchAdvertisements(opt) {
      var s = this, sig = opt && opt.signal;
      if (sig && sig.aborted) return Promise.reject(err('AbortError', 'aborted'));
      // 0.4: 앱이 답하기 전에 그만두면(abort) 답이 온 뒤 바로 끔 (전엔 신호 찾기가 남았음)
      var off = function () { s.watchingAdvertisements = false; call('watch', { d: s.id, on: false }).catch(function () { }); };
      return call('watch', { d: this.id, on: true }).then(function () {
        if (sig && sig.aborted) { off(); return; }
        s.watchingAdvertisements = true;
        if (sig) sig.addEventListener('abort', off, { once: true });
      });
    }
    forget() { return call('forget', { d: this.id }).then(function () { }); }
  }
  function dev(o) { var d = devs[o.id]; if (!d) d = devs[o.id] = new Dev(o); else if (o.name) d.name = o.name; return d; }

  var bt = new EventTarget();
  bt.getAvailability = function () { return call('avail'); };
  bt.requestDevice = function (opt) {
    opt = opt || {};
    var f = (opt.filters || []).map(function (x) { return { services: (x.services || []).map(uu), namePrefix: x.namePrefix || null, name: x.name || null }; });
    return call('request', { f: f, all: !!opt.acceptAllDevices }).then(dev);
  };
  bt.getDevices = function () { return call('devices').then(function (l) { return l.map(dev); }); };
  try { Object.defineProperty(navigator, 'bluetooth', { value: bt, configurable: true }); } catch (_) { }

  call('hello').catch(function () { });

  /* 화면 켜 두기 */
  {
    var locks = 0;
    var wl = {
      request: function () {
        locks++; call('keep', { on: true }).catch(function () { });
        var s = new EventTarget(); s.type = 'screen'; s.released = false;
        s.release = function () {
          if (s.released) return Promise.resolve(); s.released = true;
          if (--locks <= 0) { locks = 0; call('keep', { on: false }).catch(function () { }); }
          s.dispatchEvent(new Event('release')); return Promise.resolve();
        };
        return Promise.resolve(s);
      }
    };
    try { Object.defineProperty(navigator, 'wakeLock', { value: wl, configurable: true }); } catch (_) { }
  }

  /* 파일 받기: <a download> 를 앱이 다운로드 폴더에 저장 */
  function blobB64(b) {
    return new Promise(function (res, rej) {
      var r = new FileReader(); r.onload = function () { var s = String(r.result); res(s.slice(s.indexOf(',') + 1)); }; r.onerror = rej; r.readAsDataURL(b);
    });
  }
  function save(a) {
    var href = a.href, name = a.getAttribute('download') || href.split('/').pop().split('?')[0] || 'file';
    fetch(href).then(function (r) { return r.blob(); }).then(function (b) {
      return blobB64(b).then(function (s) { return call('save', { name: name, mime: b.type || 'application/octet-stream', b: s }); });
    }).catch(function (e) { console.warn('save failed', e); });
  }
  var click0 = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () { if (this.hasAttribute('download') && this.href) { save(this); return; } return click0.apply(this, arguments); };
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest ? e.target.closest('a[download]') : null;
    if (a && a.href) { e.preventDefault(); save(a); }
  }, true);

  /* 공유: 안드로이드 공유 창 */
  {
    navigator.canShare = function (d) { return !!(d && ((d.files && d.files.length) || d.text || d.url || d.title)); };
    navigator.share = function (d) {
      d = d || {};
      return Promise.all((d.files || []).map(function (f) { return blobB64(f).then(function (s) { return { name: f.name || 'file', mime: f.type || 'application/octet-stream', b: s }; }); }))
        .then(function (fs) { return call('share', { files: fs, title: d.title || '', text: [d.text, d.url].filter(Boolean).join('\n') }); })
        .then(function () { });
    };
  }
})();
