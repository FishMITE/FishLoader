package net.neoforged.neoforge.network.event;

import java.util.*;
import net.minecraft.INetworkManager;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class RegisterConfigurationTasksEvent extends Event implements IModBusEvent {
    private final INetworkManager connection;
    private final Queue<ConfigurationTask> tasks = new ArrayDeque<>();

    public RegisterConfigurationTasksEvent(INetworkManager connection) { this.connection = connection; }
    public INetworkManager getListener() { return connection; }
    public INetworkManager getConnection() { return connection; }
    public ConnectionType getConnectionType() { return NetworkRegistry.connectionType(connection); }
    public boolean hasChannel(Identifier id) { return NetworkRegistry.hasChannel(connection, id); }
    public boolean hasChannel(CustomPacketPayload.Type<?> type) { return NetworkRegistry.hasChannel(connection, type); }
    public boolean hasChannel(CustomPacketPayload payload) { return NetworkRegistry.hasChannel(connection, payload.type()); }
    public void register(ConfigurationTask task) { tasks.add(Objects.requireNonNull(task, "task")); }
    public Queue<ConfigurationTask> getConfigurationTasks() { return new ArrayDeque<>(tasks); }
}
