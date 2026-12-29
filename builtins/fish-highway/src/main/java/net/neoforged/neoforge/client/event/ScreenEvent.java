package net.neoforged.neoforge.client.event;

import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.client.input.PreeditEvent;
import net.neoforged.bus.api.*;

public abstract class ScreenEvent extends Event {
    private final GuiScreen screen;
    private ScreenEvent(GuiScreen screen) { this.screen = screen; }
    public GuiScreen getScreen() { return screen; }

    public static final class Opening extends ScreenEvent implements ICancellableEvent {
        private GuiScreen next;
        public Opening(GuiScreen current, GuiScreen next) { super(current); this.next = next; }
        public GuiScreen getNewScreen() { return next; }
        public void setNewScreen(GuiScreen next) { this.next = next; }
    }
    public static final class Closing extends ScreenEvent {
        public Closing(GuiScreen current) { super(current); }
    }

    /** Pre sees the previous native controls. Cancel to keep them and skip initGui.
     * Post always runs. Added buttons last until the next resolution change or reopen. */
    public abstract static class Init extends ScreenEvent {
        public interface Buttons {
            List<GuiButton> snapshot();
            void add(GuiButton button, Runnable onPress);
            void remove(GuiButton button);
        }

        private final Buttons buttons;
        private Init(GuiScreen screen, Buttons buttons) {
            super(screen);
            this.buttons = buttons;
        }

        /** Immutable snapshot of native and event-added buttons, in drawing order. */
        public List<GuiButton> getButtons() { return buttons.snapshot(); }
        /** Uses the screen's actionPerformed handler. */
        public void addButton(GuiButton button) { buttons.add(Objects.requireNonNull(button), null); }
        /** The callback consumes the click even when a native button has the same id. */
        public void addButton(GuiButton button, Runnable onPress) {
            buttons.add(Objects.requireNonNull(button), Objects.requireNonNull(onPress));
        }
        public void removeButton(GuiButton button) { buttons.remove(Objects.requireNonNull(button)); }

        public static final class Pre extends Init implements ICancellableEvent {
            public Pre(GuiScreen screen, Buttons buttons) { super(screen, buttons); }
        }
        public static final class Post extends Init {
            public Post(GuiScreen screen, Buttons buttons) { super(screen, buttons); }
        }
    }

    /** Coordinates are scaled GUI pixels. Canceling Pre skips the draw and Post. */
    public abstract static class Render extends ScreenEvent {
        private final int mouseX, mouseY;
        private final float partialTick;
        private Render(GuiScreen screen, int mouseX, int mouseY, float partialTick) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTick = partialTick;
        }
        public int getMouseX() { return mouseX; }
        public int getMouseY() { return mouseY; }
        public float getPartialTick() { return partialTick; }

