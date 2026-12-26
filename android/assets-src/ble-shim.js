(function () {
  "use strict";
  if (navigator.bluetooth && navigator.bluetooth.requestDevice) return;
  var seq = 0, pending = {}, devices = {};
  function err(name, msg) { try { return new DOMException(msg, name); } catch (e) { var x = new Error(msg); x.name = name; return x; } }
  function call(method, args) {
    return new Promise(function (resolve, reject) {
      var id = ++seq; pending[id] = { resolve: resolve, reject: reject };
      try { window.AndroidBle.call(id, method, JSON.stringify(args || {})); }
      catch (e) { delete pending[id]; reject(e); }
    });
  }
  window.__bleResolve = function (id, ok, payload) {
    var p = pending[id]; if (!p) return; delete pending[id];
    var data = null; try { data = payload ? JSON.parse(payload) : null; } catch (e) { data = payload; }
    if (ok) p.resolve(data);
    else p.reject(err((data && data.name) || "NetworkError", (data && data.message) || "Bluetooth error"));
  };
  function b64ToBytes(s) { var bin = atob(s || ""), a = new Uint8Array(bin.length); for (var i = 0; i < bin.length; i++) a[i] = bin.charCodeAt(i); return a; }
  function bytesToB64(buf) {
    var a;
    if (buf instanceof ArrayBuffer) a = new Uint8Array(buf);
    else if (ArrayBuffer.isView(buf)) a = new Uint8Array(buf.buffer, buf.byteOffset, buf.byteLength);
    else a = new Uint8Array(buf);
    var s = ""; for (var i = 0; i < a.length; i += 0x8000) s += String.fromCharCode.apply(null, a.subarray(i, i + 0x8000));
    return btoa(s);
  }
  function normUuid(u) {
    if (typeof u === "number") return ("00000000" + u.toString(16)).slice(-8) + "-0000-1000-8000-00805f9b34fb";
    u = String(u).toLowerCase();
    if (/^[0-9a-f]{4}$/.test(u)) return "0000" + u + "-0000-1000-8000-00805f9b34fb";
    if (/^[0-9a-f]{8}$/.test(u)) return u + "-0000-1000-8000-00805f9b34fb";
    return u;
  }
  function Emitter() { this._l = {}; }
  Emitter.prototype.addEventListener = function (t, cb) { (this._l[t] = this._l[t] || []).push(cb); };
  Emitter.prototype.removeEventListener = function (t, cb) { var a = this._l[t] || [], i = a.indexOf(cb); if (i >= 0) a.splice(i, 1); };
  Emitter.prototype._emit = function (t, ev) { (this._l[t] || []).slice().forEach(function (cb) { try { cb(ev); } catch (e) {} }); };

  function Characteristic(dev, svcUuid, uuid, props) {
    Emitter.call(this); this._dev = dev; this._svc = svcUuid; this.uuid = uuid; this.value = null;
    this.properties = props || {};
  }
  Characteristic.prototype = Object.create(Emitter.prototype);
  Characteristic.prototype.startNotifications = function () {
    var self = this;
    return call("startNotifications", { deviceId: this._dev.id, service: this._svc, characteristic: this.uuid }).then(function () { return self; });
  };
  Characteristic.prototype.stopNotifications = function () {
    var self = this;
    return call("stopNotifications", { deviceId: this._dev.id, service: this._svc, characteristic: this.uuid }).then(function () { return self; });
  };
  Characteristic.prototype.readValue = function () {
    var self = this;
    return call("read", { deviceId: this._dev.id, service: this._svc, characteristic: this.uuid }).then(function (r) {
      var b = b64ToBytes(r && r.value); self.value = new DataView(b.buffer, b.byteOffset, b.byteLength); return self.value;
    });
  };
  function write(self, value, withResp) {
    return call("write", { deviceId: self._dev.id, service: self._svc, characteristic: self.uuid, value: bytesToB64(value), withResponse: !!withResp }).then(function () { return undefined; });
  }
  Characteristic.prototype.writeValueWithResponse = function (v) { return write(this, v, true); };
  Characteristic.prototype.writeValueWithoutResponse = function (v) { return write(this, v, false); };
  Characteristic.prototype.writeValue = function (v) { return write(this, v, !!(this.properties && this.properties.write)); };

  function Service(dev, uuid, chars) { this._dev = dev; this.uuid = uuid; this._chars = chars || {}; this._cache = {}; }
  Service.prototype.getCharacteristic = function (uuid) {
    uuid = normUuid(uuid);
    if (this._cache[uuid]) return Promise.resolve(this._cache[uuid]);
    if (!(uuid in this._chars)) return Promise.reject(err("NotFoundError", "Characteristic " + uuid + " not found"));
    var c = new Characteristic(this._dev, this.uuid, uuid, this._chars[uuid]);
    this._cache[uuid] = c; return Promise.resolve(c);
  };
  Service.prototype.getCharacteristics = function () {
    var self = this;
    return Promise.all(Object.keys(this._chars).map(function (u) { return self.getCharacteristic(u); }));
  };

  function Server(dev) { this._dev = dev; this.connected = false; this._services = null; this._cache = {}; }
  Server.prototype.connect = function () {
    var self = this;
    if (this.connected && this._services) return Promise.resolve(this);
    return call("connect", { deviceId: this._dev.id }).then(function (r) {
      self.connected = true; self._services = (r && r.services) || {}; self._cache = {}; return self;
    });
  };
  Server.prototype.disconnect = function () {
    this.connected = false;
    try { window.AndroidBle.disconnect(this._dev.id); } catch (e) {}
  };
  Server.prototype.getPrimaryService = function (uuid) {
    uuid = normUuid(uuid);
    var self = this;
    function lookup() {
      if (self._cache[uuid]) return self._cache[uuid];
      if (!self._services || !(uuid in self._services)) throw err("NotFoundError", "Service " + uuid + " not found");
      var s = new Service(self._dev, uuid, self._services[uuid]); self._cache[uuid] = s; return s;
    }
    if (this.connected && this._services) { try { return Promise.resolve(lookup()); } catch (e) { return Promise.reject(e); } }
    return this.connect().then(lookup);
  };
  Server.prototype.getPrimaryServices = function () {
    var self = this;
    return this.connect().then(function () {
      return Promise.all(Object.keys(self._services || {}).map(function (u) { return self.getPrimaryService(u); }));
    });
  };

  function Device(info) {
    Emitter.call(this); this.id = info.id; this.name = info.name || undefined; this.gatt = new Server(this);
  }
  Device.prototype = Object.create(Emitter.prototype);

  window.__bleEvent = function (type, deviceId, service, characteristic, valueB64) {
    var dev = devices[deviceId]; if (!dev) return;
    if (type === "gattserverdisconnected") {
      dev.gatt.connected = false; dev.gatt._services = null; dev.gatt._cache = {};
      dev._emit(type, { type: type, target: dev });
    } else if (type === "characteristicvaluechanged") {
      var svc = dev.gatt._cache[service]; if (!svc) return;
      var ch = svc._cache[characteristic]; if (!ch) return;
      var b = b64ToBytes(valueB64); ch.value = new DataView(b.buffer, b.byteOffset, b.byteLength);
      ch._emit(type, { type: type, target: ch });
    }
  };

  var bluetooth = {
    requestDevice: function (options) {
      options = options || {};
      var opts = { acceptAllDevices: !!options.acceptAllDevices, filters: [] };
      (options.filters || []).forEach(function (f) {
        opts.filters.push({ services: (f.services || []).map(normUuid), namePrefix: f.namePrefix || null, name: f.name || null });
      });
      return call("requestDevice", opts).then(function (info) {
        if (!devices[info.id]) devices[info.id] = new Device(info);
        else if (info.name) devices[info.id].name = info.name;
        return devices[info.id];
      });
    },
    getDevices: function () { return Promise.resolve([]); },
    getAvailability: function () { return Promise.resolve(true); },
    addEventListener: function () {}, removeEventListener: function () {}
  };
  try { Object.defineProperty(navigator, "bluetooth", { value: bluetooth, configurable: true }); }
  catch (e) { navigator.bluetooth = bluetooth; }
})();
