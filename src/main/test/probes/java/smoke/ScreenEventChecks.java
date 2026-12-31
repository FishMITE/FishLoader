package smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.EntityRenderer;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.SoundManager;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjglx.input.Keyboard;
import org.lwjglx.input.Mouse;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.OptionsScreen;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Drive the transformed screen and the normal input loop without a window, audio device or GL context. */
final class ScreenEventChecks extends GuiScreen implements PreeditEvent.Handler {
    @Override public boolean preeditUpdated(PreeditEvent event) {
        trace.add(event == null ? "clear" : "compose " + event.text());
        return event != null && event.text().equals("zhong");
    }
    private final List<String> trace = new ArrayList<>();
    private boolean cancel;

    @SuppressWarnings("unchecked")
    @Override public void initGui() {
        trace.add("init");
        buttonList.add(new GuiButton(1, 0, 0, "native"));
    }
    @Override protected void mouseClicked(int x, int y, int button) { trace.add("click"); }
    @Override protected void mouseMovedOrUp(int x, int y, int button) { trace.add("release"); }
    @Override protected void mouseClickMove(int x, int y, int button, long time) { trace.add("drag"); }
    @Override protected void keyTyped(char c, int code) { trace.add("typed " + c); }
    @Override protected void actionPerformed(GuiButton button) { trace.add("action"); }
    @Override public void handleMouseInput() {
        super.handleMouseInput();
        if (Mouse.getEventDWheel() != 0) trace.add("wheel");
    }

    private final class Button extends GuiButton {
        Button(int x) { super(1, x, 10, 20, 20, "added"); }
        @Override public void drawButton(Minecraft mc, int x, int y) { trace.add("draw " + xPosition); }
        @Override public void playClickedSound(SoundManager sound) {}
        @Override public void mouseReleased(int x, int y) { trace.add("released"); }
    }

    private void expect(String... expected) {
        if (!trace.equals(List.of(expected))) throw new AssertionError("Expected " + List.of(expected) + ", got " + trace);
        trace.clear();
    }

    // Inject into the compatibility layer's event queues so handleInput actually traverses both wrappers.
    @SuppressWarnings("unchecked")
    private static void enqueue(Class<?> device, Object... values) throws Exception {
        var events = device.getDeclaredField("events");
        events.setAccessible(true);
        var ctor = Class.forName(device.getName() + "$Event").getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        ((Queue<Object>) events.get(null)).add(ctor.newInstance(values));
    }

    static void verify() throws Exception {
        Class.forName("net.minecraft.GuiContainerCreative", false, GuiScreen.class.getClassLoader());
        Class.forName("net.minecraft.GuiIngame", false, GuiScreen.class.getClassLoader());
        Class.forName(EntityRenderer.class.getName(), false, GuiScreen.class.getClassLoader());
        var ctor = sun.reflect.ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(Minecraft.class, Object.class.getDeclaredConstructor());
        Minecraft client = (Minecraft) ctor.newInstance();
        client.displayWidth = 640;
        client.displayHeight = 480;
        client.gameSettings = new GameSettings();
        var screen = new ScreenEventChecks();
        checkCreativeInput(client);
        client.currentScreen = screen;
        screen.check(client);
        RenderEventChecks.verify(client);
    }

    private static final class CreativeProbe extends net.minecraft.GuiContainerCreative {
        int tab;
        char typed;
        private CreativeProbe() { super(null); }
        void attach(Minecraft client) { this.mc = client; client.currentScreen = this; }
        @Override public int getCurrentTabIndex() { return tab; }
        @Override protected void keyTyped(char c, int code) { if (c != 0) typed = c; }
    }

    private static void checkCreativeInput(Minecraft client) throws Exception {
        var ctor = sun.reflect.ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(CreativeProbe.class, Object.class.getDeclaredConstructor());
        var screen = (CreativeProbe) ctor.newInstance();
        screen.attach(client);
        screen.allowUserInput = true;
        var right = new net.minecraft.KeyBinding("probe right", Keyboard.KEY_D);
        var sneak = new net.minecraft.KeyBinding("probe sneak", Keyboard.KEY_LSHIFT);
        var inventory = new net.minecraft.KeyBinding("probe inventory", Keyboard.KEY_E);
        net.minecraft.KeyBinding.resetKeyBindingArrayAndHash();
        for (var tab : List.of(net.minecraft.CreativeTabs.tabBlock, net.minecraft.CreativeTabs.tabAllSearch)) {
            screen.tab = tab.getTabIndex();
            enqueue(Keyboard.class, Keyboard.KEY_D, true, 'd');
            enqueue(Keyboard.class, Keyboard.KEY_LSHIFT, true, '\0');
            enqueue(Keyboard.class, Keyboard.KEY_E, true, 'e');
            screen.handleInput();
            if (screen.typed != 'e') throw new AssertionError("Missing inventory input");
            for (var binding : List.of(right, sneak, inventory)) {
                if (binding.pressed || binding.pressTime != 0) throw new AssertionError("Leaked binding " + binding.keyCode);
                binding.pressed = true;
                enqueue(Keyboard.class, binding.keyCode, false, '\0');
            }
            screen.handleInput();
            if (right.pressed || sneak.pressed || inventory.pressed) throw new AssertionError("Stuck inventory key");
            screen.typed = 0;
        }
    }