        public static final class Pre extends Render implements ICancellableEvent {
            public Pre(GuiScreen screen, int x, int y, float tick) { super(screen, x, y, tick); }
        }
        public static final class Background extends Render {
            public Background(GuiScreen screen, int x, int y, float tick) { super(screen, x, y, tick); }
        }
        public static final class Foreground extends Render {
            public Foreground(GuiScreen screen, int x, int y, float tick) { super(screen, x, y, tick); }
        }
        public static final class Post extends Render {
            public Post(GuiScreen screen, int x, int y, float tick) { super(screen, x, y, tick); }
        }
    }

    /** R196 places the effect column to the left of the inventory. */
    public static final class RenderInventoryMobEffects extends ScreenEvent implements ICancellableEvent {
        private final int availableSpace;
        private boolean compact;
        private int horizontalOffset;

        public RenderInventoryMobEffects(GuiScreen screen, int availableSpace, boolean compact, int horizontalOffset) {
            super(screen);
            this.availableSpace = availableSpace;
            this.compact = compact;
            this.horizontalOffset = horizontalOffset;
        }

        public int getAvailableSpace() { return availableSpace; }
        public boolean isCompact() { return compact; }
        public void setCompact(boolean compact) { this.compact = compact; }
        public int getHorizontalOffset() { return horizontalOffset; }
        public void setHorizontalOffset(int offset) { this.horizontalOffset = offset; }
        public void addHorizontalOffset(int offset) { horizontalOffset += offset; }
    }

    public abstract static class MouseInput extends ScreenEvent {
        private final int mouseX, mouseY;
        private MouseInput(GuiScreen screen, int x, int y) {
            super(screen);
            mouseX = x;
            mouseY = y;
        }
        public int getMouseX() { return mouseX; }
        public int getMouseY() { return mouseY; }
    }

    public abstract static class MouseButton extends MouseInput {
        private final int button;
        private MouseButton(GuiScreen screen, int x, int y, int button) {
            super(screen, x, y);
            this.button = button;
        }
        public int getButton() { return button; }
    }

    public abstract static class MouseButtonPressed extends MouseButton {
        private MouseButtonPressed(GuiScreen screen, int x, int y, int button) { super(screen, x, y, button); }
        public static final class Pre extends MouseButtonPressed implements ICancellableEvent {
            public Pre(GuiScreen screen, int x, int y, int button) { super(screen, x, y, button); }
        }
        public static final class Post extends MouseButtonPressed {
            public enum Result { FORCE_HANDLED, DEFAULT, FORCE_UNHANDLED }
            private final boolean handled;
            private Result result = Result.DEFAULT;

            public Post(GuiScreen screen, int x, int y, int button, boolean handled) {
                super(screen, x, y, button);
                this.handled = handled;
            }

            public boolean wasClickHandled() { return handled; }
            public void setResult(Result result) { this.result = Objects.requireNonNull(result); }
            public Result getResult() { return result; }
            public boolean getClickResult() {
                return result == Result.FORCE_HANDLED || result == Result.DEFAULT && handled;
            }
        }
    }

    public abstract static class MouseButtonReleased extends MouseButton {
        private MouseButtonReleased(GuiScreen screen, int x, int y, int button) { super(screen, x, y, button); }
        public static final class Pre extends MouseButtonReleased implements ICancellableEvent {
            public Pre(GuiScreen screen, int x, int y, int button) { super(screen, x, y, button); }
        }
        public static final class Post extends MouseButtonReleased {
            public enum Result { FORCE_HANDLED, DEFAULT, FORCE_UNHANDLED }
            private final boolean handled;
            private Result result = Result.DEFAULT;

            public Post(GuiScreen screen, int x, int y, int button, boolean handled) {
                super(screen, x, y, button);
                this.handled = handled;
            }

            public boolean wasReleaseHandled() { return handled; }
            public void setResult(Result result) { this.result = Objects.requireNonNull(result); }
            public Result getResult() { return result; }
            public boolean getReleaseResult() {
                return result == Result.FORCE_HANDLED || result == Result.DEFAULT && handled;
            }
        }
    }

    /** Drag time is measured in milliseconds since the press. */
    public abstract static class MouseDragged extends MouseButton {
        private final long dragTime;
        private MouseDragged(GuiScreen screen, int x, int y, int button, long dragTime) {
            super(screen, x, y, button);
            this.dragTime = dragTime;
        }
        public long getDragTime() { return dragTime; }
        public static final class Pre extends MouseDragged implements ICancellableEvent {
            public Pre(GuiScreen screen, int x, int y, int button, long dragTime) { super(screen, x, y, button, dragTime); }
        }
        public static final class Post extends MouseDragged {
            public Post(GuiScreen screen, int x, int y, int button, long dragTime) { super(screen, x, y, button, dragTime); }
        }
    }

    /** Raw LWJGL event delta, usually 120 or -120 per notch. */
    public abstract static class MouseScrolled extends MouseInput {
        private final int scrollDelta;
        private MouseScrolled(GuiScreen screen, int x, int y, int scrollDelta) {
            super(screen, x, y);
            this.scrollDelta = scrollDelta;
        }
        public int getScrollDelta() { return scrollDelta; }
        public static final class Pre extends MouseScrolled implements ICancellableEvent {
            public Pre(GuiScreen screen, int x, int y, int scrollDelta) { super(screen, x, y, scrollDelta); }
        }
        public static final class Post extends MouseScrolled {
            public Post(GuiScreen screen, int x, int y, int scrollDelta) { super(screen, x, y, scrollDelta); }
        }
    }

    public abstract static class KeyPressed extends ScreenEvent {
        private final int keyCode;
        private KeyPressed(GuiScreen screen, int keyCode) {
            super(screen);
            this.keyCode = keyCode;
        }
        public int getKeyCode() { return keyCode; }
        public static final class Pre extends KeyPressed implements ICancellableEvent {
            public Pre(GuiScreen screen, int keyCode) { super(screen, keyCode); }
        }
        public static final class Post extends KeyPressed implements ICancellableEvent {
            public Post(GuiScreen screen, int keyCode) { super(screen, keyCode); }
        }
    }

    public abstract static class KeyReleased extends ScreenEvent {
        private final int keyCode;
        private KeyReleased(GuiScreen screen, int keyCode) {
            super(screen);
            this.keyCode = keyCode;
        }
        public int getKeyCode() { return keyCode; }
        public static final class Pre extends KeyReleased implements ICancellableEvent {
            public Pre(GuiScreen screen, int keyCode) { super(screen, keyCode); }
        }
        public static final class Post extends KeyReleased implements ICancellableEvent {
            public Post(GuiScreen screen, int keyCode) { super(screen, keyCode); }
        }
    }

    /** Printable input, including character-only events. R196 dispatches key and character together. */
    public abstract static class Preedit extends ScreenEvent {
        private final PreeditEvent composition;
        private Preedit(GuiScreen screen, @Nullable PreeditEvent composition) {
            super(screen);
            this.composition = composition;
        }
        @Nullable public PreeditEvent getPreeditEvent() { return composition; }

        public static final class Pre extends Preedit implements ICancellableEvent {
            public Pre(GuiScreen screen, @Nullable PreeditEvent composition) { super(screen, composition); }
        }
        public static final class Post extends Preedit {
            public Post(GuiScreen screen, @Nullable PreeditEvent composition) { super(screen, composition); }
        }
    }

    public abstract static class CharacterTyped extends ScreenEvent {
        private final char character;
        private CharacterTyped(GuiScreen screen, char character) {
            super(screen);
            this.character = character;
        }
        public char getCharacter() { return character; }
        public static final class Pre extends CharacterTyped implements ICancellableEvent {
            public Pre(GuiScreen screen, char character) { super(screen, character); }
        }
        public static final class Post extends CharacterTyped {
            public Post(GuiScreen screen, char character) { super(screen, character); }
        }
    }
}
