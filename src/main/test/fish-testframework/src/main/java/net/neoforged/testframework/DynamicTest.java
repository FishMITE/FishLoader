package net.neoforged.testframework;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.*;
import net.neoforged.bus.api.Event;

public final class DynamicTest implements Test {
    private final String id;
    private final TestData data;
    private final Consumer<DynamicTest> body;
    private final List<TestListener> listeners;
    private Status status=new Status(Result.NOT_PROCESSED,"");
    private GameTestHelper active;
    private String failure;

    DynamicTest(String id,TestData data,Consumer<DynamicTest> body,List<TestListener> listeners) {
        this.id=id;
        this.data=data;
        this.body=body;
        this.listeners=listeners;
    }
    public String id() { return id; }
    public Status status() { return status; }
    public boolean enabled() { return active!=null; }
    public void whenEnabled(Runnable action) { Objects.requireNonNull(active); action.run(); }
    public void whenDisabled(Runnable action) { active.onEnd(action); }
    public GameTestHelper eventListeners() { return active; }
    public void onGameTest(Consumer<GameTestHelper> action) {
        if(data.template()==null) throw new IllegalStateException("Missing @GameTest");
        action.accept(active);
    }
    public void pass() { if(failure==null) active.succeed(); }
    public void fail(String message) { failure=Objects.requireNonNull(message); active.succeed(); }
    public GameTestInstance asGameTest() {
        return new GameTestInstance(data,h->{
            active=h;
            failure=null;
            h.onEnd(()->active=null);
            h.onFailureCheck(()->failure);
            body.accept(this);
        },error->{
            status=error==null ? new Status(Result.PASSED,"") : new Status(Result.FAILED,error.toString());
            listeners.forEach(l->l.finished(id,error));
        });
    }
}
