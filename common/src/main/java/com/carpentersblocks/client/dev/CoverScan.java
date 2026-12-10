package com.carpentersblocks.client.dev;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.slf4j.Logger;

import com.carpentersblocks.block.coverable.AttributeItems;
import com.carpentersblocks.client.frame.Quads;
import com.mojang.logging.LogUtils;

/**
 * Dev-only, for AutoShots' {@code coverscan}: tries every non-vanilla block item as a cover, as a player holding it
 * would, and reports which are refused and why, and which accepted covers would draw a face blank or untextured.
 * Columns: id, verdict, detail.
 */
final class CoverScan {

    private static final Logger LOGGER = LogUtils.getLogger();

    private CoverScan() {}

    static void write(Minecraft mc, Path file) {
        List<String> rows = new ArrayList<>();
        Map<String, int[]> perMod = new TreeMap<>(); // accepted, refused, faulty
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(BlockPos.ZERO), Direction.UP, BlockPos.ZERO, false);
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (!(item instanceof BlockItem blockItem) || id.getNamespace().equals("minecraft")
                    || id.getNamespace().equals("carpentersblocks")) {
                continue;
            }
            int[] counts = perMod.computeIfAbsent(id.getNamespace(), k -> new int[3]);
            String verdict;
            String detail;
            try {
                BlockState cover = AttributeItems.coverStateFor(new ItemStack(item), mc.player,
                        InteractionHand.MAIN_HAND, hit);
                if (cover == null) {
                    verdict = "refused";
                    detail = refusal(blockItem.getBlock());
                    ++counts[1];
                } else {
                    detail = modelProblems(mc, cover);
                    verdict = detail.isEmpty() ? "ok" : "faulty";
                    ++counts[detail.isEmpty() ? 0 : 2];
                }
            } catch (RuntimeException e) {
                verdict = "error";
                detail = e.toString();
                ++counts[2];
            }
            rows.add(id + "\t" + verdict + "\t" + detail);
        }
        List<String> out = new ArrayList<>();
        out.add("# mod\taccepted\trefused\tfaulty");
        perMod.forEach((mod, c) -> out.add("# " + mod + "\t" + c[0] + "\t" + c[1] + "\t" + c[2]));
        out.add("id\tverdict\tdetail");
        out.addAll(rows);
        try {
            Files.write(file, out);
            LOGGER.info("autoshots: coverscan wrote {} blocks to {}", rows.size(), file);
        } catch (IOException e) {
            LOGGER.error("autoshots: can't write {}", file, e);
        }
    }

    /** Why the cover checks turn a block down: the first rule it fails. */
    private static String refusal(Block block) {
        BlockState state = block.defaultBlockState();
        StringBuilder why = new StringBuilder(block.getClass().getName());
        if (block instanceof EntityBlock) {
            why.append(" | block entity");
        }
        try {
            if (state.getRenderShape() != RenderShape.MODEL) {
                why.append(" | render shape ").append(state.getRenderShape());
            }
            if (!Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) {
                why.append(" | not a full cube");
            }
        } catch (RuntimeException e) {
            why.append(" | shape query threw ").append(e.getClass().getSimpleName());
        }
        return why.toString();
    }

    /** Faces the cover would draw blank (no quads facing that way) or with the missing texture. */
    private static String modelProblems(Minecraft mc, BlockState cover) {
        BlockStateModel model = Quads.model(cover);
        if (model == mc.getModelManager().getBlockStateModelSet().missingModel()) {
            return "missing model";
        }
        List<BlockStateModelPart> parts = Quads.parts(cover, RandomSource.create(42L), 42L);
        List<BakedQuad> general = Quads.quads(parts, null);
        StringBuilder problems = new StringBuilder();
        for (Direction face : Direction.values()) {
            List<BakedQuad> quads = new ArrayList<>(Quads.quads(parts, face));
            for (BakedQuad quad : general) {
                if (quad.direction() == face) {
                    quads.add(quad);
                }
            }
            if (quads.isEmpty()) {
                problems.append(face).append(" blank; ");
            } else if (quads.stream().allMatch(quad -> quad.materialInfo().sprite().contents().name()
                    .equals(MissingTextureAtlasSprite.getLocation()))) {
                problems.append(face).append(" missing texture; ");
            }
        }
        return problems.toString();
    }
}
