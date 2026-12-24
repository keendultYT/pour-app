// 웹 앱(index.html)의 기본 레시피를 앱에 넣을 파일로: node tools/recipes.js <index.html> → core/src/main/assets/recipes.json
// 둘째로 같은 규칙인지 맞춰 볼 답안(묶음 · 점수 · 비율 레시피)도 웹 코드로 만들어 app/src/test/resources/web-recipes.json
const fs = require('fs'), path = require('path'), vm = require('vm');
const s = fs.readFileSync(process.argv[2], 'utf8'), root = path.join(__dirname, '..');
const cut = (from, to) => { const i = s.indexOf(from); if (i < 0) throw Error(from); const j = s.indexOf(to, i); if (j < 0) throw Error(to); return s.slice(i, j + to.length); };
const line = from => cut(from, '\n'), fn = name => cut(`function ${name}(`, '\n}');
const lib = vm.runInNewContext('(' + cut('const LIB=[', '\n];').replace('const LIB=', '').replace(/;$/, '') + ')');
const out = lib.map((r, i) => { const o = { id: 'b' + i, ...r }; delete o.tagCls; return o; });
fs.writeFileSync(path.join(root, 'core/src/main/assets/recipes.json'), '[\n' + out.map(r => JSON.stringify(r)).join(',\n') + '\n]\n');

fs.writeFileSync(path.join(root, 'app/src/main/assets/flavors.json'), JSON.stringify(vm.runInNewContext(line('const FLAVORS=').replace('const FLAVORS=', '').trim().replace(/;$/, ''))));

const c = vm.createContext({ console, DB: { flags: {} } });
vm.runInContext([line('const TOL='), line('const tMax='), line('const tDev='), line('const DRIP_GROUPS='), line('const WIN_RE='), cut('const dripGroup=', '};'),
  'const tgEarly=()=>false;', line('const RATIO_DEF='), 'const ratioCfg=()=>RATIO_DEF();', fn('ratioRecipe'), fn('scoreOf'),
  'this.w={dripGroup,ratioRecipe,scoreOf}'].join('\n'), c);
const w = c.w; let seed = 7; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
const scores = [];
for (const r of lib.slice(0, 40)) {
  const k = rnd() * 2, S = [], samples = [[0, 0]]; let g = 0, t = 0;
  r.pours.forEach((p, i) => {
    const at = p.at == null ? t + 20 : Math.max(t, p.at + (i ? (rnd() - .3) * 10 * k : 0)), end = Math.max(g + 3, p.target + (rnd() - .5) * 16 * k), fl = 3 + rnd() * 5;
    while (t < at) { t += .2; samples.push([+t.toFixed(2), +g.toFixed(1)]); }
    const st = t; while (g < end) { t += .2; g = Math.min(end, g + fl * .2 * (1 + (rnd() - .5) * k)); samples.push([+t.toFixed(2), +g.toFixed(1)]); }
    S.push({ name: p.name, target: p.target, ...(p.targetMax ? { targetMax: p.targetMax } : {}), at: p.at ?? null, startT: +st.toFixed(1), endT: +t.toFixed(1), endW: +g.toFixed(1) });
  });
  const rec = { endMin: r.endMin ?? null, endMax: r.endMax ?? null, t: +(t + 30 + rnd() * 40).toFixed(1), steps: S, samples, ...(r.pours.some(p => p.at == null) ? { noScore: true } : {}) };
  scores.push({ ...rec, score: w.scoreOf(rec) });
}
const ratio = [{ dose: 12, x: [2.5, 6.5, 10.5, 16], at: [0, 35, 65, 95], endMin: 150, endMax: 180, temp: 93 }, { dose: 17.5, x: [3, 8.5, 15], at: [0, null, 70], endMin: 120, endMax: 160, temp: 90 }];
fs.writeFileSync(path.join(root, 'app/src/test/resources/web-recipes.json'), JSON.stringify({ groups: Object.fromEntries(lib.map(r => [r.name, w.dripGroup(r)])), scores, ratio: ratio.map(q => ({ cfg: q, recipe: w.ratioRecipe(q) })) }));
console.log(out.length, scores.map(x => x.score).join(' '));

// 분쇄도 추천 · 맛 조언 · 예상 농도의 답안 (기록 60개를 지어내 웹 코드로 계산)
const q = vm.createContext({ console, DB: { flags: {}, history: [], beans: [{ id: 'a', level: '약' }, { id: 'b', level: '중강' }] }, LIB: out, RECIPE: null, st: {} });
vm.runInContext([line('const BASE_UM='), 'const esc=x=>String(x),fmtS=t=>`${Math.floor(t/60)}:${String(Math.floor(t%60)).padStart(2,"0")}`,GS={recs:[]},recipeByName=n=>LIB.find(r=>r.name===n);', line('const LEVELS='),
  line('const gNorm='), line('const sameG='), fn('calib'), line('function gDec('), fn('umAt'), fn('setFor'), line('function finerSign('), line('const fmtSet='), line('const tgEarly='), line('function grindOk('), line('const TASTE='),
  line('const tUp='), fn('tasteDir'), line('function nextSet('), fn('grindAdvice'), fn('grindRec'), line('const doseOf='), line('const waterOf='), fn('yieldOf'), line('const ROAST_F='), line('const clampN='), fn('tempOfRecipe').split('\n')[0], fn('tdsFactors'), line('const facTxt='), fn('tdsCal'), line('function tdsEst('),
  'this.w={grindRec,grindAdvice,tdsEst,facTxt,GS}'].join('\n'), q);
