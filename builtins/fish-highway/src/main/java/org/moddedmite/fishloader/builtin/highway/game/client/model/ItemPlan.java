package org.moddedmite.fishloader.builtin.highway.game.client.model;

import java.util.*;
import com.google.gson.*;
import net.neoforged.neoforge.client.event.ModelEvent.*;
import net.minecraft.*;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;

/** Compile all branches once. Leaf indices share the inventory sprite row in the baking event. */
final class ItemPlan {
    record Leaf(int offset, Model model, Geometry mesh, Map<String,Pose> display) {}
    interface Node { void select(ItemContext ctx, List<Leaf> out); }
    private static final Node EMPTY = (ctx,out) -> {};
    private final List<Identifier> textures = new ArrayList<>();
    private final List<Model> parts = new ArrayList<>();
    private final ModelResolver resolver;
    private final boolean block;
    private boolean dynamic;
    private final Node root;

    ItemPlan(ModelResolver resolver, JsonObject definition, boolean block) {
        this.resolver=resolver;
        this.block=block;
        root=node(definition.getAsJsonObject("model"));
    }

    Model inventory() {
        if (textures.isEmpty()) return Meshes.empty();
        if (!dynamic && parts.size()==1) return parts.getFirst();
        if (block && !dynamic) return Meshes.combine(parts);
        return new Model(textures);
    }

    record Draw(List<Icon> icons, Geometry geometry, Map<String,Pose> display) {}
    interface Baked { List<Draw> select(ItemContext ctx); }

    Baked bake(List<Icon> icons,Geometry replacement) {
        if (replacement!=null) {
            var draw=new Draw(icons,replacement,parts.isEmpty()?Map.of():resolver.displays.getOrDefault(parts.getFirst(),Map.of()));
            return ctx->List.of(draw);
        }
        if (!dynamic && parts.stream().allMatch(p->!resolver.displays.containsKey(p) && p.geometry()==null))
            return null;
        var selector=root;
        return ctx->{
            var selected=new ArrayList<Leaf>();
            selector.select(ctx,selected);
            var draws=new ArrayList<Draw>();
            for (var leaf : selected) {
                var model=leaf.model;
                var sprites=icons.subList(leaf.offset,leaf.offset+model.textures().size());
                draws.add(new Draw(sprites,leaf.mesh,leaf.display));
            }
            return draws;
        };
    }

    private Node node(JsonObject json) {
        String type=ModelResolver.id(json.get("type").getAsString()).toString();
        switch(type) {
            case "minecraft:model" -> {
                var model=resolver.resolve(ModelResolver.id(json.get("model").getAsString()));
                if (block && model.geometry()==null && model.textures().size()!=6)
                    throw new IllegalArgumentException("Invalid block item");
                var leaf=new Leaf(textures.size(),model,block?Meshes.geometry(model):model.geometry(),resolver.displays.getOrDefault(model,Map.of()));
                textures.addAll(model.textures());
                parts.add(model);
                return (ctx,out)->out.add(leaf);
            }
            case "minecraft:composite" -> {
                var children=new ArrayList<Node>();
                for (var child:json.getAsJsonArray("models")) children.add(node(child.getAsJsonObject()));
                if (children.isEmpty()) dynamic=true;
                return (ctx,out)->children.forEach(n->n.select(ctx,out));
            }
            case "minecraft:empty" -> { dynamic=true; return EMPTY; }
        }
        dynamic=true;
        var property=property(json);
        if (type.equals("minecraft:condition")) {
            var yes=node(json.getAsJsonObject("on_true"));
            var no=node(json.getAsJsonObject("on_false"));
            return (ctx,out)->(Boolean.TRUE.equals(property.value(ctx))?yes:no).select(ctx,out);
        }
        var fallback=json.has("fallback")?node(json.getAsJsonObject("fallback")):EMPTY;
        if (type.equals("minecraft:select")) {
            var cases=new HashMap<String,Node>();
            for (var entry:json.getAsJsonArray("cases")) {
                var row=entry.getAsJsonObject();
                var branch=node(row.getAsJsonObject("model"));
                var when=row.get("when");
                Iterable<JsonElement> keys=when.isJsonArray()?when.getAsJsonArray():List.of(when);
                for (var k:keys) if (cases.put(k.getAsString(),branch)!=null)
                    throw new IllegalArgumentException("Duplicate case "+k);
            }
            return (ctx,out)->cases.getOrDefault(String.valueOf(property.value(ctx)),fallback).select(ctx,out);
        }
        if (!type.equals("minecraft:range_dispatch")) throw new IllegalArgumentException("Unknown model node "+type);
        double scale=json.has("scale")?json.get("scale").getAsDouble():1;
        var ranges=new TreeMap<Double,Node>();
        for (var entry:json.getAsJsonArray("entries")) {
            var row=entry.getAsJsonObject();
            double n=row.get("threshold").getAsDouble();
            if (!Double.isFinite(n) || ranges.put(n,node(row.getAsJsonObject("model")))!=null)
                throw new IllegalArgumentException("Invalid threshold "+n);
        }
        return (ctx,out)->{
            var value=property.value(ctx);
            var match=value instanceof Number n?ranges.floorEntry(n.doubleValue()*scale):null;
            (match==null?fallback:match.getValue()).select(ctx,out);
        };
    }

