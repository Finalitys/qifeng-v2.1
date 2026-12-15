"""从 translations.tsv 生成 Ja.java / Ko.java / Hant.java，并检查和 En.java 是否一一对应。
用法：python gen.py translations.tsv ../../app/src/main/java/com/jieyahe/app/En.java ../../app/src/main/java/com/jieyahe/app
"""
import re
import sys

tsv, en_java, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
rows = []
for n, line in enumerate(open(tsv, encoding='utf-8').read().split('\n'), 1):
    if not line or line.startswith('#'):
        continue
    cols = line.split('\t')
    if len(cols) != 4:
        sys.exit('line %d has %d columns: %r' % (n, len(cols), line[:60]))
    # 最后一列（繁体）行尾空格可能被编辑器去掉：照中文原句补回来
    tail = cols[0][len(cols[0].rstrip(' ')):]
    if tail and not cols[3].endswith(' '):
        cols[3] += tail
    rows.append(cols)

keys = [r[0] for r in rows]
dups = {k for k in keys if keys.count(k) > 1}
en = re.findall(r'm\.put\("((?:[^"\\]|\\.)*)"', open(en_java, encoding='utf-8').read())
missing = [k for k in en if k not in keys]
extra = [k for k in keys if k not in en]
print('rows', len(rows), 'en', len(en))
print('dups', dups)
print('missing from tsv', missing)
print('not in En (need En too)', extra)


def lit(s):
    return s.replace('"', '\\"')


for idx, (cls, note) in enumerate((('Ja', '日语'), ('Ko', '韩语'), ('Hant', '繁体中文')), 1):
    out = ['package com.jieyahe.app;', '', 'import java.util.Map;', '',
           '/** %s翻译：中文原句 → %s。由翻译表生成，拼接的片段按片段翻译，前后空格要保留。 */' % (note, note),
           'final class %s {' % cls, '', '    private %s() {}' % cls, '',
           '    static void fill(Map<String, String> m) {']
    for r in rows:
        out.append('        m.put("%s", "%s");' % (lit(r[0]), lit(r[idx])))
    out += ['    }', '}', '']
    open(out_dir + '/' + cls + '.java', 'w', encoding='utf-8').write('\n'.join(out))
print('written')
