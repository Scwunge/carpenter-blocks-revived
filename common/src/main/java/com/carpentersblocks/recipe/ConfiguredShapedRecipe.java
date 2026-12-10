package com.carpentersblocks.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import com.carpentersblocks.config.ConfigOptions;
import com.carpentersblocks.config.ConfigOptions.Option;

/**
 * A shaped recipe whose output count is a config option ({@code recipeQuantity*}), as the original's recipe quantity
 * settings. The count is read when the recipe is loaded, so {@code /reload} picks up a changed option.
 * <p>
 * Written like a vanilla shaped recipe with {@code "type": "carpentersblocks:configured_shaped"} and a
 * {@code "quantity_option"} naming the option. Once loaded it is an ordinary shaped recipe: it reports vanilla's
 * serializer, so clients and recipe viewers receive a plain shaped recipe with the configured count.
 */
public class ConfiguredShapedRecipe extends ShapedRecipe {

    private static final Codec<Option> QUANTITY_OPTION = Codec.STRING.comapFlatMap(ConfiguredShapedRecipe::option,
            Option::key);

    public static final MapCodec<ConfiguredShapedRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.unconfiguredResult),
            QUANTITY_OPTION.fieldOf("quantity_option").forGetter(recipe -> recipe.quantityOption))
            .apply(instance, ConfiguredShapedRecipe::new));

    /** The stream codec is never used: the recipe syncs as a vanilla shaped recipe (see {@link #getSerializer}). */
    public static final RecipeSerializer<ConfiguredShapedRecipe> SERIALIZER = new RecipeSerializer<>(CODEC,
            StreamCodec.of((buf, recipe) -> {
                throw new UnsupportedOperationException("Configured shaped recipes sync as vanilla shaped recipes");
            }, buf -> {
                throw new UnsupportedOperationException("Configured shaped recipes sync as vanilla shaped recipes");
            }));

    private final ShapedRecipePattern pattern;
    private final ItemStackTemplate unconfiguredResult;
    private final Option quantityOption;

    public ConfiguredShapedRecipe(Recipe.CommonInfo commonInfo, CraftingRecipe.CraftingBookInfo bookInfo,
            ShapedRecipePattern pattern, ItemStackTemplate result, Option quantityOption) {
        super(commonInfo, bookInfo, pattern, result.withCount((Integer) quantityOption.get()));
        this.pattern = pattern;
        this.unconfiguredResult = result;
        this.quantityOption = quantityOption;
    }

    /** Vanilla's, so the recipe goes to clients as a plain shaped recipe. */
    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return ShapedRecipe.SERIALIZER;
    }

    private static DataResult<Option> option(String key) {
        for (String section : ConfigOptions.SECTIONS) {
            for (Option option : ConfigOptions.inSection(section)) {
                if (option.key().equals(key)) {
                    return option.type() == Option.Type.INTEGER ? DataResult.success(option)
                            : DataResult.error(() -> "Config option " + key + " is not a whole number");
                }
            }
        }
        return DataResult.error(() -> "Unknown config option " + key);
    }
}
