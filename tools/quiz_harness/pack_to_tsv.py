import json,glob
out=open('/tmp/qh/laws.tsv','w',encoding='utf-8')
for f in sorted(glob.glob('app/src/main/assets/laws/*.json')):
    d=json.load(open(f,encoding='utf-8')); L=d['law']
    out.write('#LAW\t%s\t%s\t%s\n'%(L['id'],L['title'].replace('\t',' '),L.get('articleLabel','المادة')))
    for a in d['articles']:
        out.write('A\t%s\t%s\n'%(a['n'].replace('\t',' '),a['text'].replace('\\','\\\\').replace('\n','\\n').replace('\t',' ')))
