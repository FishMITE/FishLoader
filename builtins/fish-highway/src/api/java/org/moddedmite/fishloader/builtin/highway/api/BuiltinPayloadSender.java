package org.moddedmite.fishloader.builtin.highway.api;

/** Shared boundary for builtins that also support pre-Payload peers. */
public interface BuiltinPayloadSender {
    String TREE = "fish:cmd_gzip";
    boolean highway$sendBuiltin(String channel, byte[] bytes);
}
