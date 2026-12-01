# Тавлиди RuStrings.kt: калидҳои tr("...") дар Kotlin + луғати веб + apps/android/i18n-extra.json
import re, json, glob, sys
import os
R=os.path.abspath(os.path.join(os.path.dirname(__file__), '../../..'))+'/'
src=open(R+'apps/web/src/lib/i18n.ru.ts').read()
body=src[src.index('{')+1:src.rindex('}')]
pairs=re.findall(r"'((?:[^'\\]|\\.)*)'\s*:\s*'((?:[^'\\]|\\.)*)'", body)
d={k.replace("\\'","'"):v.replace("\\'","'") for k,v in pairs}
extra=json.load(open(R+'apps/android/i18n-extra.json')) 
d.update(extra)
# keys used in Kotlin
keys=set()
for f in glob.glob(R+'apps/android/app/src/main/java/**/*.kt',recursive=True):
    for m in re.finditer(r'\btr\("((?:[^"\\]|\\.)*)"',open(f).read()): keys.add(m.group(1).strip().replace('\\"','"'))
keys |= {'Осиё','Лондон','Ню-Йорк','Асосӣ (60)','Крипто','Форекс','Индекс ва Металл','Стокҳо'}
missing=sorted(k for k in keys if k not in d)
print('used',len(keys),'missing',len(missing))
for k in missing: print(' ',k)
def esc(s): return s.replace('\\','\\\\').replace('"','\\"').replace('$','\\$')
used={k:d[k] for k in sorted(d) if k in keys}
out='package com.journal.app.i18n\n\n/** Тарҷумаи русӣ (калид — матни тоҷикӣ). Аз apps/web/src/lib/i18n.ru.ts + apps/android/i18n-extra.json тавлид шудааст. */\ninternal val RU: Map<String, String> = hashMapOf(\n'
out+=''.join(f'    "{esc(k)}" to "{esc(v)}",\n' for k,v in used.items())+')\n'
open(R+'apps/android/app/src/main/java/com/journal/app/i18n/RuStrings.kt','w').write(out)
