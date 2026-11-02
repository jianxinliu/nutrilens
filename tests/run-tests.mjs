/**
 * run-tests.mjs — 引擎单元测试（Node，无第三方依赖）
 */
import assert from 'node:assert';
import { parseNutritionLabel } from '../web/js/parse.js';
import { analyze, normalizePer100 } from '../web/js/analysis.js';

let passed = 0, failed = 0;
function test(name, fn) {
  try { fn(); passed++; console.log(`  ✓ ${name}`); }
  catch (e) { failed++; console.error(`  ✗ ${name}\n    ${e.message}`); }
}
const approx = (a, b, tol = 0.11) => Math.abs(a - b) <= tol;

// ---------- 用例 1：标准 per100g 中文标签 ----------
const L1 = `营养成分表
项目 每100g NRV%
能量 1234kJ 15%
蛋白质 8.0g 13%
脂肪 20.0g 33%
碳水化合物 50.0g 17%
糖 15.0g
膳食纤维 3.0g 12%
钠 800mg 40%`;

console.log('用例1：标准每100g标签');
test('识别基准为 per100g', () => assert.equal(parseNutritionLabel(L1).basis, 'per100g'));
const p1 = parseNutritionLabel(L1);
test('解析出能量/蛋白质/脂肪/碳水/糖/纤维/钠', () => {
  assert.equal(p1.nutrients.energy, 1234);
  assert.equal(p1.nutrients.protein, 8);
  assert.equal(p1.nutrients.fat, 20);
  assert.equal(p1.nutrients.carb, 50);
  assert.equal(p1.nutrients.sugar, 15);
  assert.equal(p1.nutrients.fiber, 3);
  assert.equal(p1.nutrients.sodium, 800);
});
test('钠的单位是 mg', () => assert.equal(p1.rows.find(r => r.key === 'sodium').unit, 'mg'));
const a1 = analyze(p1);
test('供能比：脂肪≈60% 判定偏高(bad/warn)', () => {
  const fat = a1.ratioChecks.find(c => c.key === 'fat');
  assert.ok(fat, '无脂肪检查');
  assert.ok(!fat.ok, '脂肪应判为不合理');
  assert.ok(fat.percent > 55 && fat.percent < 65, `脂肪供能比异常: ${fat.percent}`);
});
test('蛋白质供能比≈11%，合理', () => {
  const pr = a1.ratioChecks.find(c => c.key === 'protein');
  assert.ok(pr.ok, '蛋白质应合理');
});
test('钠 800mg/100g 触发高钠警示', () => {
  assert.ok(a1.warnings.some(w => w.key === 'sodium'), '缺少钠警示');
});
test('糖 15g/100g 触发糖警示', () => {
  assert.ok(a1.warnings.some(w => w.key === 'sugar'), '缺少糖警示');
});
test('每日上限由钠限制，约250g', () => {
  assert.equal(a1.dailyLimit.binding.key, 'sodium');
  assert.ok(approx(a1.dailyLimit.maxGrams, 250, 2), `maxGrams=${a1.dailyLimit.maxGrams}`);
});
test('总体判定为“不太理想”', () => assert.equal(a1.verdict.level, 'bad'));

// ---------- 用例 2：kcal 能量换算 + 每份 ----------
const L2 = `Nutrition Facts
Serving Size 30g
Energy 200kcal
Protein 5g
Fat 10g
Carbohydrate 20g
Sugars 8g
Sodium 0.2g`;
console.log('用例2：每份 + kcal + 钠用 g');
const p2 = parseNutritionLabel(L2);
test('识别为 perServing 且份量30g', () => {
  assert.equal(p2.basis, 'perServing');
  assert.equal(p2.servingSize, 30);
});
test('能量 200kcal → 836.8 kJ', () => {
  assert.ok(approx(p2.nutrients.energy, 836.8, 0.5), `energy=${p2.nutrients.energy}`);
});
test('钠 0.2g → 200mg', () => {
  assert.ok(approx(p2.nutrients.sodium, 200, 0.5), `sodium=${p2.nutrients.sodium}`);
});
const n2 = normalizePer100(p2);
test('每份归一化到每100g：蛋白质 5→16.7', () => {
  assert.ok(approx(n2.per100.protein, 16.67, 0.1), `protein/100g=${n2.per100.protein}`);
  assert.ok(n2.normalizable);
});

// ---------- 用例 3：OCR 粘连、无 NRV 列 ----------
const L3 = `营养成分表 项目 每100克 能量 1800千焦 蛋白质 6.5克 脂肪 12克 碳水化合物 60克 钠 450毫克`;
console.log('用例3：OCR 单行粘连');
const p3 = parseNutritionLabel(L3);
test('仍能解析出4种以上营养素', () => assert.ok(Object.keys(p3.nutrients).length >= 4, JSON.stringify(p3.nutrients)));
test('能量单位千焦 → 1800kJ', () => assert.ok(approx(p3.nutrients.energy, 1800, 1)));

// ---------- 用例 4：饱和脂肪不被普通脂肪误吃 ----------
const L4 = `能量 900kJ
蛋白质 3g
脂肪 5g
-饱和脂肪 3g
碳水化合物 10g
钠 100mg`;
console.log('用例4：饱和脂肪 vs 脂肪');
const p4 = parseNutritionLabel(L4);
test('脂肪=5g，饱和脂肪=3g 各自独立', () => {
  assert.equal(p4.nutrients.fat, 5);
  assert.equal(p4.nutrients.saturatedFat, 3);
});

// ---------- 用例 5：健康食品无警示 ----------
const L5 = `能量 400kJ
蛋白质 3g
脂肪 1g
碳水化合物 15g
膳食纤维 5g
钠 50mg`;
console.log('用例5：清淡食品');
const a5 = analyze(parseNutritionLabel(L5));
test('无“bad”级警示', () => assert.ok(!a5.warnings.some(w => w.severity === 'bad')));

console.log(`\n结果：${passed} 通过, ${failed} 失败`);
if (failed > 0) process.exit(1);
