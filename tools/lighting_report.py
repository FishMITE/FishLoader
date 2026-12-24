"""Compare paired cinematic terrain benchmarks without network access."""
import argparse
import base64
import csv
from html import escape
import json
from pathlib import Path
import re
import statistics
import struct

RECOVERY_MODES = ("fish.rt.deepBounce", "fish.rt.fastProbes", "fish.rt.subcellProbes", "fish.rt.adaptiveProbes")
PROBE_MODES = ("fish.rt.thirdBounce", *RECOVERY_MODES)
SHOTS = {
    "alcove": ("天窗", "红蓝互换", "封顶", "重开", "移除搁板"),
    "cornell": ("天窗", "红蓝互换", "封顶", "重开", "正午"),
    "window": ("亮灯", "熄灯", "恢复", "加墙", "拆墙"),
    "cabin": ("九盏火把", "移除中央火把", "恢复", "加墙", "拆墙"),
    "mine": ("熔岩", "移除", "恢复", "加墙", "拆墙"),
}


def recording(folder, key, sequence=False):
    profile = (folder / "profile.txt").read_text(encoding="utf8")
    run = (folder / "run.txt").read_text(encoding="utf8")
    route = re.search(r"Route (\w+),", profile).group(1)
    if route not in SHOTS or 'fish.rt.mode:cinematic' not in run:
        raise ValueError(f"Expected a cinematic run for {', '.join(SHOTS)} in {folder}")
    enabled = key + ":true" in run
    if sequence or key != "fish.rt.skyTransport":
        log = (folder / "logs" / "latest.log").read_text(encoding="utf8")
    if key in PROBE_MODES:
        flag = key.split(".")[-1]
        active = set(re.findall(r"probes=(true|false) .*?" + flag + r"=(true|false)", log))
        if flag == "deepBounce" and ("fish.rt.thirdBounce:true" not in run
                                      or set(re.findall(r"thirdBounce=(true|false)", log)) != {"true"}):
            raise ValueError(f"Expected third bounce on both sides in {folder}")
        if flag in ("subcellProbes", "adaptiveProbes") and "probes=true nearProbes=true nearAO=true" not in log:
            raise ValueError(f"Expected two probe levels with near occlusion in {folder}")
        if flag == "adaptiveProbes" and ("fish.rt.subcellProbes:true" not in run
                                         or set(re.findall(r"subcellProbes=(true|false)", log)) != {"true"}):
            raise ValueError(f"Expected four near sites per face in {folder}")
        if ("fish.rt.skyTransport:true" not in run or "skyTransport=true" not in log
                or (flag == "thirdBounce" and "fish.rt.secondBounce:false" in run)
                or key + ":" + str(enabled).lower() not in run
                or active != {("true", str(enabled).lower())}):
            raise ValueError(f"Expected sky transport, probes and matching {flag} in {folder}")
    if key == "fish.rt.splitDenoise":
        active = set(re.findall(r"skyTransport=(true|false) splitDenoise=(true|false)", log))
        if active != {("true", str(enabled).lower())}:
            raise ValueError(f"Expected sky transport and matching split denoiser in {folder}")
    if key in ("fish.rt.nearProbes", "fish.rt.nearAO"):
        active = ("probes=true nearProbes=true nearAO=" if key == "fish.rt.nearAO"
                  else "probes=true nearProbes=") + str(enabled).lower()
        if "fish.rt.skyTransport:true" not in run or active not in log:
            raise ValueError(f"Expected sky transport with {active} in {folder}")
    size = re.search(r"Framebuffer (\d+)x(\d+),", profile).groups()
    recovery = "probe.recoveryFrames:true" in run
    shots = SHOTS[route]
    dimensions = size
    if recovery:
        if route not in ("alcove", "cornell") or "probe.fixedExposure:true" not in run:
            raise ValueError(f"Expected a fixed exposure recovery run in {folder}")
        dimensions = str(min(1000, int(size[0]))), str(min(600, int(size[1])))
        frames = (1, 2, 8, 24, 88)
        shots = [f"换色后第 {n} 帧" for n in frames]
    paths = [] if sequence else sorted((folder / "screenshots").glob("*.png"))
    if not sequence and len(paths) != 5:
        raise ValueError(f"Expected five screenshots in {folder}")
    if recovery and not sequence and [p.name for p in paths] != [f"recovery-{n:02d}.png" for n in frames]:
        raise ValueError(f"Unexpected recovery frames in {folder}")
    images = []
    for path in paths:
        data = path.read_bytes()
        w, h = struct.unpack(">II", data[16:24])
        if (str(w), str(h)) != dimensions:
            raise ValueError(f"Unexpected dimensions for {path}")
        images.append("data:image/png;base64," + base64.b64encode(data).decode("ascii"))
    metrics = []
    for pattern in (r"Run 1 capped .*? GPU", "Cinematic trace GPU", "Cinematic relight GPU"):
        match = re.search(pattern + r" ([\d.]+)/([\d.]+)/", profile)
        if not match:
            raise ValueError(f"Missing GPU timings for {folder}")
        metrics.append(" / ".join(match.groups()))
    config = re.sub(re.escape(key) + r":(true|false),? *", "", run)
    result = dict(route=route, shots=shots, recovery=recovery, images=images, metrics=metrics, name=folder.name,
                  enabled=enabled, config=(config, size))
    if sequence or key in PROBE_MODES:
        if "rejected terrain samples 0" not in profile:
            raise ValueError(f"Missing or rejected terrain samples in {folder}")
        result["config"] += (tuple(profile.splitlines()[:5]),)
    if sequence:
        if "probe.lightSequence:true" not in run:
            raise ValueError(f"Expected a local lighting sequence in {folder}")
        result["still"] = series(log, ("Alcove" if route == "alcove" else route) + " still", range(265, 328), folder)
        result["fixed"] = "probe.fixedExposure:true" in run
        read_turns(result, "Lighting", log, folder)
        if (key in RECOVERY_MODES and result["fixed"]
                and route in ("alcove", "cornell")):
            read_recovery(result, log, folder)
        if route == "mine" and "Outside pool " in log:
            result["outside"] = {}
            read_turns(result["outside"], "Outside pool", log, folder)
    return result


