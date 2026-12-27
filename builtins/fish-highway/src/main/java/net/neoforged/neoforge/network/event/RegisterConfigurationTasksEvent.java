package net.neoforged.neoforge.network.event;

import java.util.*;
import net.minecraft.INetworkManager;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class RegisterConfigurationTasksEvent extends Event implements IModBusEvent {
    private final INetworkManager connection;
    private final Queue<ConfigurationTask> tasks = new ArrayDeque<>();

    public RegisterConfigurationTasksEvent(INetworkManager connection) { this.connection = connection; }
    public INetworkManager getListener() { return connection; }
    public void register(ConfigurationTask task) { tasks.add(task); }
    public Queue<ConfigurationTask> getConfigurationTasks() { return new ArrayDeque<>(tasks); }
}
