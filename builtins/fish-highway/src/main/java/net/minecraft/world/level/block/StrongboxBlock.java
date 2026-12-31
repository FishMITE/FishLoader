package net.minecraft.world.level.block;

import net.minecraft.Block;
import net.minecraft.BlockStrongbox;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

import java.util.Objects;

public class StrongboxBlock extends BlockStrongbox {
    private final Identifier chestTexture;
    private final String particleTexture;
    private String containerTitleKey;

    public StrongboxBlock(Material material) {
        this(material, null, null, null);
    }

    public StrongboxBlock(Material material, Identifier chestTexture) {
        this(material, chestTexture, null, null);
    }

    public StrongboxBlock(Material material, Identifier chestTexture, String particleTexture) {
        this(material, chestTexture, particleTexture, null);
    }

    public StrongboxBlock(Material material, Identifier chestTexture, String particleTexture, String containerTitleKey) {
        super(ConstructionContext.takeBlockId(), Objects.requireNonNull(material, "material"));
        Identifier id = ConstructionContext.currentName();
        this.chestTexture = chestTexture != null
                ? chestTexture
                : Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/entity/chest/" + id.getPath() + ".png");
        this.particleTexture = ConstructionContext.defaultTexture(particleTexture);
        this.containerTitleKey = containerTitleKey;
        setStepSound(Block.soundMetalFootstep);
        setUnlocalizedName(ConstructionContext.defaultName());
        setTextureName(this.particleTexture);
    }

    public Identifier chestTexture() {
        return chestTexture;
    }

    public String containerTitleKey() {
        return containerTitleKey;
    }

    public StrongboxBlock setContainerTitleKey(String containerTitleKey) {
        this.containerTitleKey = containerTitleKey;
        return this;
    }

    @Override
    public void registerIcons(IconRegister register) {
        this.blockIcon = register.registerIcon(this.particleTexture);
    }
}
