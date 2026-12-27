package net.minecraft.server.packs.resources;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;

/** A single pack's contribution. Each read starts from the original bytes. */
public interface Resource {
    String sourcePackId();
    InputStream open() throws IOException;
    JsonObject readJson() throws IOException;
}