const pick = a => a[Math.floor(rnd() * a.length)], names = [out[0], out[1], out.find(r => r.grindNote), out.find(r => r.grindUm) || out[2]], hs = [];
for (let i = 0; i < 60; i++) {
  const r = pick(names), g = pick(['코만단테', 'EK43']), set = String(pick([20, 22, 25, 26])), w = r.total || r.pours[r.pours.length - 1].target;
  const taste = {}; if (rnd() > .4) taste.acid = pick(['sour', 'bal', 'bitter']); if (rnd() > .5) taste.body = pick(['thin', 'ok', 'heavy']); if (rnd() > .5) taste.rating = 1 + Math.floor(rnd() * 5);
  hs.push({ id: 'h' + i, date: 1e12 - i * 1e6, name: r.name, dose: r.dose, w, beansIn: 0, bypass: rnd() > .8 ? 40 : 0, src: 'dot', endKind: 'auto', samples: [], steps: [], endMin: r.endMin ?? null, endMax: r.endMax ?? null, t: Math.round((r.endMin || 150) - 20 + rnd() * 60),
    beanId: pick(['a', 'b']), grinder: g, setting: set, ...(Object.keys(taste).length ? { taste } : {}), tempC: 88 + Math.floor(rnd() * 8), ...(rnd() > .7 ? { tds: +(1.2 + rnd() * .4).toFixed(2) } : {}), score: null, ...(rnd() > .5 ? { water: { id: 'w' + pick([1, 2]), name: '물', ppm: 90 } } : {}) });
}
q.DB.history = hs;
const adv = names.flatMap(r => ['코만단테', 'EK43', '새것'].flatMap(g => ['a', 'b', 'c'].map(b => { const o = q.w.grindRec(r, g, b); return { recipe: r.name, grinder: g, bean: b, set: o.set == null ? null : String(o.set), um: o.um, why: o.why, note: !!o.note }; })));
const est = hs.map(h => { const e = q.w.tdsEst(h); return { next: q.w.grindAdvice(h), tds: e.tds2, ey: e.ey2, measured: e.mEY, times: e.cal ? e.cal.n : 0, factors: q.w.facTxt(e.F) }; });
fs.writeFileSync(path.join(root, 'app/src/test/resources/web-brew.json'), JSON.stringify({ history: hs, adv, est }));

// 듀얼(컵을 빼기 직전 커피액)과 따라 내리기 점수의 답안
const d2 = vm.createContext({ console, DB: { flags: {} }, st: {}, SC: {}, W: 0, cupW: () => d2.W });
const block = (a, n) => { const i = s.indexOf(a); if (i < 0) throw Error(a); return s.slice(i, s.indexOf('\n}', i) + 2); };
const any = n => s.includes(`function ${n}(`) ? (l => l.trim().endsWith('}') && (l.match(/{/g) || []).length === (l.match(/}/g) || []).length ? l : block(`function ${n}(`))(line(`function ${n}(`)) : line(`const ${n}=`);
vm.runInContext([any('cleanCup'), any('dualEnd'), any('medW'), any('medSm'), any('scMono'), cut('function ghostAt(', 'a[a.length-1][1];}'), any('followScore'), 'this.w={dualEnd,followScore,medSm,scMono}'].join('\n'), d2);
const ends = [], follows = [];
for (let i = 0; i < 40; i++) {
  const H = [], fl = rnd() * 4, bump = rnd() > .5, lift = rnd() > .3; let g = 100 + rnd() * 150, t = 60; const cutAt = 66 - rnd() * .8;
  for (; t < 66; t += .033) { g += fl * .033; let v = g + (rnd() - .5) * .1; if (lift && t > cutAt) v = Math.max(-280, g - (t - cutAt) * 900); else if (bump && t > cutAt - .5) v += 14 * Math.sin((t - cutAt + .5) * 9); H.push([+t.toFixed(3), +v.toFixed(2)]); }
  d2.st.cupH = H; d2.W = H[H.length - 1][1]; ends.push({ h: H, now: d2.W, end: d2.w.dualEnd() });
}
const run = (k, T) => { const a = [[0, 0]]; let g = 0; for (let t = .2; t < T; t += .2) { g += (t % 40 < 14 ? 5 * k : 0) * .2 * (.6 + rnd() * .8); a.push([+t.toFixed(2), +g.toFixed(1)]); } return a; };
for (let i = 0; i < 30; i++) {
  const T = 120 + rnd() * 60, a = run(1, T), T2 = T * (.7 + rnd() * .6), b = run(.7 + rnd() * .6, T2), g = { t: T, w: a[a.length - 1][1], s: d2.w.scMono(d2.w.medSm(a)) };
  follows.push({ mine: b, time: T2, old: a, t: g.t, w: g.w, score: d2.w.followScore(b, T2, g) });
}
fs.writeFileSync(path.join(root, 'app/src/test/resources/web-dual.json'), JSON.stringify({ ends, follows }));
console.log('dual', ends.filter(e => e.end.kind === 'cup').length, follows.map(f => f.score).join(' '));
