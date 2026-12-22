// 웹 앱(index.html)의 기본 레시피를 앱에 넣을 파일로: node tools/recipes.js <index.html> → app/src/main/assets/recipes.json
// 둘째로 같은 규칙인지 맞춰 볼 답안(묶음 · 점수 · 비율 레시피)도 웹 코드로 만들어 app/src/test/resources/web-recipes.json
const fs = require('fs'), path = require('path'), vm = require('vm');
const s = fs.readFileSync(process.argv[2], 'utf8'), root = path.join(__dirname, '..');
const cut = (from, to) => { const i = s.indexOf(from); if (i < 0) throw Error(from); const j = s.indexOf(to, i); if (j < 0) throw Error(to); return s.slice(i, j + to.length); };
const line = from => cut(from, '\n'), fn = name => cut(`function ${name}(`, '\n}');
const lib = vm.runInNewContext('(' + cut('const LIB=[', '\n];').replace('const LIB=', '').replace(/;$/, '') + ')');
const out = lib.map((r, i) => { const o = { id: 'b' + i, ...r }; delete o.tagCls; return o; });
fs.writeFileSync(path.join(root, 'app/src/main/assets/recipes.json'), '[\n' + out.map(r => JSON.stringify(r)).join(',\n') + '\n]\n');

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
