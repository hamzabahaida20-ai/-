#!/usr/bin/env python3
"""يتحقق من ملفات بنوك الأسئلة (assets/quizzes) مقابل ملفات القوانين (assets/laws):
 - 3 خيارات (أو 4 للأسئلة متعددة الإجابات) ويُضاف تلقائياً الخيار الأخير «جميع الأجوبة خاطئة»، correct_ids ضمن الخيارات (فارغة = كل الخيارات خاطئة)، وشرح غير فارغ
 - المواد في source_articles موجودة فعلاً في القانون
 - عدم ذكر رقم المادة داخل نص السؤال أو الخيارات (قاعدة المولّد)
الاستعمال:  python3 tools/validate_quiz.py app/src/main/assets"""
import json, glob, os, re, sys, collections
root = sys.argv[1] if len(sys.argv) > 1 else 'app/src/main/assets'
laws = {}
for f in glob.glob(os.path.join(root, 'laws', '*.json')):
    d = json.load(open(f, encoding='utf-8')); laws[d['law']['id']] = {str(a['n']) for a in d['articles']}
bad = 0; dist = collections.Counter(); total = 0
for f in sorted(glob.glob(os.path.join(root, 'quizzes', '*.json'))):
    d = json.load(open(f, encoding='utf-8')); lid = d['law'] if isinstance(d['law'], str) else d['law']['id']
    errs = []
    if lid not in laws: errs.append(f'القانون {lid} غير موجود في assets/laws')
    seen = set()
    for q in d['questions']:
        total += 1; qid = q.get('id')
        if qid in seen: errs.append(f'{qid}: معرّف مكرر')
        seen.add(qid)
        ids = [o['id'] if isinstance(o, dict) else None for o in q['options']]
        n = len(q['options'])
        if n not in (3, 4): errs.append(f'{qid}: عدد الخيارات {n} (المطلوب 3 أو 4؛ ويُضاف تلقائياً خيار «جميع الأجوبة خاطئة»)')
        if not set(q.get('correct_ids', [])) <= set(ids): errs.append(f'{qid}: correct_ids خارج الخيارات')
        if not q.get('explanation', '').strip(): errs.append(f'{qid}: لا يوجد شرح')
        for s in q.get('source_articles', []):
            if lid in laws and str(s) not in laws[lid]: errs.append(f'{qid}: المادة {s} غير موجودة')
        if not q.get('source_articles'): errs.append(f'{qid}: لا مادة مصدر')
        txt = q['question'] + ' '.join(o['text'] if isinstance(o, dict) else o for o in q['options'])
        if re.search(r'(المادة|الفصل)\s*\d', txt): errs.append(f'{qid}: يذكر رقم مادة داخل السؤال/الخيارات')
        dist[len(q.get('correct_ids', []))] += 1
    print(('✗' if errs else '✓'), os.path.basename(f), len(d['questions']), 'سؤالاً')
    for e in errs: print('   -', e)
    bad += bool(errs)
print('المجموع', total, '| توزيع عدد الإجابات الصحيحة', dict(sorted(dist.items())))
sys.exit(1 if bad else 0)
