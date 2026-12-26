// Правила игры без картинок: можно проверять в Node. Каждое действие пишет события в G.ev, экран их показывает.
var Core = (function () {
  var D = typeof DATA !== 'undefined' ? DATA : require('./data.js');
  function rnd(R) { R.rng = (R.rng + 0x6D2B79F5) | 0; var t = R.rng; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }
  function ri(R, a, b) { return a + Math.floor(rnd(R) * (b - a + 1)); }
  function pick(R, l) { return l[Math.floor(rnd(R) * l.length)]; }
  function shuffle(R, l) { l = l.slice(); for (var i = l.length - 1; i > 0; i--) { var j = Math.floor(rnd(R) * (i + 1)), t = l[i]; l[i] = l[j]; l[j] = t; } return l; }
  function has(R, t) { return R.tal.indexOf(t) >= 0; }
  function val(card, f) { return card.up ? f[2] : f[1]; }
  var uid = 1;
  function mk(id, up) { return { id: id, up: up ? 1 : 0, u: uid++ }; }

  function newRun(seed, goods, hero) {
    hero = D.heroes[hero] ? hero : 'hero'; var s = D.start, H = D.heroes[hero], R = { v: 1, seed: seed, rng: seed | 0, hero: hero, hp: H.hp, max: H.hp, gold: s.gold, tal: [], deck: H.deck.map(function (c) { return mk(c); }), row: -1, at: -1, ch: 0, pals: [], act: [], won: 0, kills: 0, seen: [], trail: [] };
    (goods || []).forEach(function (g) { R.deck.push(mk(g)); });
    R.map = makeMap(R); return R;
  }
  function chOf(R) { return D.chapters[R.ch || 0]; }
  function makeMap(R) {
    var c0 = !R.ch, plan = !c0 ? (chOf(R).fix ? D.plan4 : D.plan) : [['fight','fight','fight'], ['fight','event','fight'], ['shop','fight','event'], ['fight','elite','event'], ['oasis','shop','oasis'], ['fight','event','fight'], ['event','fight','elite'], ['fight','shop','fight'], ['oasis','event','oasis'], ['boss']], rows = [];
    for (var r = 0; r < plan.length; r++) {
      var t = shuffle(R, plan[r]); if (!c0) { if ((r === 1 || r === 5) && rnd(R) < .4) t.pop(); } else if (r > 0 && r !== 3 && r !== 6 && r < 9 && rnd(R) < .35) { var cut = t.length - 1; if (r === 4 || r === 8) { cut = t.indexOf(r === 4 ? 'shop' : 'event'); } t.splice(cut, 1); }
      rows.push(t.map(function (k, i) { var n = t.length, x = n === 1 ? .5 : .19 + .62 * i / (n - 1); return { k: k, x: x + (n === 1 ? 0 : (rnd(R) - .5) * .09), dy: n === 1 ? 0 : (rnd(R) - .5) * .5, to: [] }; }));
    }
    for (r = 0; r < rows.length - 1; r++) {
      var a = rows[r], b = rows[r + 1], i = 0, j = 0; a[0].to.push(0);
      while (i < a.length - 1 || j < b.length - 1) { // лесенка: пути не пересекаются
        var ci = i < a.length - 1, cj = j < b.length - 1;
        if (ci && cj) { var q = rnd(R); if (q < .42) { i++; j++; } else if (q < .72) j++; else i++; } else if (ci) i++; else j++;
        if (a[i].to.indexOf(j) < 0) a[i].to.push(j);
      }
    }
    return rows;
  }
  function choices(R) { if (R.row < 0) return R.map[0].map(function (_, i) { return i; }); if (R.row >= R.map.length - 1) return []; return R.map[R.row][R.at].to; }
  function go(R, i) { if (choices(R).indexOf(i) < 0) return null; R.row++; R.at = i; R.trail.push(i); return R.map[R.row][i]; }
  function place(R) { var p = 'dunes'; chOf(R).places.forEach(function (x) { if (R.row >= x[0]) p = x[1]; }); return p; }

  function packFor(R, k) {
    var C = chOf(R), P = D.packs[R.ch || 0]; if (k === 'boss') return [C.boss]; if (C.fix && C.fix[R.row]) return C.fix[R.row]; var l = k === 'elite' ? P.elite : R.row < 2 ? P.easy : R.row < 5 ? P.mid : P.hard, c = l.filter(function (p) { return R.seen.indexOf(p.join()) < 0; }), p = pick(R, c.length ? c : l);
    if (R.row === 0 && !R.ch) p = l[0]; R.seen.push(p.join()); return p;
  }
  // ---------- бой
  function battle(R, k, pack) {
    pack = pack || packFor(R, k);
    var B = { k: k, foes: pack.map(function (id, i) { var f = D.foes[id], q = Math.max(0, (R.ch || 0) - (f.lv || 0)), h = Math.round(ri(R, f.hp[0], f.hp[1]) * (1 + q * .38)); return { id: id, i: i, pw: q * 2, hp: h, max: h, block: 0, poison: 0, weak: 0, str: 0, stun: 0, m: f.boss || pack.length === 1 ? 0 : i % f.m.length, dead: 0 }; }), p: { block: 0, str: 0, weak: 0, poison: 0, thorns: 0, hawk: 0, guard: 0 }, draw: shuffle(R, R.deck), hand: [], disc: [], gone: [], water: 0, turn: 0, over: 0, ev: [] };
    if (R.row === 0 && !R.trail.length) B.first = 1;
    if (R.tut) { // учебный бой: в первой руке по две карты удара и щита и товар
      var hit = D.heroes[R.hero || 'hero'].deck[0], w = [hit, hit, 'shield', 'shield'], top = [], rest = B.draw.slice(); w.forEach(function (id) { var i = rest.findIndex(function (c) { return c.id === id; }); if (i >= 0) top.push(rest.splice(i, 1)[0]); }); var gi = rest.findIndex(function (c) { return D.cards[c.id].k === 'good'; }); if (gi >= 0) top.push(rest.splice(gi, 1)[0]); B.draw = rest.concat(top.reverse());
    }
    if (has(R, 'eye')) B.p.block += 7;
    if (R.hero === 'hero') { B.ev.push({ t: 'camel', to: 0 }); hurt(R, B, B.foes[0], 5); } // верблюд караванщика пинает первым
    startTurn(R, B); return B;
  }
  function alive(B) { return B.foes.filter(function (f) { return !f.dead; }); }
  function drawN(R, B, n) { for (; n > 0; n--) { if (!B.draw.length) { if (!B.disc.length) return; B.draw = shuffle(R, B.disc); B.disc = []; B.ev.push({ t: 'shuffle' }); } if (B.hand.length >= 9) return; var c = B.draw.pop(); B.hand.push(c); B.ev.push({ t: 'draw', u: c.u }); } }
  function startTurn(R, B) {
    B.turn++; B.hits = 0; var p = B.p, k; if (B.turn > 1) p.block = R.hero === 'palvan' ? Math.floor(p.block / 2) : 0; p.thorns = 0; B.water = D.start.water + (B.turn === 1 && has(R, 'jug') ? 1 : 0);
    if (p.guard) { p.block += p.guard; B.ev.push({ t: 'block', to: 'p', n: p.guard }); }
    if (pal(R, 'capt')) { k = palV(R, 'capt'); B.ev.push({ t: 'pal', id: 'capt' }); p.block += k; B.ev.push({ t: 'block', to: 'p', n: k }); }
    if (p.poison > 0) { hurtMe(R, B, p.poison, 1); p.poison--; if (B.over) return; }
    if (has(R, 'lamp') && B.turn % 3 === 0) { B.ev.push({ t: 'burn' }); alive(B).forEach(function (f) { hurt(R, B, f, 9, 1); }); if (check(R, B)) return; }
    drawN(R, B, D.start.hand + (B.turn === 1 && has(R, 'bell') ? 2 : 0) + (pal(R, 'star') ? 1 : 0)); if (pal(R, 'star')) B.ev.push({ t: 'pal', id: 'star' }); B.ev.push({ t: 'turn', n: B.turn });
  }
  function move(f) { return D.foes[f.id].m[f.m % D.foes[f.id].m.length]; }
  function foeHit(f) { var m = move(f), a = m.a ? m.a + f.str + (f.pw ? Math.ceil(f.pw / (m.x || 1)) : 0) : 0; if (a && f.weak > 0) a = Math.floor(a * .75); return a; }
  function intent(f) { if (f.stun) return { stun: 1 }; var m = move(f); return { a: foeHit(f), x: m.x || 1, b: m.b || 0, p: m.p || 0, w: m.w || 0, s: m.s || 0, g: m.g || 0, h: m.h || 0, wait: m.wait || 0 }; }
  function myHit(R, B, n) { n += B.p.str + (has(R, 'claw') ? 1 : 0) + (R.hero === 'girl' && !B.hits ? 2 : 0); if (B.p.weak > 0) n = Math.floor(n * .75); return Math.max(0, n); }
  function hurt(R, B, f, n, raw) {
    if (f.dead) return; var b = raw ? 0 : Math.min(f.block, n); f.block -= b; var d = Math.min(f.hp, n - b); f.hp -= d; B.ev.push({ t: 'hit', to: f.i, n: d, b: b, raw: raw });
    var df = D.foes[f.id]; if (df.rage && !f.raged && f.hp > 0 && f.hp <= f.max / 2) { f.raged = 1; f.str += df.rage; B.ev.push({ t: 'rage', to: f.i }); }
    if (f.hp <= 0) { f.dead = 1; f.hp = 0; R.kills++; B.ev.push({ t: 'die', to: f.i }); }
  }
  function hurtMe(R, B, n, raw) { var b = raw ? 0 : Math.min(B.p.block, n); B.p.block -= b; var d = Math.min(R.hp, n - b); R.hp -= d; B.ev.push({ t: 'hit', to: 'p', n: d, b: b, raw: raw }); if (R.hp <= 0) { B.over = -1; B.ev.push({ t: 'lose' }); } }
  function check(R, B) { if (!alive(B).length && !B.over) { B.over = 1; B.ev.push({ t: 'win' }); } return B.over; }
  function canPlay(R, B, c) { var d = D.cards[c.id]; if (B.over || d.c > B.water) return false; return !d.fx.some(function (f) { return f[0] === 'pay' && R.gold < val(c, f); }); }
  function poison(R, B, f, n) { if (R.hero === 'tabib') n++; f.poison += n; B.ev.push({ t: 'st', to: f.i, s: 'poison', n: n }); }
  function play(R, B, u, ti) {
    var i = B.hand.findIndex(function (c) { return c.u === u; }); if (i < 0) return false; var c = B.hand[i], d = D.cards[c.id]; if (!canPlay(R, B, c)) return false;
    var f = null; if (d.t === 'foe') { f = B.foes[ti]; if (!f || f.dead) f = alive(B)[0]; }
    B.hand.splice(i, 1); B.water -= d.c; B.ev.push({ t: 'play', u: u, id: c.id, to: d.t === 'foe' ? f.i : d.t }); var p = B.p;
    d.fx.forEach(function (x) {
      var n = val(c, x), k; if (B.over) return;
      switch (x[0]) {
        case 'dmg': hurt(R, B, f, d.k === 'good' ? n : myHit(R, B, n)); break;
        case 'pierce': f.block = 0; hurt(R, B, f, myHit(R, B, n)); break;
        case 'dmgx': for (k = 0; k < x[3] && !f.dead; k++) hurt(R, B, f, myHit(R, B, n)); break;
        case 'bash': hurt(R, B, f, myHit(R, B, n + p.block)); break;
        case 'dmgAllx': for (k = 0; k < x[3]; k++) alive(B).forEach(function (q) { hurt(R, B, q, myHit(R, B, n)); }); break;
        case 'dmgAll': alive(B).forEach(function (q) { hurt(R, B, q, myHit(R, B, n)); }); break;
        case 'block': p.block += n; B.ev.push({ t: 'block', to: 'p', n: n }); break;
        case 'weak': if (!f.dead) { f.weak += n; B.ev.push({ t: 'st', to: f.i, s: 'weak', n: n }); } break;
        case 'weakAll': alive(B).forEach(function (q) { q.weak += n; B.ev.push({ t: 'st', to: q.i, s: 'weak', n: n }); }); break;
        case 'poison': if (!f.dead) poison(R, B, f, n); break;
        case 'poisonAll': alive(B).forEach(function (q) { poison(R, B, q, n); }); break;
        case 'boil': if (!f.dead && f.poison) { k = f.poison * (n - 1); f.poison += k; B.ev.push({ t: 'st', to: f.i, s: 'poison', n: k }); } break;
        case 'stunAll': alive(B).forEach(function (q) { q.stun = 1; B.ev.push({ t: 'st', to: q.i, s: 'stun', n: 1 }); }); break;
        case 'draw': drawN(R, B, n); break;
        case 'water': B.water += n; B.ev.push({ t: 'water', n: n }); break;
        case 'heal': heal(R, n); B.ev.push({ t: 'heal', n: n }); break;
        case 'pay': R.gold -= n; B.ev.push({ t: 'pay', n: n }); break;
        case 'thorns': case 'hawk': case 'guard': case 'str': p[x[0]] += n; B.ev.push({ t: 'st', to: 'p', s: x[0], n: n }); break;
      }
    });
    if (d.k === 'hit') B.hits++;
    if (d.k === 'good') { var j = R.deck.findIndex(function (q) { return q.u === c.u; }); if (j >= 0) R.deck.splice(j, 1); B.ev.push({ t: 'lost', id: c.id }); }
    else if (d.once) B.gone.push(c); else B.disc.push(c);
    check(R, B); return true;
  }
  function endTurn(R, B) {
    if (B.over) return; B.ev.push({ t: 'end' }); B.disc = B.disc.concat(B.hand); B.hand = []; var p = B.p;
    if (p.hawk) { var t = alive(B), q = t[Math.floor(rnd(R) * t.length)]; if (q) { B.ev.push({ t: 'hawk', to: q.i }); hurt(R, B, q, p.hawk); if (check(R, B)) return; } }
    if (pal(R, 'falc') && !B.over) { t = alive(B).slice().sort(function (a, b) { return a.hp - b.hp; })[0]; B.ev.push({ t: 'pal', id: 'falc', to: t.i }); hurt(R, B, t, palV(R, 'falc')); if (check(R, B)) return; }
    if (pal(R, 'fire') && B.turn % 2 === 0) { B.ev.push({ t: 'pal', id: 'fire', to: 'all' }); alive(B).forEach(function (f) { hurt(R, B, f, palV(R, 'fire')); }); if (check(R, B)) return; }
    if (p.weak > 0) p.weak--;
    B.foes.forEach(function (f) {
      if (f.dead || B.over) return; f.block = 0;
      if (f.poison > 0) { hurt(R, B, f, f.poison, 1); f.poison--; if (f.dead) return; }
      if (f.stun) { f.stun = 0; B.ev.push({ t: 'stunned', to: f.i }); return; }
      var m = move(f), a = foeHit(f), k; B.ev.push({ t: 'act', from: f.i, a: a, m: m });
      if (m.b) { f.block += m.b; B.ev.push({ t: 'block', to: f.i, n: m.b }); }
      if (a) for (k = 0; k < (m.x || 1) && !B.over && !f.dead; k++) { hurtMe(R, B, a); if (!B.over && p.thorns) hurt(R, B, f, p.thorns); }
      if (B.over) return;
      if (m.p) { p.poison += m.p; B.ev.push({ t: 'st', to: 'p', s: 'poison', n: m.p }); }
      if (m.w) { p.weak += m.w; B.ev.push({ t: 'st', to: 'p', s: 'weak', n: m.w }); }
      if (m.g) { var g = Math.min(R.gold, m.g); R.gold -= g; if (g) B.ev.push({ t: 'steal', n: g }); }
      if (f.dead) return; if (m.s) { f.str += m.s; B.ev.push({ t: 'st', to: f.i, s: 'str', n: m.s }); }
      if (m.h) { var hh = Math.min(m.h, f.max - f.hp); f.hp += hh; B.ev.push({ t: 'fheal', to: f.i, n: hh }); }
      if (f.weak > 0) f.weak--; f.m++;
    });
    if (check(R, B)) return; startTurn(R, B);
  }
  // ---------- друзья и главы
  function pal(R, id) { return !!R.act && R.act.indexOf(id) >= 0; }
  function palV(R, id) { var p = D.pals[id], home = 0; D.chapters.forEach(function (c, i) { if (c.pal === id) home = i; }); return p.v + p.up * Math.max(0, (R.ch || 0) - home); }
  function newPal(R) { var id = chOf(R).pal; return R.pals.indexOf(id) < 0 && (R.ch > 0 || R.won > 0) ? id : null; }
  function join(R, id) { R.pals.push(id); if (R.act.length < 2) R.act.push(id); else R.act = [R.act[1], id]; var c = mk(D.pals[id].card); R.deck.push(c); return c; }
  function toggle(R, id) { var i = R.act.indexOf(id); if (i >= 0) { if (R.act.length > 1) R.act.splice(i, 1); } else { if (R.act.length > 1) R.act.shift(); R.act.push(id); } }
  function last(R) { return R.ch >= D.chapters.length - 1; }
  function sell(R, u) { var i = R.deck.findIndex(function (c) { return c.u === u; }), p = D.cards[R.deck[i].id].price; R.deck.splice(i, 1); R.gold += p; return p; }
  function arrive(R) { R.max += 10; R.hp = Math.min(R.max, R.hp + 10 + Math.round(R.max * .5)); } // праздник в городе после главного боя
  function nextCh(R) { R.ch++; R.row = -1; R.at = -1; R.trail = []; R.city = null; R.map = makeMap(R); }
  function fix(R) { if (R.ch == null) R.ch = 0; if (!R.pals) R.pals = []; if (!R.act) R.act = []; return R; } // походы, начатые в прошлых версиях
  // ---------- награды и места
  function heal(R, n) { R.hp = Math.min(R.max, R.hp + n); }
  function cardPool(R, n, rich) { var out = [], ids = Object.keys(D.cards).filter(function (c) { var r = D.cards[c].r; return r > 0 && r < 8 && (!D.cards[c].h || D.cards[c].h === (R.hero || 'hero')); }); while (out.length < n) { var q = rnd(R), r = q < (rich ? .30 : .60) ? 1 : q < (rich ? .85 : .95) ? 2 : 3, l = ids.filter(function (c) { return D.cards[c].r === r && out.indexOf(c) < 0; }), own = l.filter(function (c) { return D.cards[c].h; }); if (own.length && rnd(R) < .4) l = own; if (l.length) out.push(pick(R, l)); } return out.map(function (c) { return mk(c, rnd(R) < (R.ch ? .22 + .12 * R.ch : R.row > 5 ? .3 : .08)); }); }
  function talPool(R, n) { return shuffle(R, Object.keys(D.tal).filter(function (t) { return !has(R, t); })).slice(0, n); }
  function addTal(R, t) { R.tal.push(t); if (t === 'belt') { R.max += 14; R.hp += 14; } }
  function reward(R, B) { var e = B.k !== 'fight', g = (e ? ri(R, 28, 36) : ri(R, 13, 19)) + (R.ch || 0) * 3 + (has(R, 'shoe') ? 10 : 0); R.gold += g; if (has(R, 'dates')) heal(R, 5); return { gold: g, cards: cardPool(R, 3, e), tal: e ? talPool(R, 1)[0] || null : null }; }
  function shop(R) { var g = shuffle(R, D.goods).slice(0, 2); return { cards: cardPool(R, 4).map(function (c) { return { c: c, p: [0, 32, 48, 66][D.cards[c.id].r] + (c.up ? 12 : 0) + ri(R, -3, 3) }; }), goods: g.map(function (x) { return { c: mk(x), p: Math.round(D.cards[x].price * .55) }; }), tal: talPool(R, 1).map(function (t) { return { t: t, p: 80 }; }), rm: 35 }; }
  function event(R) { var A = D.events.filter(function (e) { return e.ch == null || e.ch === (R.ch || 0); }), l = A.filter(function (e) { return R.seen.indexOf('e_' + e.id) < 0; }), o = l.filter(function (e) { return e.ch != null; }), e = pick(R, o.length ? o : l.length ? l : A); R.seen.push('e_' + e.id); return e; }
  function goodsOf(R) { return R.deck.filter(function (c) { return D.cards[c.id].k === 'good'; }); }
  function can(R, o) { if (!o.need) return true; return o.need[0] === 'gold' ? R.gold >= o.need[1] : goodsOf(R).length > 0; }
  // возвращает список того, что случилось; 'remove' и 'upgrade' показывает экран выбора карты
  function apply(R, o) { var out = []; o.do.forEach(function (x) { switch (x[0]) {
    case 'hp': if (x[1] < 0) R.hp = Math.max(1, R.hp + x[1]); else heal(R, x[1]); out.push(['hp', x[1]]); break;
    case 'gold': R.gold = Math.max(0, R.gold + x[1]); out.push(['gold', x[1]]); break;
    case 'good': case 'card': var c = mk(x[1]); R.deck.push(c); out.push(['card', c]); break;
    case 'tal': var t = talPool(R, 1)[0]; if (t) { addTal(R, t); out.push(['tal', t]); } else { R.gold += 40; out.push(['gold', 40]); } break;
    case 'loseGood': var g = pick(R, goodsOf(R)); R.deck.splice(R.deck.indexOf(g), 1); out.push(['lost', g]); break;
    case 'race': if (rnd(R) < .5) { R.gold += 55; out.push(['gold', 55], ['say', x[1] ? 'В раковине лежит жемчужина!' : 'Ваш верблюд пришёл первым!']); } else { R.gold -= 20; out.push(['gold', -20], ['say', x[1] ? 'Сегодня только водоросли. Бывает.' : 'Ваш верблюд остановился пожевать колючку.']); } break;
    default: out.push([x[0]]); } }); return out; }
  function rest(R) { var n = Math.round(R.max * .35); heal(R, n); return n; }
  function finish(R) { var g = goodsOf(R), s = g.reduce(function (a, c) { return a + D.cards[c.id].price; }, 0), total = R.gold + s, rk = 0; D.ranks.forEach(function (r, i) { if (total >= r[0]) rk = i; }); return { gold: R.gold, goods: g, sum: s, total: total, rank: rk }; }
  function reid(R) { R.deck.forEach(function (c) { if (c.u >= uid) uid = c.u + 1; }); }
  return { chOf: chOf, pal: pal, palV: palV, newPal: newPal, join: join, toggle: toggle, last: last, sell: sell, arrive: arrive, nextCh: nextCh, fix: fix, newRun: newRun, choices: choices, go: go, place: place, battle: battle, alive: alive, intent: intent, move: move, myHit: myHit, canPlay: canPlay, play: play, endTurn: endTurn, reward: reward, shop: shop, event: event, can: can, apply: apply, rest: rest, finish: finish, goodsOf: goodsOf, addTal: addTal, heal: heal, mk: mk, val: val, has: has, reid: reid, rnd: rnd };
})();
if (typeof module !== 'undefined') module.exports = Core;
