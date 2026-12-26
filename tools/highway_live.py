"""Run after :prepareHighwayLive. Uses only a new loopback world under build/."""
import pathlib
import socket
import subprocess
import sys
import tempfile
import time

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = ROOT / 'build/benchmark/highway-live'


def launch(side, run, port, attempt=0):
    reload_world = side == 'server' and attempt == 1
    folder = run / (side + str(0 if reload_world else attempt))
    folder.mkdir(exist_ok=reload_world)
    args = ['java', '-Xmx2G', '-Djava.awt.headless=true', '-Dfabric.development=true',
            '-Dminecraft.client.jar=' + (BASE / 'game.path').read_text(),
            '-Dfabric.addMods=' + str(ROOT / 'tests/mods/live'), '-Dprobe.liveDir=' + str(run),
            '-cp', (BASE / (side + '.cp')).read_text()]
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
                 '--username', 'LampProbe', '--session', 'a.a.a.a', '--server', '127.0.0.1', '--port', str(port)]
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
    server, log = launch('server', run, port)
    try:
        for _ in range(120):
            if 'Done (' in log.read_text(errors='replace'):
                break
            if server.poll() is not None:
                raise RuntimeError(log)
            time.sleep(.5)
        else:
            raise TimeoutError(log)
        for attempt in range(2):
            client, output = launch('client', run, port, attempt)
            try:
                for _ in range(150):
                    if server.poll() is not None:
                        raise RuntimeError(log)
                    if client.poll() is not None:
                        break
                    time.sleep(.5)
                code = client.wait(1)
                trace = output.read_text(errors='replace')
                if code or 'Live lamp verified' not in trace or 'Block: invalid metadata' in trace:
                    raise RuntimeError(output)
            finally:
                finish(client)
            print('\n'.join(line for line in trace.splitlines() if 'Live ' in line), flush=True)
            time.sleep(3)
    finally:
        (run / 'stop').touch()
        finish(server)
    if server.returncode or not all((run / marker).exists() for marker in ('seen', 'colored', 'picked', 'placed', 'sampled')):
        raise RuntimeError(log)
    print('\n'.join(line for line in log.read_text(errors='replace').splitlines() if 'Live ' in line))
    (run / 'stop').unlink()
    server, reload_log = launch('server', run, port, 1)
    try:
        if server.wait(60) or 'Live reload verified' not in reload_log.read_text(errors='replace'):
            raise RuntimeError(reload_log)
    finally:
        finish(server)
    print('\n'.join(line for line in reload_log.read_text(errors='replace').splitlines() if 'Live ' in line))
    print('Live sync, reconnect and reload verified')


if __name__ == '__main__':
    main()
