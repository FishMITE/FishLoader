"""Run after :prepareHighwayLive. Uses only a new loopback world under build/."""
import os
import pathlib
import socket
import subprocess
import sys
import tempfile
import time

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = ROOT / 'build/benchmark/highway-live'


def launch(side, run, port, attempt=0, fixture="live", extra=(), username="LampProbe"):
    reload_world = side == 'server' and attempt == 1
    folder = run / (side + str(0 if reload_world else attempt))
    folder.mkdir(exist_ok=reload_world)
    mods = [ROOT / 'tests/mods' / fixture]
    if fixture == 'dimensions':
        mods.append(ROOT / 'tests/mods/payload-peer')
    args = ['java', '-Xmx2G', '-Djava.awt.headless=true', '-Dfabric.development=true',
            '-Dminecraft.client.jar=' + (BASE / 'game.path').read_text(),
            '-Dfabric.addMods=' + os.pathsep.join(map(str, mods)), '-Dprobe.liveDir=' + str(run),
            '-cp', (BASE / (side + '.cp')).read_text()]
    args.extend(extra)
    if side == 'server':
        if reload_world:
            args += ['-Dprobe.reverse=true', '-Dprobe.reload=true']
        (folder / 'server.properties').write_text(
            f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nview-distance=3\ngamemode=1\nlevel-seed=196\n')
        args += ['net.xiaoyu233.fml.relaunch.server.Main', 'nogui']
    else:
        (folder / 'options.txt').write_text('music:0.0\nsound:0.0\nviewDistance:3\nlang:en_US\n')
        if sys.platform == 'darwin':
            args.append('-XstartOnFirstThread')
        args += ['--enable-native-access=ALL-UNNAMED', '-Dprobe.reverse=true', '-Dfish.renderer=opengl',
                 'net.xiaoyu233.fml.relaunch.client.Main', '--version', '1.6.4', '--gameDir', str(folder),
                 '--assetsDir', (BASE / 'assets.path').read_text(), '--accessToken', '0', '--userProperties', '{}',
                 '--username', username, '--session', 'a.a.a.a', '--server', '127.0.0.1', '--port', str(port)]
    log = folder / ('reload.log' if reload_world else 'launch.log')
    with log.open('w') as out:
        return subprocess.Popen(args, cwd=folder, stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL), log


def finish(process):
    try:
        process.wait(10)
    except subprocess.TimeoutExpired:
        process.kill()
        process.wait()


def main():
    run = pathlib.Path(tempfile.mkdtemp(dir=BASE))
    print(run, flush=True)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    for restart, attempts in enumerate(((0, 1), (2,))):
        server, log = launch('server', run, port, restart)
        try:
            for _ in range(120):
                if 'Done (' in log.read_text(errors='replace'):
                    break
                if server.poll() is not None:
                    raise RuntimeError(log)
                time.sleep(.5)
            else:
                raise TimeoutError(log)
            for attempt in attempts:
                client, output = launch('client', run, port, attempt,
                                        extra=['-Dprobe.legacyPayload=true'] if attempt == 1 else [])
                try:
                    for _ in range(150):
                        if server.poll() is not None:
                            raise RuntimeError(log)
                        if client.poll() is not None:
                            break
                        time.sleep(.5)
                    code = client.wait(1)
                    trace = output.read_text(errors='replace')
                    required = ['Live lamp verified', 'Live components verified']
                    if attempt == 1:
                        required.append('Live legacy payload fallback verified')
                    if attempt == 0:
                        required.append('Live split components verified')
                    if code or any(msg not in trace for msg in required) or 'Block: invalid metadata' in trace:
                        raise RuntimeError(output)
                finally:
                    finish(client)
                print('\n'.join(line for line in trace.splitlines() if 'Live ' in line), flush=True)
                time.sleep(3)
        finally:
            (run / 'stop').touch()
            finish(server)
        markers = ('seen', 'colored', 'picked', 'placed', 'sampled', 'initial-components', 'updated-components')
        trace = log.read_text(errors='replace')
        if server.returncode or not all((run / marker).exists() for marker in markers):
            raise RuntimeError(log)
        if restart and ('Live reload verified' not in trace or 'Live persisted components verified' not in trace):
            raise RuntimeError(log)
        world = run / 'server0/world'
        if not (world / 'level.dat').is_file() or (world / 'fish-dimensions.tsv').exists():
            raise RuntimeError(f'Unexpected legacy save layout: {world}')
        print('\n'.join(line for line in trace.splitlines() if 'Live ' in line), flush=True)
        (run / 'stop').unlink()
    print('Live sync, reconnect and reload verified')


if __name__ == '__main__':
    main()
