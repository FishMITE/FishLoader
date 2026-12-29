package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** One instance per GuiScreen. Custom menus can bypass both drawScreen and mouseClicked in the base class. */
public final class ScreenHooks implements ScreenEvent.Init.Buttons {
    public interface Access {
        ScreenHooks highway$screenHooks();
    }

    /** Menus that cache controls outside buttonList must drop those references as well. */
    public interface CachedButtons {
        void removeCachedButton(GuiButton button);
    }

    private record Added(GuiButton button, Runnable callback) {}
    private final GuiScreen screen;
    private final List<GuiButton> nativeButtons;
    private final List<Added> added = new ArrayList<>();
    private GuiButton captured;
    private ScreenEvent.Render.Pre frame;
    private boolean backgroundPosted, foregroundPosted;
    private final BitSet canceledPresses = new BitSet();

    public ScreenHooks(GuiScreen screen, List<GuiButton> nativeButtons) {
        this.screen = screen;
        this.nativeButtons = nativeButtons;
    }

    public boolean beforeInit() {
        added.clear();
        captured = null;
        canceledPresses.clear();
        return !EVENT_BUS.post(new ScreenEvent.Init.Pre(screen, this)).isCanceled();
    }

    public void afterInit() {
        EVENT_BUS.post(new ScreenEvent.Init.Post(screen, this));
    }

    @Override public List<GuiButton> snapshot() {
        var result = new ArrayList<>(nativeButtons);
        for (var entry : added) result.add(entry.button);
        return List.copyOf(result);
    }

    @Override public void add(GuiButton button, Runnable callback) {
        if (nativeButtons.stream().anyMatch(b -> b == button) || added.stream().anyMatch(e -> e.button == button))
            throw new IllegalArgumentException("Button already attached");
        added.add(new Added(button, callback));
    }

    @Override public void remove(GuiButton button) {
        if (nativeButtons.removeIf(b -> b == button) && screen instanceof CachedButtons menu)
            menu.removeCachedButton(button);
        added.removeIf(e -> e.button == button);
        if (captured == button) captured = null;
    }

    public void render(Minecraft mc, int x, int y, float tick, Runnable draw) {
        var current = EVENT_BUS.post(new ScreenEvent.Render.Pre(screen, x, y, tick));
        if (current.isCanceled()) return;
        frame = current;
        backgroundPosted = foregroundPosted = false;
        try {
            draw.run();
            foreground();
        } finally {
            frame = null;
        }
        for (var entry : added) entry.button.drawButton(mc, x, y);
        EVENT_BUS.post(new ScreenEvent.Render.Post(screen, x, y, tick));
    }

    public static void background(GuiScreen screen) {
        if (screen instanceof Access access) access.highway$screenHooks().background();
    }

    public void background() {
        if (frame == null || backgroundPosted || foregroundPosted) return;
        backgroundPosted = true;
        EVENT_BUS.post(new ScreenEvent.Render.Background(screen, frame.getMouseX(), frame.getMouseY(), frame.getPartialTick()));
    }

    public void foreground() {
        if (frame == null || foregroundPosted) return;
        foregroundPosted = true;
        EVENT_BUS.post(new ScreenEvent.Render.Foreground(screen, frame.getMouseX(), frame.getMouseY(), frame.getPartialTick()));
    }

    public void press(Minecraft mc, int x, int y, int button, Consumer<GuiButton> action, Runnable original) {
        // GuiScreen has already set eventButton. Don't let a canceled gesture reach a slot or slider later.
        if (EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen, x, y, button)).isCanceled()) {
            canceledPresses.set(button);
            return;
        }
        canceledPresses.clear(button);
        if (button != 0 || !pressAdded(mc, x, y, action)) original.run();
        EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Post(screen, x, y, button));
    }

    private boolean pressAdded(Minecraft mc, int x, int y, Consumer<GuiButton> action) {
        for (int i = added.size() - 1; i >= 0; i--) {
            var entry = added.get(i);
            if (!entry.button.mousePressed(mc, x, y)) continue;
            captured = entry.button;
            captured.playClickedSound(mc.sndManager);
            if (entry.callback != null) entry.callback.run();
            else action.accept(entry.button);
            return true;
        }
        return false;
    }

    public void release(int x, int y, int button, Runnable original) {
        boolean consumed = canceledPresses.get(button);
        canceledPresses.clear(button);
        var selected = button == 0 ? captured : null;
        if (selected != null) captured = null;
        if (EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen, x, y, button)).isCanceled()) return;
        if (selected != null) selected.mouseReleased(x, y);
        else if (!consumed) original.run();
        EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Post(screen, x, y, button));
    }

    public void drag(int x, int y, int button, long time, Runnable original) {
        if (EVENT_BUS.post(new ScreenEvent.MouseDragged.Pre(screen, x, y, button, time)).isCanceled()) return;
        if (!canceledPresses.get(button) && (button != 0 || captured == null)) original.run();
        EVENT_BUS.post(new ScreenEvent.MouseDragged.Post(screen, x, y, button, time));
    }

    // Wheel and keyboard handling can be overridden before or after super. Wrap both R196 dispatch sites.
    public static void mouse(GuiScreen screen, Minecraft mc, Runnable original) {
        int delta = Mouse.getEventDWheel();
        if (delta == 0) {
            original.run();
            return;
        }
        int x = Mouse.getEventX() * screen.width / mc.displayWidth;
        int y = screen.height - 1 - Mouse.getEventY() * screen.height / mc.displayHeight;
        scroll(screen, x, y, delta, original);
    }

    private static void scroll(GuiScreen screen, int x, int y, int delta, Runnable original) {
        if (EVENT_BUS.post(new ScreenEvent.MouseScrolled.Pre(screen, x, y, delta)).isCanceled()) return;
        original.run();
        EVENT_BUS.post(new ScreenEvent.MouseScrolled.Post(screen, x, y, delta));
    }

    public static void keyboard(GuiScreen screen, Runnable original) {
        key(screen, Keyboard.getEventKey(), Keyboard.getEventCharacter(), Keyboard.getEventKeyState(), original);
    }

    private static void key(GuiScreen screen, int code, char character, boolean down, Runnable original) {
        if (code != 0 && !down) {
            if (EVENT_BUS.post(new ScreenEvent.KeyReleased.Pre(screen, code)).isCanceled()) return;
            original.run();
            EVENT_BUS.post(new ScreenEvent.KeyReleased.Post(screen, code));
            return;
        }
        boolean typed = Character.isDefined(character) && !Character.isISOControl(character);
        if (code != 0 && EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen, code)).isCanceled()) return;
        if (typed && EVENT_BUS.post(new ScreenEvent.CharacterTyped.Pre(screen, character)).isCanceled()) return;
        original.run();
        if (typed) EVENT_BUS.post(new ScreenEvent.CharacterTyped.Post(screen, character));
        if (code != 0) EVENT_BUS.post(new ScreenEvent.KeyPressed.Post(screen, code));
    }
}
