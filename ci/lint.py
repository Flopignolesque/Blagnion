import xml.etree.ElementTree as E, glob
for f in glob.glob('app/build/reports/lint-results-*.xml'):
    for i in E.parse(f).getroot().iter('issue'):
        loc = i.find('location')
        where = (loc.get('file', '').split('/app/')[-1] + ':' + str(loc.get('line'))) if loc is not None else ''
        print('@@lint', i.get('severity'), i.get('category'), i.get('id'), '|', where, '|', (i.get('message') or '')[:220])
