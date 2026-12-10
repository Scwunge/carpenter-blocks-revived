package com.carpentersblocks.client.frame;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.block.barrier.Box;
import com.carpentersblocks.block.design.DesignList;
import com.carpentersblocks.block.flowerpot.CarpentersFlowerPotBlock;
import com.carpentersblocks.block.flowerpot.FlowerPotBlockEntity;
import com.carpentersblocks.block.flowerpot.PotGeometry;
import com.carpentersblocks.block.flowerpot.PotPlants;
import com.carpentersblocks.client.CoverTint;
import com.carpentersblocks.client.SlopeSelectClient;
import com.carpentersblocks.network.EnrichPlantPayload;

/**
 * Frame mesh of the Carpenter's Flower Pot, from {@link PotGeometry}. The pot takes the cover, or shows its design in
 * the cover's place; the soil and the plant are drawn from their own block models, tinted through {@link CoverTint},
 * as the original's {@code BlockHandlerCarpentersFlowerPot}.
 */
public final class FlowerPotFrames {

    private static final Identifier SOLID = CarpentersBlocks.id("block/general/solid");

    /** Tint indexes of the soil's and plant's quads, before {@link CoverTint#custom}: the model's tint index plus this. */
    private static final int SOIL_TINT = 0, PLANT_TINT = 8, TINT_INDEX_MASK = 7;
    /** The richer green of a fertilized plant, as the original's 0.45, 0.80, 0.30. */
    private static final int FERTILIZED_COLOR = 0x73CC4D;
    /** Plants drawn at three quarters of their size, as the original's {@code REDUCED_SCALE}. */
    private static final float REDUCED_SCALE = 0.75F;

    private static final long SEED = 42L;

    private FlowerPotFrames() {}

    /** What the pot looks like beyond its state. */
    private record Look(String design, @Nullable BlockState soil, @Nullable BlockState plant, int angle) {}

    public static final FrameBuilder POT = new FrameBuilder() {
        @Override
        @Nullable
        public Object renderKey(BlockAndTintGetter level, BlockPos pos, BlockState state) {
            if (!(level.getBlockEntity(pos) instanceof FlowerPotBlockEntity pot)) {
                return null;
            }
            String design = DesignList.FLOWER_POT.isValid(pot.getDesign()) ? pot.getDesign() : "";
            return new Look(design, pot.hasSoil() ? PotPlants.soilState(pot.getSoil()) : null,
                    PotPlants.plantState(pot.getPlant()), pot.getAngle());
        }

        @Override
        public void build(BlockState state, @Nullable Object key, FrameMesh mesh) {
            Look look = key instanceof Look l ? l : new Look("", null, null, 0);
            for (Box box : PotGeometry.POT) {
                if (look.design().isEmpty()) {
                    mesh.box((float) box.x1() / 16, (float) box.y1() / 16, (float) box.z1() / 16,
                            (float) box.x2() / 16, (float) box.y2() / 16, (float) box.z2() / 16, SOLID);
                } else {
                    FixedQuads.box(mesh, box, DesignList.FLOWER_POT.texture(look.design()), FixedQuads.NO_TINT);
                }
            }
            if (look.soil() != null) {
                addBlockBoxes(mesh, look.soil(), List.of(PotGeometry.SOIL), SOIL_TINT);
            }
            if (look.plant() != null) {
                addPlant(mesh, look.plant(), look.angle());
            }
        }
    };

    /** Boxes drawn with a block's face sprites and tints, as the original drew soil and stacked plants. */
    private static void addBlockBoxes(FrameMesh mesh, BlockState block, List<Box> boxes, int tintBase) {
        List<BlockStateModelPart> parts = Quads.parts(block, RandomSource.create(), SEED);
        for (Direction face : Direction.values()) {
            List<BakedQuad> quads = Quads.quads(parts, face);
            for (Box box : boxes) {
                for (BakedQuad quad : quads) {
                    BakedQuad drawn = FixedQuads.face(box, face, quad.materialInfo().sprite(), FixedQuads.NO_TINT);
                    mesh.fixed(quad.materialInfo().isTinted()
                            ? Quads.withTint(drawn, tint(tintBase, quad.materialInfo().tintIndex()))
                            : drawn);
                }
            }
        }
    }

