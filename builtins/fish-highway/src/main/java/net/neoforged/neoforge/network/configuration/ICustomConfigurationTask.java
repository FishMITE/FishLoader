package net.neoforged.neoforge.network.configuration;

import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ConfigurationTask;

public interface ICustomConfigurationTask extends ConfigurationTask {
    void run(Consumer<CustomPacketPayload> sender);
    default void start(Consumer<CustomPacketPayload> sender) { run(sender); }
}
