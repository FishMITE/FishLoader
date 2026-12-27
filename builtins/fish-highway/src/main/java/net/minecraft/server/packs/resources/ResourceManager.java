package net.minecraft.server.packs.resources;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;

/** Read-only server JSON resources. Locations include the directory and .json suffix. */
public interface ResourceManager {
    Optional<Resource> getResource(Identifier location);
    List<Resource> getResourceStack(Identifier location);
    Map<Identifier, Resource> listResources(String directory, Predicate<Identifier> filter);
    Map<Identifier, List<Resource>> listResourceStacks(String directory, Predicate<Identifier> filter);
}