def read_recovery(data, log, folder):
    errors = re.findall(r"Recovery edit (\d+) MAE ([\d.]+) dark ([\d.]+) pixels (\d+)", log)
    loops = re.findall(r"Recovery frame (\d+) loop (\d+)", log)
    for records in (errors, loops):
        if [int(r[0]) for r in records] != list(range(1, 25)):
            raise ValueError(f"Incomplete or duplicate recovery frames in {folder}")
    counts = {int(r[3]) for r in errors}
    ids = [int(r[1]) for r in loops]
    if len(counts) != 1 or min(counts) <= 0 or len(set(ids)) != len(ids):
        raise ValueError(f"Invalid dark mask or scene loops in {folder}")
    data["darkPixels"] = counts.pop()
    data["edit"] = [float(r[1]) for r in errors]
    data["dark"] = [float(r[2]) for r in errors]
    times = {}
    with (folder / "trace.csv").open(encoding="utf8") as stream:
        for row in csv.DictReader(stream):
            loop = int(row["scene_loop"])
            if loop in ids:
                if loop in times or int(row["trace_gpu_ns"]) <= 0:
                    raise ValueError(f"Invalid edit timing for loop {loop} in {folder}")
                times[loop] = int(row["trace_gpu_ns"]) / 1e6
    if len(times) != len(ids):
        raise ValueError(f"Missing edit timings in {folder}")
    data["trace"] = [times[i] for i in ids]


def read_turns(data, prefix, log, folder):
    for start in (192, 550):
        data[start] = series(log, f"{prefix} {start} return", range(1, 13), folder)
        stationary = re.findall(rf"{prefix} {start} stationary MAE ([\d.]+)", log)
        if len(stationary) != 1:
            raise ValueError(f"Missing or repeated static measurement in {folder}")
        data[f"static{start}"] = float(stationary[0])


