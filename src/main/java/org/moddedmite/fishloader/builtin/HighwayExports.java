package org.moddedmite.fishloader.builtin;

import java.util.Set;
import java.util.stream.Stream;

/** Exact external class names provided by fish-highway, never by the MITE jar. */
public final class HighwayExports {
    public static final Set<String> PARENT = Set.of(
            "net.minecraft.world.level.storage.ValueInput",
            "net.minecraft.world.level.storage.ValueOutput",
            "net.neoforged.neoforge.attachment.IAttachmentSerializer",
            "net.neoforged.neoforge.attachment.IAttachmentCopyHandler",
            "net.neoforged.neoforge.attachment.AttachmentSyncHandler",
            "net.neoforged.neoforge.attachment.SessionData",
            "net.neoforged.neoforge.attachment.AttachmentType",
            "net.neoforged.neoforge.attachment.IAttachmentHolder",
            "net.neoforged.neoforge.attachment.AttachmentHolder",
            "net.neoforged.neoforge.registries.IRegistryExtension",
            "net.neoforged.neoforge.registries.datamaps.DataMapType",
            "net.neoforged.neoforge.registries.datamaps.AdvancedDataMapType",
            "net.neoforged.neoforge.registries.datamaps.DataMapValueMerger",
            "net.neoforged.neoforge.registries.datamaps.DataMapValueRemover",
            "net.neoforged.neoforge.registries.datamaps.DataMapEntry",
            "net.neoforged.neoforge.registries.datamaps.DataMapFile",
            "net.neoforged.neoforge.registries.datamaps.IWithData",
            "net.neoforged.neoforge.registries.NeoForgeRegistries",
            "net.neoforged.neoforge.common.conditions.AlwaysCondition",
            "net.neoforged.neoforge.common.conditions.AndCondition",
            "net.neoforged.neoforge.common.conditions.ConditionContext",
            "net.neoforged.neoforge.common.conditions.ConditionalOps",
            "net.neoforged.neoforge.common.conditions.ICondition",
            "net.neoforged.neoforge.common.conditions.ModLoadedCondition",
            "net.neoforged.neoforge.common.conditions.NeoForgeConditions",
            "net.neoforged.neoforge.common.conditions.NeverCondition",
            "net.neoforged.neoforge.common.conditions.NotCondition",
            "net.neoforged.neoforge.common.conditions.OrCondition",
            "net.neoforged.neoforge.common.conditions.RegisteredCondition",
            "net.neoforged.neoforge.common.conditions.TagEmptyCondition",
            "net.neoforged.neoforge.common.conditions.WithConditions",
            "org.moddedmite.fishloader.builtin.id_extend.api.PacketIds",
            "net.minecraft.network.codec.StreamCodec",
            "net.minecraft.network.codec.ByteBufCodecs",
            "net.minecraft.resources.Identifier",
            "net.minecraft.resources.ResourceKey",
            "net.minecraft.resources.RegistryOps",
            "net.minecraft.resources.RegistryFixedCodec",
            "net.minecraft.core.RegistryCodecs",
            "net.minecraft.core.component.DataComponentType",
            "net.minecraft.core.component.DataComponentHolder",
            "net.minecraft.core.component.MutableDataComponentHolder",
            "net.minecraft.core.component.DataComponentMap",
            "net.minecraft.core.component.DataComponentPatch",
            "net.minecraft.core.component.PatchedDataComponentMap",
            "net.minecraft.core.component.TypedDataComponent",
            "net.minecraft.core.Holder",
            "net.minecraft.core.HolderLookup",
            "net.minecraft.core.RegistrySetBuilder",
            "net.minecraft.data.worldgen.BootstrapContext",
            "net.minecraft.core.HolderSet",
            "net.minecraft.tags.TagKey",
            "net.minecraft.tags.TagFile",
            "net.minecraft.core.IdMap",
            "net.minecraft.core.Registry",
            "net.minecraft.core.WritableRegistry",
            "net.minecraft.core.MappedRegistry");

    public static final Set<String> KNOT = Set.of(
            "net.minecraft.network.syncher.EntityDataAccessor",
            "net.minecraft.network.syncher.EntityDataSerializer",
            "net.minecraft.network.syncher.EntityDataSerializers",
            "net.minecraft.network.syncher.SynchedEntityData",
            "net.neoforged.neoforge.common.extensions.ILevelExtension",
            "net.neoforged.neoforge.common.extensions.IEntityExtension",
            "net.neoforged.neoforge.common.extensions.IItemStackExtension",
            "net.minecraft.world.entity.EntityTypes",
            "net.minecraft.world.entity.EntityType",
            "net.minecraft.world.entity.SpawnData",
            "net.minecraft.world.level.block.entity.BlockEntityType",
            "net.minecraft.world.level.block.EntityBlock",
            "net.minecraft.world.entity.MobCategory",
            "net.minecraft.Item$Properties",
            "net.minecraft.world.level.block.state.BlockBehaviour",
            "net.minecraft.world.level.block.state.BlockState",
            "net.minecraft.world.level.block.state.StateDefinition",
            "net.minecraft.world.level.block.state.BlockStateAccess",
            "net.minecraft.world.level.block.state.properties.Property",
            "net.minecraft.world.level.block.state.properties.BooleanProperty",
            "net.minecraft.world.level.block.state.properties.IntegerProperty",
            "net.minecraft.world.level.block.state.properties.EnumProperty",
            "net.minecraft.core.Direction",
            "net.neoforged.neoforge.capabilities.BaseCapability",
            "net.neoforged.neoforge.capabilities.CapabilityRegistry",
            "net.neoforged.neoforge.capabilities.ICapabilityProvider",
            "net.neoforged.neoforge.capabilities.IBlockCapabilityProvider",
            "net.neoforged.neoforge.capabilities.BlockCapability",
            "net.neoforged.neoforge.capabilities.EntityCapability",
            "net.neoforged.neoforge.capabilities.ItemCapability",
            "net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent",
            "net.neoforged.neoforge.capabilities.CapabilityHooks",
            "net.neoforged.neoforge.capabilities.BlockCapabilityCache",
            "net.neoforged.neoforge.capabilities.CapabilityListenerHolder",
            "net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener",
            "net.minecraft.core.BlockPos",
            "net.minecraft.world.level.WorldBlockStateAccess",
            "net.minecraft.nbt.NbtOps",
            "net.minecraft.core.registries.Registries",
            "net.minecraft.core.registries.BuiltInRegistries");

    private HighwayExports() {}

    public static String family(String name) {
        if (KNOT.contains(name)) return name;
        int nested = name.indexOf('$');
        return nested < 0 ? name : name.substring(0, nested);
    }

    public static Stream<String> names() {
        return Stream.concat(PARENT.stream(), KNOT.stream());
    }
}
