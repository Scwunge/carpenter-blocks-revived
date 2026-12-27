package com.carpentersblocks.client.frame;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.block.slope.SlopeItem;
import com.carpentersblocks.block.slope.SlopeKind;

/**
 * The slope item's model ({@code "type": "carpentersblocks:slope"} in its item definition): the JSON model it names
 * supplies the transforms, lighting and particle, and each kind draws its display slope's bare frame, chosen from the
 * stack's {@code slope_kind} component. The loaders register {@link #MAP_CODEC} under {@link #TYPE}.
 */
public final class SlopeItemModel implements ItemModel {

    public static final Identifier TYPE = CarpentersBlocks.id("slope");
    public static final MapCodec<Unbaked> MAP_CODEC = Identifier.CODEC.fieldOf("model")
            .xmap(Unbaked::new, Unbaked::model);

    private final ModelRenderProperties properties;
    /** Built on first use, once the block atlas holds the frame's sprites. */
    private final Map<SlopeKind, Shown> kinds = new EnumMap<>(SlopeKind.class);

    private record Shown(List<BakedQuad> quads, Vector3fc[] extents) {}

    private SlopeItemModel(ModelRenderProperties properties) {
        this.properties = properties;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver,
            ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        SlopeKind kind = SlopeItem.kind(item);
        output.appendModelIdentityElement(this);
        output.appendModelIdentityElement(kind);
        Shown shown = shown(kind);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setExtents(shown::extents);
        layer.setRenderType(Sheets.cutoutBlockSheet());
        properties.applyToLayer(layer, displayContext);
        layer.prepareQuadList().addAll(shown.quads());
    }

    private synchronized Shown shown(SlopeKind kind) {
        return kinds.computeIfAbsent(kind, k -> {
            FrameMesh mesh = new FrameMesh();
            SlopeFrames.build(k.display, mesh);
            List<BakedQuad> quads = new ArrayList<>();
            quads.addAll(mesh.quads(null).stream().map(quad -> quad.quad().quad()).toList());
            for (Direction direction : Direction.values()) {
                quads.addAll(mesh.quads(direction).stream().map(quad -> quad.quad().quad()).toList());
            }
            return new Shown(List.copyOf(quads), BlockModelWrapper.computeExtents(quads));
        });
    }

    /** The item definition's entry: the JSON model whose display settings the slope uses. */
    public record Unbaked(Identifier model) implements ItemModel.Unbaked {
        @Override
        public void resolveDependencies(Resolver resolver) {
            resolver.markDependency(model);
        }

        @Override
        public ItemModel bake(BakingContext context) {
            ModelBaker baker = context.blockModelBaker();
            ResolvedModel resolved = baker.getModel(model);
            return new SlopeItemModel(
                    ModelRenderProperties.fromResolvedModel(baker, resolved, resolved.getTopTextureSlots()));
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }
}
