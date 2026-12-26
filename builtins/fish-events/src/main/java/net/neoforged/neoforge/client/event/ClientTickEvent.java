package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.*;

public abstract class ClientTickEvent extends Event {
    private ClientTickEvent() {
    }

    public static final class Pre extends ClientTickEvent {
        public Pre() { super(); }
    }

    public static final class Post extends ClientTickEvent {
        public Post() { super(); }
    }
}