def series(log, prefix, frames, folder):
    points = re.findall(re.escape(prefix) + r" (\d+) MAE ([\d.]+)", log)
    if [int(i) for i, _ in points] != list(frames):
        raise ValueError(f"Missing or repeated frames for {prefix} in {folder}")
    return [float(v) for _, v in points]


def chart(pair, key, title):
    peak = max(.0001, *(max(run[key]) for run in pair))
    lines = []
    for run, color in zip(pair, ("#f4bc78", "#80eac5")):
        data = run[key]
        points = " ".join(f"{i*480/(len(data)-1):.2f},{116-v/peak*104:.2f}" for i, v in enumerate(data))
        lines.append(f'<polyline stroke="{color}" points="{points}" fill="none" stroke-width="2.5"/>')
    first, last = (265, 327) if key == "still" else (1, len(pair[0][key]))
    return f"""<div><h3>{title}</h3>
<svg viewBox="-5 0 555 145" role="img" aria-label="{title}，两组共用纵轴刻度">
<path d="M0 12H480 M0 64H480 M0 116H480" stroke="#435860" />
{''.join(lines)}
<g fill="#b4c5c8" font-size="14"><text x="490" y="17">{peak:.4f}</text>
<text x="490" y="121">0</text><text y="140">第 {first} 帧</text>
<text x="480" y="140" text-anchor="end">第 {last} 帧</text></g></svg></div>"""


def outside_report(a, b, labels):
    if "outside" not in a and "outside" not in b:
        return ""
    if "outside" not in a or "outside" not in b:
        raise ValueError("Only one recording contains the outside-pool measurement")
    pair = a["outside"], b["outside"]
    rows = []
    for name, data in zip(labels, pair):
        values = []
        for start in (192, 550):
            burst = data[start]
            values.extend([data[f"static{start}"], burst[0], statistics.mean(burst), burst[-1]])
        cells = "".join(f"<td>{v:.4f}</td>" for v in values)
        rows.append(f"<tr><th>{name}</th>{cells}</tr>")
    return f"""<h3>池外受光区域</h3>
<p>从中央读数中扣除覆盖熔岩动画的固定矩形。两次转回均列出 12 帧均值，保留上方包含动画的完整读数。</p>
<div class="scroll"><table><thead><tr><th>方案</th><th>首次静止</th><th>转回首帧</th><th>均值</th><th>第 12 帧</th>
<th>拆墙后静止</th><th>转回首帧</th><th>均值</th><th>第 12 帧</th></tr></thead><tbody>{''.join(rows)}</tbody></table></div>
<div class="plots">{chart(pair, 192, "首次转回 · 池外")}{chart(pair, 550, "拆墙后转回 · 池外")}</div>"""


def recovery_report(pair, labels):
    if "edit" not in pair[0]:
        return ""
    rows = []
    for run, name in zip(pair, labels):
        cells = [statistics.mean(run[key][start:start + 8]) for key in ("edit", "dark") for start in (0, 8, 16)]
        cells.extend([statistics.mean(run["trace"][:8]), max(run["trace"])])
        values = "".join(f"<td>{v:.3f}</td>" for v in cells)
        rows.append(f"<tr><th>{name}</th>{values}<td>{run['darkPixels']:,}</td></tr>")
    plots = "".join(chart(pair, key, title) for key, title in (
        ("edit", "中央区域亮度误差"), ("dark", "暗部亮度误差"), ("trace", "追踪与过滤 GPU 毫秒")))
    return f"""<h3>固定机位换色后的 24 帧</h3>
<p>每组用第 316 至 327 帧平均亮度作参考，暗部为该组参考亮度低于 64 的像素。表中按每 8 帧取均值。
追踪计时来自换色时的 GPU 时间戳，峰值取全部 24 帧。</p>
<div class="scroll"><table><thead><tr><th>方案</th><th>1–8</th><th>9–16</th><th>17–24</th>
<th>暗部 1–8</th><th>暗部 9–16</th><th>暗部 17–24</th><th>前 8 帧 ms</th><th>峰值 ms</th><th>暗部像素</th>
</tr></thead><tbody>{''.join(rows)}</tbody></table></div><div class="plots">{plots}</div>"""


