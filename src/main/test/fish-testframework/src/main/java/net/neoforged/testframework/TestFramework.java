package net.neoforged.testframework;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.testframework.annotation.*;
import net.neoforged.testframework.gametest.*;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class TestFramework {
    private final List<TestListener> listeners=new ArrayList<>();
    private final Map<Identifier,Test> tests=new TreeMap<>();
    private final String mod;
    public TestFramework(String mod) {
        this.mod=mod;
        ModEvents.get(mod).addListener(RegisterGameTestsEvent.class,e->
            tests.forEach((id,test)->e.registerTest(id,test.asGameTest())));
    }
    public void listen(TestListener listener) { listeners.add(listener); }
    public Collection<Test> tests() { return Collections.unmodifiableCollection(tests.values()); }
    public void register(String name,TestData data,Consumer<DynamicTest> body) {
        var id=Identifier.fromNamespaceAndPath(mod,name);
        if(tests.putIfAbsent(id,new DynamicTest(id.toString(),data,body,listeners))!=null)
            throw new IllegalArgumentException("Duplicate "+id);
    }
    public void register(Class<?> type) {
        var defaults=type.getAnnotation(ForEachTest.class);
        for(var m:type.getDeclaredMethods()) {
            var holder=m.getAnnotation(TestHolder.class);
            if(holder==null || !holder.server()) continue;
            var game=m.getAnnotation(GameTest.class);
            if(!Modifier.isStatic(m.getModifiers()) || m.getReturnType()!=void.class || m.getParameterCount()!=1
                    || !m.trySetAccessible()) throw new IllegalArgumentException(m.toString());
            Class<?> arg=m.getParameterTypes()[0];
            if(arg!=DynamicTest.class && (game==null || arg!=GameTestHelper.class && arg!=ExtendedGameTestHelper.class))
                throw new IllegalArgumentException(m.toString());
            var groups=new TreeSet<>(List.of(holder.groups()));
            if(defaults!=null) groups.addAll(List.of(defaults.groups()));
            var data=game==null ? new TestData(TestData.DEFAULT,null,groups,0,100,0,true,false,1,1)
                : new TestData(game.batch().isEmpty()?TestData.DEFAULT:Identifier.parse(game.batch()),
                    template(m.getAnnotation(EmptyTemplate.class)),groups,game.setupTicks(),game.timeoutTicks(),
                    game.rotationSteps(),game.required(),game.manualOnly(),game.attempts(),game.requiredSuccesses());
            register(holder.value().isEmpty()?m.getName().toLowerCase(Locale.ROOT):holder.value(),data,test->{
                try {
                    var h=test.eventListeners();
                    m.invoke(null,arg==DynamicTest.class?test:arg==GameTestHelper.class?h:new ExtendedGameTestHelper(h));
                } catch(InvocationTargetException e) {
                    if(e.getCause() instanceof RuntimeException r) throw r;
                    throw new IllegalStateException(m.toString(),e.getCause());
                } catch(IllegalAccessException e) { throw new IllegalStateException(e); }
            });
        }
    }
    private static GameTestTemplate template(EmptyTemplate t) {
        String[] parts=(t==null?"3":t.value()).split("x",-1);
        if(parts.length!=1 && parts.length!=3) throw new IllegalArgumentException("Expected size or XxYxZ");
        int x=Integer.parseInt(parts[0]);
        return GameTestTemplate.empty(x,parts.length==1?x:Integer.parseInt(parts[1]),
                parts.length==1?x:Integer.parseInt(parts[2]),t!=null && t.floor());
    }
}
