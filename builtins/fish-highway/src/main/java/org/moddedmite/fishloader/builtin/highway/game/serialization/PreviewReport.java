package org.moddedmite.fishloader.builtin.highway.game.serialization;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Optional local inspection after registry freeze. No game world is opened by the report. */
public final class PreviewReport {
    private PreviewReport() {}

    private record Cell(int x, int y, int z, String name, String state, String tile) {
        Cell(WorldPreview.Placeholder block) {
            this(block.x(), block.y(), block.z(), block.name(),
                    block.meta() < 0 ? block.properties().toString() : "Meta " + block.meta(), block.tileType());
        }
    }

    public static void requested() {
        String path = System.getProperty("fish.highway.preview");
        if (path == null || path.isBlank()) return;
        var log = System.getLogger(PreviewReport.class.getName());
        try {
            Path report = write(Path.of(path), System.getProperty("fish.highway.previewChunk", ""));
            log.log(System.Logger.Level.INFO, "Fish Highway read-only preview: " + report);
        } catch (IOException | RuntimeException error) {
            log.log(System.Logger.Level.WARNING, "Cannot preview " + path, error);
        }
    }

    public static Path write(Path world, String chunk) throws IOException {
        var preview = WorldPreview.open(world);
        List<Cell> cells = List.of();
        if (!chunk.isBlank()) {
            String[] fields = chunk.split(",", -1);
            if (fields.length != 3) throw new IllegalArgumentException("Expected dimension,chunkX,chunkZ");
            cells = preview.chunk(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]), Integer.parseInt(fields[2]))
                    .stream().map(Cell::new).toList();
        }
        var gson = new Gson();
        String html = PAGE.formatted(gson.toJson(preview.missing()), gson.toJson(chunk), gson.toJson(cells));
        Path base = Path.of(System.getProperty("user.dir")).toRealPath();
        Path source = world.toRealPath();
        Path debug = base.resolve("debug");
        if (debug.startsWith(source) || (Files.exists(debug) && debug.toRealPath().startsWith(source)))
            throw new IOException("Report directory must be outside the world");
        Files.createDirectories(debug);
        Path output = Files.createTempFile(debug, "highway-preview-", ".html");
        return Files.writeString(output, html);
    }

    private static final String PAGE = """
            <!doctype html><html lang="zh-CN"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Fish Highway · 世界预览</title>
            <style>
            body{margin:4vw auto;padding:0 1rem;max-width:58rem;background:#10191c;color:#ecf3f2;font:16px/1.6 system-ui}
            h1{margin:.3em 0}small,summary{color:#80e0c8}summary,button,select{cursor:pointer}
            details{border-top:1px solid #395056;padding:.6rem}p{overflow-wrap:anywhere;color:#bad1d1}
            #map{display:grid;grid-template-columns:repeat(16,1fr);gap:2px;width:min(86vw,28rem);margin:1rem 0}
            #map>*{aspect-ratio:1;background:#26383e;border:0;border-radius:2px}
            #map button{background:#ffae66;color:#251508}button:focus,button:hover{outline:2px solid white}
            select{padding:.4rem}output{display:block;overflow-wrap:anywhere;color:#ffbe88}
            </style>
            <small>FISH HIGHWAY　/　只读预览</small><h1 id="title"></h1>
            <p>仅检查注册键和指定区块的方块记录。未验证背包、实体内容或整个世界能否加载。</p>
            <div id="groups"></div>
            <section id="slice" hidden><h2 id="coords"></h2>
            <div id="layers" hidden>高度 Y　<select id="height" aria-label="高度"></select>
            <p>橙色格表示缺失方块或方块实体。点击查看记录。向右为东，向下为南。</p>
            <output id="info" aria-live="polite"></output><div id="map"></div></div></section>
            <script>
            const missing=%s,chunk=%s,cells=%s,el=id=>document.getElementById(id);
            el('title').textContent='缺失注册项 · '+missing.reduce((n,g)=>n+g.keys.length,0);
            for(const group of missing){
              const box=document.createElement('details'),head=document.createElement('summary'),list=document.createElement('p');
              head.textContent=group.registry+'　/　'+group.namespace+'　·　'+group.keys.length;
              list.textContent=group.keys.join('　');box.append(head,list);el('groups').append(box);
            }
            el('slice').hidden=!chunk.trim();
            el('coords').textContent='维度与区块 '+chunk+'　·　'+cells.length+' 个占位格';
            const layers=new Map(),height=el('height');
            for(const cell of cells){
              if(!layers.has(cell.y))layers.set(cell.y,new Map());
              layers.get(cell.y).set((cell.z&15)*16+(cell.x&15),cell);
            }
            for(const y of [...layers.keys()].sort((a,b)=>b-a))height.add(new Option(y+'　·　'+layers.get(y).size+' 格',y));
            function draw(){
              const grid=el('map');grid.replaceChildren();
              for(let i=0;i<256;i++){
                const c=layers.get(+height.value).get(i),b=document.createElement(c?'button':'span');
                if(c){
                  b.title=[c.x,c.y,c.z].join(', ')+'　'+c.name+'　'+c.state+(c.tile?'　方块实体 '+c.tile:'');
                  b.setAttribute('aria-label',b.title);b.onclick=()=>el('info').textContent=b.title;
                }
                grid.append(b);
              }
              grid.querySelector('button').click();
            }
            if(cells.length){el('layers').hidden=false;height.onchange=draw;draw()}
            </script></html>
            """;
}