def sequence_report(scenes, notes, heading, labels):
    sections = []
    for (a, b), note in zip(scenes, notes):
        name = {"mine": "熔岩矿洞", "cabin": "火把木屋", "window": "窗户",
                "alcove": "低矮夹层", "cornell": "红蓝房间"}[a["route"]]
        edit = {"alcove": "恢复搁板后", "cornell": "还原日照后"}.get(a["route"], "拆墙后")
        rows = []
        for run in (a, b):
            errors = sorted(run["still"])
            values = (run["static192"], statistics.mean(run[192]), run[192][-1],
                      statistics.mean(errors), errors[31], errors[59], errors[-1],
                      run["static550"], statistics.mean(run[550]), run[550][-1])
            cells = "".join(f"<td>{v:.4f}</td>" for v in values)
            label = labels[run["enabled"]]
            rows.append(f'<tr><th>{label}</th>{cells}<td>{run["metrics"][0]}</td></tr>')
        plots = "".join(chart((a, b), key, title) for key, title in (
            (192, "首次转回"), ("still", SHOTS[a["route"]][1] + "后静止"), (550, edit + "转回")))
        exposure = "固定曝光 ×1" if a["fixed"] else "自动曝光"
        note = "　".join(filter(None, (note, a.get("warmup"))))
        sections.append(f"""<section><h2>{name} · {exposure} · {'×'.join(a['config'][1])}</h2><p>{escape(note)}</p>
<div class="scroll"><table><thead><tr><th>方案</th><th>首次静止</th><th>转回均值</th><th>第 12 帧</th>
<th>编辑后均值</th><th>P50</th><th>P95</th><th>峰值</th><th>{edit}静止</th><th>再转回均值</th><th>第 12 帧</th>
<th>GPU 毫秒 P50 / P95</th></tr></thead><tbody>{''.join(rows)}</tbody></table></div>
<div class="plots">{plots}</div>{outside_report(a, b, labels)}{recovery_report((a, b), labels)}
<small>{escape(a['name'])}　/　{escape(b['name'])}</small></section>""")
    header = """<!doctype html><html lang="zh-CN"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>TITLE · 帧差</title><style>
body{margin:3vw auto;width:94%;max-width:1360px;background:#11191c;color:#eef5f4;font:16px/1.65 system-ui}
h1{font-size:clamp(22px,3vw,34px)}h2{font-size:21px}h3{font-size:16px}
p,small{color:#b4c5c8;overflow-wrap:anywhere}
section{border-top:1px solid #46626a;margin-top:2em}
.scroll{overflow:auto}table{width:100%;text-align:right;font-variant-numeric:tabular-nums;white-space:nowrap}
td,th{border-bottom:1px solid #30464d;padding:.5em}th:first-child{text-align:left}
b,tbody tr:first-child th{color:#f4bc78}strong,tbody tr:last-child th{color:#80eac5}
.plots{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(340px,100%),1fr));gap:1.5em}
svg{width:100%}</style><h1>TITLE与转向恢复</h1>
<b>━ LEFT_LABEL</b>　　 <strong>━ RIGHT_LABEL</strong>
<p>数值为画面中央区域的 8 位亮度平均绝对差，越低表示变化越小。每张图独立定标。静止时对比相邻帧，两次转向前各采 12 帧，编辑后采 64 帧。</p>
<p>镜头转动 65° 后回到原位，逐帧对比转动前 12 帧的均值。曝光、动画和区块更新也会影响结果。每组各运行一次，整帧 GPU 计时在采样结束后进行。</p>
"""
    header = header.replace("TITLE", heading).replace("LEFT_LABEL", labels[0]).replace("RIGHT_LABEL", labels[1])
    return header + "".join(sections) + "</html>"


