// Звук целиком из кода: дутар (струна), дойра (бубен) и шумы. Файлов нет.
var Snd = (function () {
  var C = null, out, mus, on = true, timer = 0, nx = 0, step = 0, buf = {}, mood = 0, slept = false;
  try { on = localStorage.getItem('karavan-snd') !== '0'; } catch (e) {}
  // Свернули игру: звук закрывается. Вернулись: создаётся заново, потому что iPhone старый звук иногда не оживляет.
  function sleep() { if (!C) return; clearInterval(timer); C.close().catch(function () {}); C = null; buf = {}; slept = true; }
  function init(only) { if (document.hidden || (!C && only && !slept)) return; if (C) { if (C.state !== 'running') C.resume().catch(function () {}); return; } try { C = new (window.AudioContext || window.webkitAudioContext)(); } catch (e) { return; } out = C.createGain(); out.gain.value = on ? .8 : 0; out.connect(C.destination); mus = C.createGain(); mus.gain.value = .30; mus.connect(out); nx = C.currentTime + .2; timer = setInterval(tick, 110); }
  function noise() { if (buf.n) return buf.n; var b = C.createBuffer(1, C.sampleRate, C.sampleRate), d = b.getChannelData(0); for (var i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; return buf.n = b; }
  function pluck(f) { var k = 'p' + Math.round(f); if (buf[k]) return buf[k]; var R = C.sampleRate, n = Math.floor(R * 1.5), b = C.createBuffer(1, n, R), d = b.getChannelData(0), L = Math.round(R / f), i; for (i = 0; i < L; i++) d[i] = (Math.random() * 2 - 1) * (i < L / 2 ? 1 : .6); for (i = L; i < n; i++) d[i] = (d[i - L] + d[i - L + 1]) * .4972; for (i = 0; i < n; i++) d[i] *= .8; return buf[k] = b; }
  function play(b, t, g, to, rate) { var s = C.createBufferSource(), v = C.createGain(); s.buffer = b; if (rate) s.playbackRate.value = rate; v.gain.value = g; s.connect(v); v.connect(to || out); s.start(t); return s; }
  function nz(t, dur, type, f0, f1, g, q) { var s = C.createBufferSource(), f = C.createBiquadFilter(), v = C.createGain(); s.buffer = noise(); s.loop = true; f.type = type; f.Q.value = q || 1; f.frequency.setValueAtTime(f0, t); f.frequency.exponentialRampToValueAtTime(f1, t + dur); v.gain.setValueAtTime(g, t); v.gain.exponentialRampToValueAtTime(.001, t + dur); s.connect(f); f.connect(v); v.connect(out); s.start(t, Math.random() * .5); s.stop(t + dur); }
  function tone(t, f0, f1, dur, g, type, to) { var o = C.createOscillator(), v = C.createGain(); o.type = type || 'sine'; o.frequency.setValueAtTime(f0, t); o.frequency.exponentialRampToValueAtTime(f1, t + dur); v.gain.setValueAtTime(g, t); v.gain.exponentialRampToValueAtTime(.001, t + dur); o.connect(v); v.connect(to || out); o.start(t); o.stop(t + dur); }
  // лад с увеличенной секундой, мелодия собирается из коротких фраз
  var SC = [0, 1, 4, 5, 7, 8, 10, 12, 13, 16, 17], PH = [[0, -1, 2, 3, 4, -1, 3, 2], [4, -1, 5, 4, 3, 2, 3, -1], [7, 6, 5, 4, 5, -1, 4, -1], [2, 3, 2, 1, 0, -1, 0, -1], [4, 5, 6, 7, 8, 7, 6, 4], [3, -1, 2, 1, 2, -1, 0, -1]], ph = PH[0];
  function tick() { if (!C || C.state !== 'running') return; if (nx < C.currentTime - .5) nx = C.currentTime + .1; while (nx < C.currentTime + .4) { var s = step % 16, d = mood ? .165 : .215, base = 146.8; if (s % 8 === 0) ph = PH[Math.floor(Math.random() * PH.length)]; var n = ph[s % 8]; if (on) { if (n >= 0 && (mood || step % 64 < 48)) { var f = base * Math.pow(2, SC[n] / 12); play(pluck(f), nx, .5, mus); if (s % 4 === 0) play(pluck(base / 2), nx, .5, mus); } var D = mood ? 'D-ttD-t-D-ttDtt-' : 'D---t---D-t-t---'; if (D[s] === 'D') tone(nx, 120, 62, .22, .8, 'sine', mus); if (D[s] === 't') { tone(nx, 420, 300, .05, .18, 'triangle', mus); } } nx += d; step++; } }
  function go(f) { return function () { if (!C || !on || C.state !== 'running') return; f(C.currentTime + .005); }; }
  var api = {
    init: init, sleep: sleep, mood: function (m) { mood = m; }, on: function () { return on; },
    toggle: function () { on = !on; if (C) out.gain.value = on ? .8 : 0; try { localStorage.setItem('karavan-snd', on ? '1' : '0'); } catch (e) {} return on; },
    card: go(function (t) { nz(t, .07, 'highpass', 2500, 5000, .16); }),
    swing: go(function (t) { nz(t, .18, 'bandpass', 700, 3400, .35, 2); }),
    hit: go(function (t) { tone(t, 190, 55, .18, .7); nz(t, .10, 'lowpass', 2600, 300, .5); }),
    hoof: go(function (t) { nz(t, .07, 'lowpass', 520, 160, .4); }),
    kick: go(function (t) { tone(t, 150, 38, .30, .95); nz(t, .16, 'lowpass', 3200, 240, .75); tone(t + .02, 900, 300, .12, .12, 'square'); }),
    bray: go(function (t) { [[210, 300, .13], [300, 170, .30]].forEach(function (q, i) { tone(t + i * .13, q[0], q[1], q[2], .16, 'sawtooth'); tone(t + i * .13, q[0] * 1.5, q[1] * 1.48, q[2], .07, 'square'); }); }),
    clang: go(function (t) { [820, 1270, 1930].forEach(function (f, i) { tone(t, f, f * .985, .30 - i * .06, .13, 'triangle'); }); nz(t, .05, 'highpass', 3000, 3000, .22); }),
    block: go(function (t) { tone(t, 260, 330, .16, .25, 'triangle'); nz(t, .10, 'lowpass', 900, 300, .25); }),
    poison: go(function (t) { for (var i = 0; i < 4; i++) tone(t + i * .06, 280 + i * 70, 520 + i * 80, .07, .16); }),
    buff: go(function (t) { [392, 494, 587].forEach(function (f, i) { play(pluck(f), t + i * .07, .35); }); }),
    weak: go(function (t) { tone(t, 420, 150, .32, .18, 'sawtooth'); }),
    coin: go(function (t) { [0, .07, .13].forEach(function (d, i) { tone(t + d, 1900 + i * 260, 1880 + i * 260, .16, .12, 'triangle'); }); }),
    heal: go(function (t) { [523, 659, 784].forEach(function (f, i) { tone(t + i * .08, f, f, .3, .13); }); }),
    fire: go(function (t) { nz(t, .55, 'bandpass', 400, 1500, .7, .7); }),
    roar: go(function (t) { tone(t, 130, 48, .8, .4, 'sawtooth'); nz(t, .7, 'lowpass', 900, 160, .7); }),
    die: go(function (t) { tone(t, 240, 40, .5, .35, 'triangle'); nz(t, .45, 'lowpass', 1200, 120, .4); }),
    win: go(function (t) { [294, 370, 440, 587, 740].forEach(function (f, i) { play(pluck(f), t + i * .10, .6); }); tone(t, 110, 60, .3, .6); }),
    lose: go(function (t) { [294, 277, 220, 147].forEach(function (f, i) { play(pluck(f), t + i * .24, .6); }); }),
    step: go(function (t) { [0, .2, .4, .6].forEach(function (d) { nz(t + d, .09, 'lowpass', 700, 250, .28); }); }), tap: go(function (t) { tone(t, 420, 300, .05, .2, 'triangle'); })
  };
  return api;
})();
