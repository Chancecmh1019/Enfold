import json, pathlib, shlex

paths = list(pathlib.Path('androidApp/.cxx').rglob('compile_commands.json'))
assert paths, 'missing Android compile commands'
rows = [row for path in paths for row in json.loads(path.read_text())]
for source in ('local_ai.cpp', 'ggml-cpu.c', 'vec.cpp'):
    matches = [row for row in rows if pathlib.Path(row['file']).name == source]
    assert matches, source
    for row in matches:
        args = row.get('arguments') or shlex.split(row['command'])
        print(source, 'optimization:', [a for a in args if a.startswith('-O')],
              'architecture:', [a for a in args if a.startswith(('-march', '-mcpu', '--target'))])