    private static boolean using(ItemContext c) {
        return c.holder() instanceof EntityPlayer p && p.getItemInUse()==c.stack();
    }

    private static ItemProperty property(JsonObject json) {
        var id=ModelResolver.id(json.get("property").getAsString());
        boolean normalize=!json.has("normalize") || json.get("normalize").getAsBoolean();
        return switch(id.toString()) {
            case "minecraft:custom_model_data" -> {
                int index = json.has("index") ? json.get("index").getAsInt() : 0;
                if (index < 0 || index >= 256) throw new IllegalArgumentException("Invalid custom model index");
                String node = ModelResolver.id(json.get("type").getAsString()).getPath();
                yield context -> {
                    var data = context.stack().get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
                    if (data == null) return null;
                    List<?> values = switch (node) {
                        case "condition" -> data.flags();
                        case "select" -> data.strings();
                        default -> data.floats();
                    };
                    return index < values.size() ? values.get(index) : null;
                };
            }
            case "minecraft:display_context" -> ItemContext::display;
            case "minecraft:damaged" -> c->c.stack().isItemDamaged();
            case "minecraft:enchanted" -> c->c.stack().isItemEnchanted();
            case "minecraft:using_item" -> ItemPlan::using;
            case "minecraft:selected" -> c->c.holder() instanceof EntityPlayer p && p.getHeldItemStack()==c.stack();
            case "minecraft:count" -> c->c.stack().stackSize/(normalize?Math.max(1d,c.stack().getMaxStackSize()):1d);
            case "minecraft:damage","minecraft:remaining_durability" -> c->{
                var s=c.stack();
                int max=s.getMaxDamage();
                int damage=s.getItemDamage();
                return (id.getPath().equals("damage")?damage:max-damage)/(normalize?Math.max(1d,max):1d);
            };
            case "minecraft:use_duration","minecraft:pull" -> c->{
                int ticks=using(c)?((EntityPlayer)c.holder()).getItemInUseDuration():0;
                if (id.getPath().equals("pull"))
                    return using(c) && c.stack().getItem() instanceof ItemBow
                            ? ItemBow.getFractionPulled(c.stack(),((EntityPlayer)c.holder()).getItemInUseCount()) : 0f;
                return ticks;
            };
            case "minecraft:has_component","minecraft:component" -> {
                var key=DATA_COMPONENT_TYPE.getValueOrThrow(ModelResolver.id(json.get("component").getAsString()));
                yield c->{
                    var holder=(DataComponentHolder)(Object)c.stack();
                    return id.getPath().equals("component")?holder.get(key):holder.has(key);
                };
            }
            default -> Objects.requireNonNull(ModelEvent.property(id),"Unknown property "+id);
        };
    }
}
