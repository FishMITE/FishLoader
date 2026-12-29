package net.neoforged.neoforge.client.extensions.common;

import net.minecraft.*;
import net.minecraft.resources.Identifier;

public interface IClientItemExtensions {
    static IClientItemExtensions of(ItemStack stack) { return of(stack.getItem()); }
    static IClientItemExtensions of(Item value) { return RegisterClientExtensionsEvent.ITEMS.get(value); }

    record RenderContext(ItemStack stack,EntityLivingBase holder,String display,float partialTick) {
        public World world() { return holder==null ? Minecraft.getMinecraft().theWorld : holder.worldObj; }
        public TextureManager textures() { return Minecraft.getMinecraft().getTextureManager(); }
    }

    @FunctionalInterface
    interface ItemRenderer {
        void render(RenderContext context);
    }

    /** Return null to draw the baked model or vanilla item for this display context. */
    default ItemRenderer getCustomRenderer(ItemStack stack,String display) { return null; }

    default boolean shouldBobAsEntity(ItemStack stack) { return true; }
    default Identifier getTooltipTexture(ItemStack stack) { return null; }
    default FontRenderer getTooltipFont(ItemStack stack, FontRenderer fallback) { return fallback; }

    default boolean shouldSpreadAsEntity(ItemStack stack) { return true; }

    /** Return true to replace the native swing, equip and use transforms on the current GL matrix. */
    default boolean applyCustomHandTransform(EntityPlayer player, ItemStack stack, float partialTick,
            float equipProgress, float swingProgress) { return false; }

    @FunctionalInterface
    interface ArmPose {
        void apply(ModelBiped model, EntityLivingBase entity, ItemStack stack, float ageInTicks);
    }

    default ArmPose getArmPose(EntityLivingBase entity, ItemStack stack) { return null; }

    /** Armor slots follow InventoryPlayer, from boots (0) to helmet (3). */
    default ModelBiped getHumanoidArmorModel(ItemStack stack, int slot, ModelBiped original) { return original; }
    default ModelBase getGenericArmorModel(ItemStack stack, int slot, ModelBiped original) {
        return getHumanoidArmorModel(stack, slot, original);
    }
    default void setupModelAnimations(EntityLivingBase entity, ItemStack stack, int slot, ModelBase model, float partialTick) {}
    default ResourceLocation getArmorTexture(ItemStack stack, int slot, boolean overlay, ResourceLocation original) {
        return original;
    }
    default int getArmorLayerTintColor(ItemStack stack, int slot, int layer, int fallback) { return fallback; }
    default void renderFirstPersonOverlay(ItemStack stack, int slot, EntityPlayer player, GuiIngame gui, float partialTick) {}
}
