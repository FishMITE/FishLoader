"""Join a disposable dedicated server directly in a custom dimension."""
from highway_live import BASE, launch, finish
import json
import sys
import pathlib
import socket
import tempfile
import time

run = pathlib.Path(tempfile.mkdtemp(prefix='login-',dir=BASE))
print(run,flush=True)
with socket.socket() as sock:
    sock.bind(('127.0.0.1',0))
    port = sock.getsockname()[1]
player = run/'server0/world/players/LampProbe.dat'
for attempt in range(1 if "--reload-only" in sys.argv else 4):
    (run/'stop').unlink(missing_ok=True)
    if attempt==1:
        saved = player.read_bytes()
        (run/"restart").touch()
        for i in range(3):
            (run/f"seen-{i}").rename(run/f"done-{i}")
    if attempt==2:
        (run/'missing').touch()
        player.write_bytes(saved)
    if attempt==3:
        (run/'recover').touch()
    extra = ['-Dfish.dimensions.recoverPlayer=LampProbe'] if attempt==3 else []
    server, log = launch('server',run,port,min(1,attempt),fixture='dimensions',extra=extra)
    observer = None
    try:
        for _ in range(120):
            if 'Done (' in log.read_text(errors='replace'):
                break
            if server.poll() is not None:
                raise RuntimeError(log)
            time.sleep(.5)
        else:
            raise TimeoutError(log)
        if attempt==0:
            observer, observer_log = launch('client',run,port,4,fixture='dimensions',
                                             extra=['-Dprobe.observer=true'],username='BasinProbe')
            for _ in range(100):
                if (run/'observer-ready').exists():
                    break
                if observer.poll() is not None:
                    raise RuntimeError(observer_log)
                time.sleep(.5)
            else:
                raise TimeoutError(observer_log)
        client, output = launch('client',run,port,attempt,fixture='dimensions')
        try:
            for _ in range(120):
                if server.poll() is not None or client.poll() is not None or "unexpected exception" in log.read_text(errors="replace"):
                    break
                time.sleep(.5)
            expected = ['Dimension login verified','Dimension login verified','Refusal verified','Recovery verified'][attempt]
            if attempt == 0 and 'Data map sync verified' not in output.read_text(errors='replace'):
                raise RuntimeError(output)
            if attempt == 0 and 'HUD events verified' not in output.read_text(errors='replace'):
                raise RuntimeError(output)
            if client.poll()!=0 or expected not in output.read_text(errors='replace'):
                raise RuntimeError(output)
            if observer is not None:
                if observer.wait(10)!=0 or 'Isolation verified' not in observer_log.read_text(errors='replace'):
                    raise RuntimeError(observer_log)
            trace = log.read_text(errors='replace')
            if attempt == 0:
                for peer in (output, observer_log):
                    if 'Menu round trip verified' not in peer.read_text(errors='replace'):
                        raise RuntimeError(peer)
                    if peer.read_text(errors='replace').count('Remote world registry verified') < 2:
                        raise RuntimeError(peer)
                    if 'Remote config verified' not in peer.read_text(errors='replace'):
                        raise RuntimeError(peer)
                    if 'Remote recipe verified' not in peer.read_text(errors='replace'):
                        raise RuntimeError(peer)
                if list(run.glob('client*/config/dimension_live-synced.json')):
                    raise RuntimeError("Server settings persisted on client")
                reports = run / 'server0/debug/payload'
                channels = json.loads((reports / 'channels.json').read_text())
                connections = json.loads((reports / 'connections.json').read_text())
                owners = {c['owner'] for c in channels if c['id'].endswith(':notice')}
                if owners != {'payload_peer', 'dimension_live'}:
                    raise RuntimeError(reports)
                key = 'PLAY payload_peer:notice'
                lamp, basin = connections['LampProbe'], connections['BasinProbe']
                if key not in lamp['enabled'] or key in basin['enabled'] or lamp['traffic'][key+' sent'] != 1:
                    raise RuntimeError(reports)
                if lamp['traffic']['CONFIGURATION dimension_live:payload_round_trip received'] != 2:
                    raise RuntimeError(reports)
                if 'Optional payload verified' not in output.read_text(errors='replace'):
                    raise RuntimeError(output)
                if json.loads((reports / 'failures.json').read_text()):
                    raise RuntimeError(reports)
                print('Payload coexistence and diagnostics verified', flush=True)
            if attempt==0 and 'Player interactions verified' not in trace:
                raise RuntimeError(log)
            if attempt>0 and 'Restored dimension from player data' not in trace:
                raise RuntimeError(log)
            if 'updateSkylight_do' in trace or 'AssertionError' in trace:
                raise RuntimeError(log)
            print(expected,attempt,flush=True)
        finally:
            if client.poll() is None:
                client.terminate()
            finish(client)
    finally:
        if observer is not None and observer.poll() is None:
            observer.terminate()
            finish(observer)
        if server.poll() is None:
            (run/'stop').touch()
        finish(server)
        log.rename(run/f"server-{attempt}.log")
        log = run/f"server-{attempt}.log"
    if server.returncode!=0 or 'ConcurrentModificationException' in log.read_text(errors='replace'):
        raise RuntimeError(log)
    if attempt==2 and player.read_bytes()!=saved:
        raise RuntimeError('Refused login changed player data')