    private void check(Minecraft client) throws Exception {
        EVENT_BUS.addListener(ScreenEvent.Init.Pre.class, e -> {
            if (e.getScreen() != this) return;
            trace.add("pre " + e.getScreen().width);
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> {
            if (e.getScreen() != this) return;
            trace.add("post " + e.getButtons().size());
            if (!e.getButtons().isEmpty()) e.removeButton(e.getButtons().getFirst());
            e.addButton(new Button(10), () -> trace.add("callback"));
            e.addButton(new Button(40));
        });
        setWorldAndResolution(client, 854, 480);
        expect("pre 854", "init", "post 1");
        cancel = true;
        setWorldAndResolution(client, 400, 300);
        expect("pre 400", "post 0");
        cancel = false;
        setWorldAndResolution(client, 320, 240);
        expect("pre 320", "init", "post 1");

        var hooks = ((ScreenHooks.Access)(GuiScreen)this).highway$screenHooks();
        EVENT_BUS.addListener(ScreenEvent.Render.Pre.class, e -> {
            trace.add("pre");
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.Render.Post.class, e -> trace.add("post " + e.getPartialTick()));
        hooks.render(client, 15, 15, .5F, () -> trace.add("render"));
        expect("pre", "render", "draw 10", "draw 40", "post 0.5");
        cancel = true;
        hooks.render(client, 15, 15, .5F, () -> trace.add("render"));
        expect("pre");
        cancel = false;

        EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, e -> {
            trace.add("press " + e.getMouseX() + " " + e.getMouseY());
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Post.class, e -> trace.add("pressed"));
        EVENT_BUS.addListener(ScreenEvent.MouseDragged.Post.class, e -> trace.add("dragged"));
        EVENT_BUS.addListener(ScreenEvent.MouseButtonReleased.Post.class, e -> trace.add("up"));
        EVENT_BUS.addListener(ScreenEvent.MouseScrolled.Pre.class, e -> {
            trace.add("scroll " + e.getScrollDelta());
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.MouseScrolled.Post.class, e -> trace.add("scrolled"));
        enqueue(Mouse.class, 30, 448, 0, true, 0);
        enqueue(Mouse.class, 32, 448, -1, false, 0);
        enqueue(Mouse.class, 32, 448, 0, false, 0);
        enqueue(Mouse.class, 90, 448, 0, true, 0);
        enqueue(Mouse.class, 90, 448, 0, false, 0);
        enqueue(Mouse.class, 90, 448, -1, false, 120);
        handleInput();
        expect("press 15 15", "callback", "pressed", "dragged", "released", "up",
                "press 45 15", "action", "pressed", "released", "up", "scroll 120", "wheel", "scrolled");
        cancel = true;
        enqueue(Mouse.class, 30, 448, 0, true, 0);
        enqueue(Mouse.class, 32, 448, -1, false, 0);
        enqueue(Mouse.class, 32, 448, 0, false, 0);
        enqueue(Mouse.class, 30, 448, -1, false, -120);
        handleInput();
        expect("press 15 15", "dragged", "up", "scroll -120");
        cancel = false;
        enqueue(Mouse.class, 200, 448, 0, true, 0);
        enqueue(Mouse.class, 202, 448, -1, false, 0);
        enqueue(Mouse.class, 202, 448, 0, false, 0);
        handleInput();
        expect("press 100 15", "click", "pressed", "drag", "dragged", "release", "up");

        cancel = true;
        EVENT_BUS.addListener(ScreenEvent.KeyPressed.Pre.class, e -> {
            trace.add("down " + e.getKeyCode());
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.KeyPressed.Post.class, e -> trace.add("key"));
        EVENT_BUS.addListener(ScreenEvent.KeyReleased.Post.class, e -> trace.add("up"));
        EVENT_BUS.addListener(ScreenEvent.CharacterTyped.Pre.class, e -> {
            trace.add("char " + e.getCharacter());
            if (cancel) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.CharacterTyped.Post.class, e -> trace.add("char post"));
        enqueue(Keyboard.class, 1, true, '\0');
        enqueue(Keyboard.class, 0, true, '中');
        handleInput();
        expect("down 1", "char 中");
        cancel = false;
        enqueue(Keyboard.class, 30, true, 'a');
        enqueue(Keyboard.class, 30, false, '\0');
        enqueue(Keyboard.class, 0, true, '中');
        handleInput();
        expect("down 30", "char a", "typed a", "char post", "key", "up", "char 中", "typed 中", "char post");

        EVENT_BUS.addListener(ScreenEvent.Preedit.Pre.class, e -> {
            if (e.getPreeditEvent() != null && e.getPreeditEvent().start() == 1) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ScreenEvent.Preedit.Post.class, e -> trace.add("composition post"));
        Keyboard.preedit("z", 1, 0);
        Keyboard.preedit("zh", 2, 0);
        Keyboard.preedit("zhong", 5, 0);
        Keyboard.preedit("", 0, 0);
        Keyboard.text("中");
        handleInput();
        expect("compose zh", "composition post", "compose zhong", "clear", "composition post",
                "char 中", "typed 中", "char post");

        allowUserInput = true;
        var mouse = new net.minecraft.KeyBinding("probe mouse", -100);
        var key = new net.minecraft.KeyBinding("probe keyboard", 30);
        net.minecraft.KeyBinding.resetKeyBindingArrayAndHash();
        EVENT_BUS.addListener(ScreenEvent.MouseButtonPressed.Post.class, e -> {
            if (e.getScreen() != this) return;
            if (e.wasClickHandled() != (e.getMouseX() == 15)) throw new AssertionError("Click target");
            e.setResult(e.wasClickHandled() ? ScreenEvent.MouseButtonPressed.Post.Result.FORCE_UNHANDLED
                    : ScreenEvent.MouseButtonPressed.Post.Result.FORCE_HANDLED);
        });
        EVENT_BUS.addListener(ScreenEvent.MouseButtonReleased.Post.class, e -> {
            if (e.getScreen() != this) return;
            if (e.wasReleaseHandled() != (e.getMouseX() == 15)) throw new AssertionError("Release target");
            e.setResult(ScreenEvent.MouseButtonReleased.Post.Result.FORCE_HANDLED);
            if (!e.getReleaseResult()) throw new AssertionError("Release override");
        });
        EVENT_BUS.addListener(ScreenEvent.KeyPressed.Post.class, e -> e.setCanceled(true));
        EVENT_BUS.addListener(ScreenEvent.KeyReleased.Post.class, e -> e.setCanceled(true));
        enqueue(Mouse.class, 30, 448, 0, true, 0);
        enqueue(Mouse.class, 30, 448, 0, false, 0);
        enqueue(Mouse.class, 200, 448, 0, true, 0);
        enqueue(Mouse.class, 200, 448, 0, false, 0);
        enqueue(Keyboard.class, 30, true, 'a');
        enqueue(Keyboard.class, 30, false, '\0');
        handleInput();
        if (mouse.pressTime != 1 || mouse.pressed || key.pressTime != 0 || key.pressed)
            throw new AssertionError("Post input consumption");
        expect("press 15 15", "callback", "pressed", "released", "up",
                "press 100 15", "click", "pressed", "release", "up",
                "down 30", "char a", "typed a", "char post", "key", "up");
        allowUserInput = false;

        new net.minecraft.LanguageManager(null, "en_US");
        var options = new OptionsScreen(this, client.gameSettings);
        EVENT_BUS.addListener(ScreenEvent.Init.Post.class, e -> {
            if (e.getScreen() != options) return;
            if (e.getButtons().isEmpty()) throw new AssertionError("Missing native settings buttons");
            for (var button : e.getButtons()) e.removeButton(button);
            if (!e.getButtons().isEmpty()) throw new AssertionError("Settings buttons not removed");
            e.addButton(new Button(10), () -> trace.add("options"));
        });
        client.currentScreen = options;
        options.setWorldAndResolution(client, 320, 240);
        // Click the former Done button. A stale footer cache would try to play a sound and leave the screen.
        enqueue(Mouse.class, 320, 30, 0, true, 0);
        enqueue(Mouse.class, 320, 30, 0, false, 0);
        enqueue(Mouse.class, 30, 448, 0, true, 0);
        options.handleInput();
        expect("press 160 224", "pressed", "up", "press 15 15", "options", "pressed");
        System.out.println("Screen events verified");
    }
}