    private static int tint(int tintBase, int modelTintIndex) {
        return CoverTint.custom(tintBase | modelTintIndex & TINT_INDEX_MASK);
    }

    private static void addPlant(FrameMesh mesh, BlockState plant, int angle) {
        switch (PotPlants.profile(plant)) {
            case STACKED -> addBlockBoxes(mesh, plant, PotGeometry.STACKED, PLANT_TINT);
            case FULL -> addModel(mesh, plant, 1.0F, 0, angle);
            case REDUCED -> addModel(mesh, plant, REDUCED_SCALE, 0, angle);
            case DOUBLE -> {
                addModel(mesh, plant, REDUCED_SCALE, 0, angle);
                if (plant.hasProperty(DoublePlantBlock.HALF)) {
                    addModel(mesh, plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), REDUCED_SCALE,
                            REDUCED_SCALE, angle);
                }
            }
        }
    }

    /**
     * A plant's own model, shrunk to {@code scale} about the middle of the floor, raised onto the soil (and by
     * {@code lift}, block units), and turned by the angle it was planted at.
     */
    private static void addModel(FrameMesh mesh, BlockState plant, float scale, float lift, int angle) {
        List<BlockStateModelPart> parts = Quads.parts(plant, RandomSource.create(), SEED);
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction face : Direction.values()) {
            quads.addAll(Quads.quads(parts, face));
        }
        quads.addAll(Quads.quads(parts, null));

        float radians = PotGeometry.radians(angle);
        float cos = (float) Math.cos(radians), sin = (float) Math.sin(radians);
        float base = (float) PotGeometry.PLANT_BASE / 16 + lift;
        for (BakedQuad quad : quads) {
            Vector3fc[] positions = Quads.positions(quad);
            Vector3f[] turned = new Vector3f[4];
            for (int i = 0; i < 4; ++i) {
                float x = (positions[i].x() - 0.5F) * scale;
                float y = positions[i].y() * scale + base;
                float z = (positions[i].z() - 0.5F) * scale;
                turned[i] = new Vector3f(x * cos - z * sin + 0.5F, y, x * sin + z * cos + 0.5F);
            }
            Direction direction = quad.direction();
            if (direction.getAxis() != Direction.Axis.Y) {
                float dx = direction.getStepX(), dz = direction.getStepZ();
                direction = Direction.getApproximateNearest(dx * cos - dz * sin, 0, dx * sin + dz * cos);
            }
            BakedQuad.MaterialInfo material = quad.materialInfo();
            if (material.isTinted()) {
                material = Quads.material(material.sprite(), material.layer(),
                        tint(PLANT_TINT, material.tintIndex()), material.shade(), material.lightEmission());
            }
            mesh.fixed(Quads.bake(turned, Quads.uvs(quad), direction, material));
        }
    }

    /** Client hooks: the tint of the soil and plant, and asking the server to fertilize a tintable plant. */
    public static void registerClient(CarpentersFlowerPotBlock block) {
        CoverTint.registerCustom(block, (state, level, pos, tint) -> {
            if (!(level.getBlockEntity(pos) instanceof FlowerPotBlockEntity pot)) {
                return -1;
            }
            boolean plant = (tint & PLANT_TINT) != 0;
            BlockState inside = plant ? PotPlants.plantState(pot.getPlant()) : PotPlants.soilState(pot.getSoil());
            if (inside == null) {
                return -1;
            }
            if (plant && pot.isFertilized()) {
                return 0xFF000000 | FERTILIZED_COLOR;
            }
            return CoverTint.vanilla(inside, tint & TINT_INDEX_MASK, level, pos);
        });
        CarpentersFlowerPotBlock.requestEnrich = (level, pos) -> {
            if (!(level.getBlockEntity(pos) instanceof FlowerPotBlockEntity pot)) {
                return false;
            }
            BlockState plant = PotPlants.plantState(pot.getPlant());
            if (plant == null || !CoverTint.isTinted(plant, 0)) {
                return false;
            }
            SlopeSelectClient.sender.accept(new EnrichPlantPayload(pos));
            return true;
        };
    }
}
