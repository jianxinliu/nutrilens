/**
 * ocr-e2e.mjs — 端到端验证：图片 → Tesseract OCR → 解析 → 分析
 * 运行：node tests/ocr-e2e.mjs
 */
import { createWorker } from 'tesseract.js';
import { parseNutritionLabel } from '../web/js/parse.js';
import { analyze } from '../web/js/analysis.js';

const img = process.argv[2] || 'samples/label_en.png';
const lang = process.argv[3] || 'eng';

console.log(`OCR: ${img}  (lang=${lang})`);
const worker = await createWorker(lang, 1, {
  logger: (m) => { if (m.status === 'recognizing text') process.stdout.write(`\r  OCR ${Math.round(m.progress * 100)}%`); },
});
const { data } = await worker.recognize(img);
await worker.terminate();
process.stdout.write('\n');

console.log('\n=== OCR 原始文本 ===');
console.log(data.text.trim());

const parsed = parseNutritionLabel(data.text);
console.log('\n=== 解析结果 ===');
console.log('基准:', parsed.basisLabel, '| 份量:', parsed.servingSize);
console.log('营养素:', JSON.stringify(parsed.nutrients));
if (parsed.warnings.length) console.log('解析警告:', parsed.warnings);

const a = analyze(parsed);
console.log('\n=== 分析结果 ===');
console.log('判定:', a.verdict.title, '-', a.verdict.summary);
console.log('供能比:', a.ratioChecks.map(c => `${c.label} ${c.percent}%${c.ok ? '✓' : '✗'}`).join('  '));
console.log('每日上限:', a.dailyLimit.binding ? `${a.dailyLimit.binding.name} 限制 → 约 ${a.dailyLimit.maxGrams}g` : '无');
console.log('建议:');
for (const s of a.suggestions) console.log('  •', s);

const nOk = Object.keys(parsed.nutrients).length >= 5;
console.log('\n结论:', nOk ? '✅ OCR→解析→分析 全链路通过' : '❌ 解析出的营养素过少');
process.exit(nOk ? 0 : 1);
