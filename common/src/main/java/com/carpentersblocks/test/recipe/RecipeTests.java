package com.carpentersblocks.test.recipe;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.config.CBConfig;
import com.carpentersblocks.recipe.ConfiguredShapedRecipe;
import com.carpentersblocks.registry.TileContent;
import com.carpentersblocks.test.CBGameTest;

/** Recipe quantities: configured shaped recipes take their count from the config option when loaded. */
public class RecipeTests {

    private static final String TILE_RECIPE = """
            {"type": "carpentersblocks:configured_shaped", "category": "misc", "pattern": ["XXX", "YYY"],
             "key": {"X": "minecraft:terracotta", "Y": "carpentersblocks:carpenters_block"},
             "result": {"id": "carpentersblocks:carpenters_tile", "count": 12},
             "quantity_option": "recipeQuantityTile"}""";

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
    }

    /** What crafting the recipe from the first item of each ingredient gives. */
    private static ItemStack result(ShapedRecipe recipe) {
        List<ItemStack> grid = recipe.getIngredients().stream()
                .map(slot -> slot.map(ingredient -> new ItemStack(ingredient.items().findFirst().orElseThrow()))
                        .orElse(ItemStack.EMPTY))
                .toList();
        return recipe.assemble(CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid),
                RegistryAccess.EMPTY);
    }

    @CBGameTest
    public void loadedRecipesGiveTheDefaultCount(GameTestHelper helper) {
        RecipeHolder<?> holder = helper.getLevel().getServer().getRecipeManager()
                .byKey(ResourceKey.create(Registries.RECIPE, CarpentersBlocks.id("carpenters_tile"))).orElse(null);
        check(helper, holder != null && holder.value() instanceof ShapedRecipe, "the tile recipe is loaded, shaped");
        check(helper, holder.value().getSerializer() == RecipeSerializer.SHAPED_RECIPE, "syncs as vanilla shaped");
        int count = result((ShapedRecipe) holder.value()).getCount();
        check(helper, count == CBConfig.recipeQuantityTile, "default count: " + count);
        helper.succeed();
    }

    @CBGameTest
    public void countFollowsTheOption(GameTestHelper helper) {
        int saved = CBConfig.recipeQuantityTile;
        try {
            CBConfig.recipeQuantityTile = 3;
            JsonObject json = JsonParser.parseString(TILE_RECIPE).getAsJsonObject();
            ConfiguredShapedRecipe recipe = ConfiguredShapedRecipe.CODEC.codec()
                    .parse(helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), json)
                    .getOrThrow();
            ItemStack result = result(recipe);
            check(helper, result.is(TileContent.CARPENTERS_TILE_ITEM) && result.getCount() == 3, "3 tiles");
            json.addProperty("quantity_option", "enableTile");
            check(helper, ConfiguredShapedRecipe.CODEC.codec().parse(
                    helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), json).isError(),
                    "a true/false option is refused");
        } finally {
            CBConfig.recipeQuantityTile = saved;
        }
        helper.succeed();
    }

    /** Every recipe has vanilla's unlock advancement, in the folder of its crafting book category. */
    @CBGameTest
    public void everyRecipeHasAnUnlockAdvancement(GameTestHelper helper) {
        int recipes = 0;
        for (RecipeHolder<?> holder : helper.getLevel().getServer().getRecipeManager().getRecipes()) {
            Identifier id = holder.id().identifier();
            if (!id.getNamespace().equals(CarpentersBlocks.MOD_ID)) {
                continue;
            }
            ++recipes;
            check(helper, holder.value() instanceof CraftingRecipe, id + " is a crafting recipe");
            String folder = switch (((CraftingRecipe) holder.value()).category()) {
                case BUILDING -> "building_blocks";
                case EQUIPMENT -> "tools";
                case REDSTONE -> "redstone";
                case MISC -> "misc";
            };
            Identifier advancementId = CarpentersBlocks.id("recipes/" + folder + "/" + id.getPath());
            AdvancementHolder advancement = helper.getLevel().getServer().getAdvancements().get(advancementId);
            check(helper, advancement != null, "no advancement " + advancementId);
            check(helper, advancement.value().rewards().recipes().contains(holder.id()), advancementId + " unlocks " + id);
            check(helper, advancement.value().criteria().containsKey("has_the_recipe"), advancementId + " criteria");
        }
        check(helper, recipes > 0, "found the recipes");
        helper.succeed();
    }
}
