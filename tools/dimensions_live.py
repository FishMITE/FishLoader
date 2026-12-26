"""After prepareHighwayLive, create and reopen an isolated R196 save on loopback."""
from pathlib import Path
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
            '-Dfabric.addMods=' + str(root/'tests/mods/dimensions'), '-Dprobe.reload=' + reload,
            '-cp', (base/'server.cp').read_text(), 'net.xiaoyu233.fml.relaunch.server.Main', 'nogui'],
            cwd=run, stdout=output, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, timeout=120)
    text = log.read_text(errors='replace')
    if result.returncode or '/ERROR]' in text or 'Dimension probe verified reload='+reload not in text:
        raise SystemExit(f'Dimension probe failed, see {log}')
    assert 'World events verified' in text, log
    assert 'Event lifecycle verified' in text and 'Event combat verified' in text, log
    for name in ('region','DIM3/region','DIM4/region'):
        assert any((run/'world'/name).glob('*.mca')), name
    print('Verified reload='+reload, flush=True)
