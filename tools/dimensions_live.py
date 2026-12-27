"""After prepareHighwayLive, create and reopen an isolated R196 save on loopback."""
from pathlib import Path
import json
import os
import socket
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
base = root / 'build/benchmark/highway-live'
run = Path(tempfile.mkdtemp(prefix='dimensions-', dir=base))
print(run, flush=True)
for reload in ('false', 'true'):
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    (run / 'server.properties').write_text(
        f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nview-distance=3\nlevel-seed=196\n')
    log = run / f'{reload}.log'
    with log.open('w') as output:
        result = subprocess.run(['java', '-Xmx2G', '-Djava.awt.headless=true', '-Dfabric.development=true',
            '-Dminecraft.client.jar=' + (base/'game.path').read_text(),
            '-Dfabric.addMods=' + os.pathsep.join(str(root/'tests/mods'/name) for name in ('dimensions','modifier-peer')), '-Dprobe.reload=' + reload, '-Dprobe.craftingReload=true',
            '-cp', (base/'server.cp').read_text(), 'net.xiaoyu233.fml.relaunch.server.Main', 'nogui'],
            cwd=run, stdout=output, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, timeout=120)
    text = log.read_text(errors='replace')
    if result.returncode or '/ERROR]' in text or 'Dimension probe verified reload='+reload not in text:
        raise SystemExit(f'Dimension probe failed, see {log}')
    assert 'Open crafting menu reload verified' in text, log
    assert 'Native ore verified ' in text and 'Native loot modifiers verified' in text, log
    for dimension in (0, 3, 4):
        assert f'Biome modifiers verified {dimension}' in text, log
    for dimension in (3, 4):
        assert f'Structure modifiers verified {dimension} y=' in text, log
    report = json.loads((run / 'debug/modifiers/rules.json').read_text())
    rules = {(r['kind'], r['id']): r for r in report['rules'] if r['status'] == 'active'}
    assert rules['structure', 'probe:bridge']['selectors']['structures'] == ['#probe:bridges'], log
    assert rules['biome', 'probe:marker']['phase'] == 'ADD', log
    assert rules['loot', 'example:pig']['selectors']['entity'] == ['minecraft:pig'], log
    for kind, name in [('loot','pig'),('biome','marker'),('structure','bridge')]:
        assert rules[kind, 'modifier_peer:'+name]['origin'].startswith('modifier_peer '), log
    assert [r['status'] for r in report['rules'] if r['id'] == 'probe:disabled'] == ['overridden','disabled'], log
    assert any(r['id'] == 'modifier_peer:optional' and r['status'] == 'condition_false' for r in report['rules']), log
    assert '#probe:bridges' in text and '#probe:plains' in text, log
    assert 'World events verified' in text, log
    assert 'Event lifecycle verified' in text and 'Event combat verified' in text, log
    for name in ('region','DIM3/region','DIM4/region'):
        assert any((run/'world'/name).glob('*.mca')), name
    print('Verified reload='+reload, flush=True)
