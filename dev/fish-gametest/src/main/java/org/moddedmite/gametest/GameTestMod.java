package org.moddedmite.gametest;

import java.nio.file.*;
import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.*;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent.Entry;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class GameTestMod implements net.fabricmc.api.ModInitializer {
    private final TicketController tickets=new TicketController(Identifier.parse("fish-gametest:arena"));
    private final Queue<Entry> pending=new ArrayDeque<>();
    private final StringBuilder report=new StringBuilder();
    private RegisterGameTestsEvent.Registry registry;
    private Identifier batch;
    private AutoCloseable restore;
    private GameTestHelper helper;
    private int serial,wait,attempts,wins,count,failed;
    private boolean stopped;
    private static String option(String key) { return System.getProperty("fish.gametest."+key,""); }

    public void onInitialize() {
        if(!Boolean.getBoolean("fish.gametest")) return;
        if(!Files.isRegularFile(Path.of(".fish-gametest")) || Files.exists(Path.of("world")) || Files.exists(Path.of("passed")))
            throw new IllegalStateException("GameTest requires a fresh isolated directory");
        ModEvents.get("fish-gametest").addListener(RegisterTicketControllersEvent.class,e->e.register(tickets));
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e->{
            registry=RegisterGameTestsEvent.collect();
            registry.tests().stream().filter(t->option("mod").isEmpty() || option("mod").equals(t.owner()))
                .filter(t->option("id").isEmpty() || option("id").equals(t.id().toString()))
                .filter(t->option("group").isEmpty() || t.test().data().groups().contains(option("group")))
                .sorted(Comparator.comparing(t->t.test().data().environment())).forEach(pending::add);
            count=pending.size();
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,e->{
            if(stopped || registry==null) return;
            try {
                if(step(e.getServer().worldServerForDimension(0))) return;
            } catch(Throwable error) {
                error.printStackTrace();
                try { close(); } catch(Throwable cleanup) { cleanup.printStackTrace(); }
            }
            stopped=true;
            e.getServer().initiateShutdown();
        });
    }
    private void close() throws Exception {
        try { if(helper!=null) helper.close(); }
        finally {
            helper=null;
            var action=restore;
            restore=null;
            if(action!=null) action.close();
        }
    }
    private boolean step(WorldServer level) throws Exception {
        var entry=pending.peek();
        if(entry==null) {
            close();
            Files.writeString(Path.of("results.xml"),"<testsuite name=\"GameTest\" tests=\""+count+"\" failures=\""+failed+"\">"+report+"</testsuite>");
            System.out.println("GameTest total="+count+" failed="+failed);
            if(count>0 && failed==0) Files.createFile(Path.of("passed"));
            return false;
        }
        var test=entry.test();
        var data=test.data();
        String tag="<testcase classname=\""+entry.owner()+"\" name=\""+entry.id()+"\">";
        if(Boolean.parseBoolean(option("list")) || data.manualOnly() && option("id").isEmpty()) {
            System.out.println("GameTest skipped "+entry.id()+" "+data.groups());
            report.append(tag+"<skipped/></testcase>");
            pending.remove();
            return true;
        }
        if(!data.environment().equals(batch)) {
            close();
            batch=data.environment();
            restore=Objects.requireNonNull(registry.environments().get(batch).setup(level));
        }
        if(helper==null) {
            var origin=new BlockPos(serial%32*96,200,serial/32*96);
            serial++;
            helper=new GameTestHelper(level,origin,data);
            var t=data.template();
            if(t!=null) {
                var lease=tickets.acquire(level,origin.getX()>>4,origin.getZ()>>4,0,false);
                helper.onEnd(lease::close);
                for(int x=0;x<t.width();x++) for(int z=0;z<t.depth();z++) {
                    var p=helper.absolutePos(new BlockPos(x,0,z));
                    for(int y=0;y<t.height();y++) level.setBlockToAir(p.getX(),200+y,p.getZ());
                    if(t.floor()) level.setBlock(p.getX(),199,p.getZ(),Block.stone.blockID,0,2);
                }
                t.build().accept(helper);
            }
            wait=data.setupTicks();
        }
        if(wait-->0 || !helper.advance(test.function())) return true;
        Throwable error=helper.failure();
        System.out.println("GameTest "+entry.id()+" attempt="+(++attempts)+" tick="+helper.getTick()+" "+(error==null?"PASS":error));
        helper.close();
        helper=null;
        if(error==null) wins++;
        if(wins<data.requiredSuccesses() && wins+data.attempts()-attempts>=data.requiredSuccesses()) return true;
        test.finished().accept(error);
        report.append(tag);
        if(error!=null) {
            error.printStackTrace();
            String message=error.toString().replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
            if(data.required()) { failed++; report.append("<failure>"+message+"</failure>"); }
            else report.append("<system-out>"+message+"</system-out>");
        }
        report.append("<system-out>attempts="+attempts+" successes="+wins+"</system-out></testcase>\n");
        pending.remove();
        wins=attempts=0;
        return true;
    }
}