def stability(folders):
    """Compare three groups of runs while keeping the fixture and camera fixed."""
    if len({folder.resolve() for folder in folders}) != len(folders):
        raise ValueError("Expected distinct runs for the three stability groups")
    rows = []
    config = None
    for i, name in enumerate(("修复前 · 双层", "修复后 · 双层", "修复后 · 双层与近场遮蔽")):
        runs = []
        for folder in folders[i::3]:
            run = (folder / "run.txt").read_text(encoding="utf8")
            log = (folder / "logs/latest.log").read_text(encoding="utf8")
            profile = (folder / "profile.txt").read_text(encoding="utf8")
            size = re.search(r"Framebuffer (\d+x\d+),", profile).group(1)
            settings = re.sub(r"fish\.rt\.nearAO:(true|false)", "", run), size
            if config is None:
                config = settings
            active = "probes=true nearProbes=true nearAO=" + str(i == 2).lower()
            if (config != settings or "probe.route:alcove" not in run or "probe.lightSequence:true" not in run
                    or active not in log):
                raise ValueError(f"Unexpected alcove sequence settings for {folder}")
            pairs = re.findall(r"Alcove still (\d+) MAE ([\d.]+)", log)
            if [int(frame) for frame, _ in pairs] != list(range(265, 328)):
                raise ValueError(f"Missing stationary frames in {folder}")
            errors = sorted(float(value) for _, value in pairs)
            runs.append((statistics.mean(errors), errors[31], errors[59], errors[-1]))
        values = "".join(f"<td>{statistics.median(col):.3f}</td>" for col in zip(*runs))
        rows.append(f"<tr><td>{name}</td>{values}</tr>")
    return f"""<h2>低矮夹层 · 静止画面</h2>
<p>截图的左右两档均已修复区段刷新。另在换色后的第 264 至 327 帧采样，统计画面中心相邻帧的亮度平均绝对差，越低越稳定。各列取 {len(folders)//3} 轮中位数。</p>
<table><thead><tr><th>8 位亮度差</th><th>均值</th><th>P50</th><th>P95</th><th>峰值</th></tr></thead>
<tbody>{''.join(rows)}</tbody></table>"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folders", nargs="+", type=Path, help="Pairs of disabled and enabled runs")
    parser.add_argument("-o", "--output", required=True, type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--near-probes", action="store_true", help="Compare near probes with sky transport enabled")
    mode.add_argument("--near-ao", action="store_true", help="Compare near-field occlusion with both probe levels")
    mode.add_argument("--deep-bounce", action="store_true", help="Compare three segments and longer diffuse paths")
    mode.add_argument("--adaptive-probes", action="store_true", help="Compare fixed and adaptive near updates")
    mode.add_argument("--subcell-probes", action="store_true", help="Compare one and four near sites per face")
    mode.add_argument("--fast-probes", action="store_true", help="Compare probe warm-up after scene edits")
    mode.add_argument("--third-bounce", action="store_true", help="Compare two and three probe segments")
    mode.add_argument("--split-denoise", action="store_true", help="Compare separate local and indirect histories")
    parser.add_argument("--sequence", action="store_true", help="Use continuous readbacks instead of screenshots")
    parser.add_argument("--note", action="append", help="One annotation per sequence pair, in order")
    parser.add_argument("--stability", type=Path, nargs=3, action="append",
                        metavar=("ORIGINAL", "FIXED", "AO"), help="Add one triplet of alcove sequence runs")
    args = parser.parse_args()
    if args.note and (not args.sequence or len(args.note) * 2 != len(args.folders)):
        parser.error("Pass one --note per sequence pair")
    if args.stability and not args.near_ao:
        parser.error("--stability requires --near-ao")
    if args.deep_bounce:
        key, title, left, right = "fish.rt.deepBounce", "H11.10 长路径间接光", "三段追踪", "长路径追踪"
    elif args.adaptive_probes:
        key, title, left, right = "fish.rt.adaptiveProbes", "H11.9 自适应探针采样", "每帧更新", "自适应更新"
    elif args.subcell_probes:
        key, title, left, right = "fish.rt.subcellProbes", "H11.8 半格间距探针", "每面一点", "每面四点"
    elif args.fast_probes:
        key, title, left, right = "fish.rt.fastProbes", "H11.7 探针预热", "常规预热", "快速预热"
    elif args.third_bounce:
        key, title, left, right = "fish.rt.thirdBounce", "H11.6 三次漫反射追踪", "两段追踪", "三段追踪"
    elif args.split_denoise:
        key, title, left, right = "fish.rt.splitDenoise", "H11.5 多通道时空降噪", "共用历史", "分通道降噪"
    elif args.near_ao:
        key, title, left, right = "fish.rt.nearAO", "H11.4 近场遮蔽与插值", "H11.3 双层探针", "H11.4 近场遮蔽"
    elif args.near_probes:
        key, title, left, right = "fish.rt.nearProbes", "H11.3 近景探针", "两格探针", "双层探针"
    else:
        key, title, left, right = "fish.rt.skyTransport", "H11 天空光与彩色反弹", "原版 Cinematic", "H11"
    if args.sequence and not (args.split_denoise or key in PROBE_MODES):
        parser.error("--sequence requires --split-denoise, --third-bounce, --fast-probes, "
                     "--subcell-probes, --adaptive-probes or --deep-bounce")
    if len(args.folders) % 2:
        parser.error("Pass two folders per scene")
    scenes = []
    for a, b in zip(args.folders[::2], args.folders[1::2]):
        before, after = recording(a, key, args.sequence), recording(b, key, args.sequence)
        if before["config"] != after["config"] or before["route"] != after["route"]:
            parser.error(f"Pair has different settings or dimensions: {a}, {b}")
        if before["enabled"] or not after["enabled"]:
            parser.error(f"Pass {key}=false first and {key}=true second")
        if args.adaptive_probes and before["recovery"]:
            # The schedule starts after 32 batches. Surface differences already
            # present at warm-up must be visible in both kinds of comparison.
            different = []
            for frame in (1, 2, 8):
                path = Path("screenshots") / f"recovery-{frame:02d}.png"
                if (a / path).read_bytes() != (b / path).read_bytes():
                    different.append(str(frame))
            before["warmup"] = ("换色后第 " + "、".join(different) + " 帧的截图已不同，恢复误差也可能受起始画面影响。"
                                if different else "换色后第 1、2、8 帧的截图文件完全一致。")
        scenes.append([before, after])
    if args.sequence:
        page = sequence_report(scenes, args.note or [""] * len(scenes), title, (left, right))
        args.output.write_text(page, encoding="utf8")
        return
    page = PAGE.replace("TITLE", title).replace("LEFT_LABEL", left).replace("RIGHT_LABEL", right)
    summary = stability([folder for group in args.stability for folder in group]) if args.stability else ""
    index = "4" if args.subcell_probes or args.adaptive_probes or args.deep_bounce else "2"
    page = page.replace("STABILITY", summary).replace("RECOVERY_INDEX", index)
    args.output.write_text(page.replace("RECORDINGS", json.dumps(scenes).replace("<", r"\u003c")), encoding="utf8")


PAGE = """<!doctype html>
<html lang="zh-CN"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>FishLoader · TITLE</title>
<style>
body{margin:2vw auto;width:94%;max-width:1520px;background:#11191c;color:#eef5f4;font:15px/1.6 system-ui}
h1{font-size:clamp(20px,3vw,32px);margin:0}p,small{color:#b4c5c8}
select,button{font:inherit;padding:.35em 1em;border:1px solid #46626a;border-radius:.5em;color:inherit;background:#203136}
header{display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin:1em 0}
figure{margin:0;position:relative}img{width:100%;display:block}#after,#bar{position:absolute;inset:0}
#bar{background:#e4ffed;width:2px;left:50%}
figure{cursor:crosshair}output{display:block;font-variant-numeric:tabular-nums;color:#92eecf}
input{width:100%;accent-color:#92eecf;margin:10px 0}table{width:100%;text-align:left;font-variant-numeric:tabular-nums}
td,th{border-bottom:1px solid #30464d;padding:.5em}small{overflow-wrap:anywhere}
</style>
<h1>FishLoader　TITLE</h1>
<header><select id="route" aria-label="场景"></select><select id="shot" aria-label="时刻"></select>
<button id="old">LEFT_LABEL</button><button id="both">左右对照</button><button id="now">RIGHT_LABEL</button></header>
<figure><img id="before" alt="LEFT_LABEL"><img id="after" alt="RIGHT_LABEL"><div id="bar"></div></figure>
<input type="range" id="slider" aria-label="左侧原画占比" min="0" max="100" value="50">
<output id="pixel">移动指针或轻点画面，对比相同像素的 RGB 值。</output>
<table><thead><tr><th>GPU 毫秒 · P50 / P95</th><th>整帧</th><th>追踪与过滤</th><th>重照明</th></tr></thead><tbody id="timing"></tbody></table>
<p id="description"></p>
<small id="names"></small>
STABILITY
<script>
const scenes=RECORDINGS;
const el=id=>document.getElementById(id);
const route=el('route'), shot=el('shot'), slider=el('slider');
function split(value){
  slider.value=value;
  el('after').style.clipPath='inset(0 0 0 '+value+'%)';
  el('bar').style.left=value+'%';
}
const pixel=el('pixel'), hint=pixel.textContent;
const canvas=document.createElement('canvas');
canvas.width=canvas.height=1;
const ctx=canvas.getContext('2d',{willReadFrequently:true});
function inspect(e){
  const a=el('before'), b=el('after');
  if(!a.complete || !b.complete || !a.naturalWidth || !b.naturalWidth)return;
  const box=a.getBoundingClientRect();
  const x=Math.floor((e.clientX-box.left)*a.naturalWidth/box.width);
  const y=Math.floor((e.clientY-box.top)*a.naturalHeight/box.height);
  if(x<0 || y<0 || x>=a.naturalWidth || y>=a.naturalHeight)return;
  function rgb(img){
    ctx.drawImage(img,x,y,1,1,0,0,1,1);
    return ctx.getImageData(0,0,1,1).data.slice(0,3).join(', ');
  }
  pixel.textContent='('+x+', '+y+')　LEFT_LABEL　RGB ('+rgb(a)+')　RIGHT_LABEL　RGB ('+rgb(b)+')';
}
el('before').parentElement.onpointerdown=inspect;
el('before').parentElement.onpointermove=inspect;
function show(){
  pixel.textContent=hint;
  const [a,b]=scenes[route.value];
  el('before').src=a.images[shot.value];
  el('after').src=b.images[shot.value];
}
function choose(){
  const pair=scenes[route.value];
  el('description').textContent=pair[0].recovery
    ? '固定曝光 ×1，显示换色后画面中央区域。第 88 帧供目视参考。表中计时来自预热后的固定场景，换色时的开销见帧差报告。'
      + (pair[0].warmup || '')
    : '滑动分隔线比较同机位截图。截图采自预热阶段，自动曝光会变化。计时覆盖预热后的固定场景。';
  shot.replaceChildren(...pair[0].shots.map((s,i)=>new Option(s,i)));
  if(pair[0].recovery)shot.value=RECOVERY_INDEX;
  el('timing').replaceChildren();
  pair.forEach(run=>{
    const row=el('timing').insertRow();
    for(const value of [run.enabled?'RIGHT_LABEL':'LEFT_LABEL',...run.metrics])row.insertCell().textContent=value;
  });
  el('names').textContent=pair.map(s=>s.name).join('　/　');
  show();
}
scenes.forEach(([a],i)=>route.add(new Option(({alcove:'低矮夹层',cornell:'红蓝房间',window:'窗户',mine:'矿洞',cabin:'火把木屋'})[a.route],i)));
route.onchange=choose;
shot.onchange=show;
slider.oninput=()=>split(slider.value);
el('old').onclick=()=>split(100);
el('both').onclick=()=>split(50);
el('now').onclick=()=>split(0);
choose();
split(50);
</script></html>"""


if __name__ == "__main__":
    main()
