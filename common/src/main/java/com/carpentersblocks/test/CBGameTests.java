package com.carpentersblocks.test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import com.carpentersblocks.CarpentersBlocks;
import com.carpentersblocks.test.barrier.BarrierTests;
import com.carpentersblocks.test.bed.BedTests;
import com.carpentersblocks.test.block.CarpentersBlockTests;
import com.carpentersblocks.test.block.CoverBehaviorTests;
import com.carpentersblocks.test.block.CoverCompatTests;
import com.carpentersblocks.test.collapsible.CollapsibleTests;
import com.carpentersblocks.test.door.DoorTests;
import com.carpentersblocks.test.flowerpot.FlowerPotTests;
import com.carpentersblocks.test.ladder.LadderTests;
import com.carpentersblocks.test.persistence.PersistenceTests;
import com.carpentersblocks.test.recipe.RecipeTests;
import com.carpentersblocks.test.safe.SafeTests;
import com.carpentersblocks.test.redstone.RedstoneTests;
import com.carpentersblocks.test.slope.SlopeTests;
import com.carpentersblocks.test.stairs.StairsTests;
import com.carpentersblocks.test.tile.TileTests;
import com.carpentersblocks.test.torch.TorchTests;
import com.carpentersblocks.test.wind.WindChargeTests;

/**
 * Entry point for every Carpenter's Blocks GameTest. The {@link CBGameTest} methods of the classes below become test
 * functions ({@link #registerFunctions}) and test instances ({@link #registerInstances}) with fully qualified
 * structure names; each loader calls both, only when GameTests are enabled (Fabric from its initializer and dynamic
 * registry setup, NeoForge from {@code RegisterEvent} and {@code RegisterGameTestsEvent}).
 *
 * <p>Each block family adds its test class (package {@code com.carpentersblocks.test.<family>}) to
 * {@link #TEST_CLASSES}. Tests are named {@code carpentersblocks:<family>/<method>} and batched per family: each
 * family has its own empty test environment, {@code carpentersblocks:<family>}.
 */
public final class CBGameTests {

    public static final String EMPTY_STRUCTURE = "empty";

    public static final List<Class<?>> TEST_CLASSES = List.of(
            CarpentersBlockTests.class,
            CoverBehaviorTests.class,
            StairsTests.class,
            BarrierTests.class,
            RedstoneTests.class,
            TorchTests.class,
            LadderTests.class,
            BedTests.class,
            FlowerPotTests.class,
            TileTests.class,
            RecipeTests.class,
            SlopeTests.class,
            DoorTests.class,
            SafeTests.class,
            CollapsibleTests.class,
            WindChargeTests.class,
            PersistenceTests.class,
            CoverCompatTests.class);

    /** One {@link CBGameTest} method. */
    record Test(Identifier id, String family, CBGameTest settings, Consumer<GameTestHelper> function) {}

    private static List<Test> tests;

    private CBGameTests() {}

    /** Registers every test method in {@code Registries.TEST_FUNCTION}. */
    public static void registerFunctions(BiConsumer<Identifier, Consumer<GameTestHelper>> register) {
        for (Test test : tests()) {
            register.accept(test.id(), test.function());
        }
    }

    /**
     * Registers each family's environment, then every test instance.
     *
     * @param environment registers an environment and returns its holder
     * @param instance registers a test instance
     */
    public static void registerInstances(
            BiFunction<Identifier, TestEnvironmentDefinition<?>, Holder<TestEnvironmentDefinition<?>>> environment,
            BiConsumer<Identifier, GameTestInstance> instance) {
        Map<String, Holder<TestEnvironmentDefinition<?>>> environments = new LinkedHashMap<>();
        for (Test test : tests()) {
            Holder<TestEnvironmentDefinition<?>> batch = environments.computeIfAbsent(test.family(), family ->
                    environment.apply(CarpentersBlocks.id(family), new TestEnvironmentDefinition.AllOf(List.of())));
            CBGameTest settings = test.settings();
            instance.accept(test.id(), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, test.id()),
                    new TestData<>(batch, structureId(settings.structure()), settings.timeoutTicks(),
                            (int) settings.setupTicks(), settings.required())));
        }
    }

    static synchronized List<Test> tests() {
        if (tests == null) {
            List<Test> all = new ArrayList<>();
            for (Class<?> testClass : TEST_CLASSES) {
                all.addAll(testsFor(testClass));
            }
            tests = List.copyOf(all);
        }
        return tests;
    }

    static List<Test> testsFor(Class<?> testClass) {
        String family = familyOf(testClass);
        Object instance = instantiate(testClass);
        List<Test> found = new ArrayList<>();
        Method[] methods = testClass.getMethods();
        // Reflection order is unspecified; keep test order stable between runs
        java.util.Arrays.sort(methods, Comparator.comparing(Method::getName));
        for (Method method : methods) {
            CBGameTest test = method.getAnnotation(CBGameTest.class);
            if (test == null) {
                continue;
            }
            if (method.getParameterCount() != 1 || method.getParameterTypes()[0] != GameTestHelper.class) {
                throw new IllegalStateException("@CBGameTest method must take a GameTestHelper: " + method);
            }
            Identifier id = CarpentersBlocks.id(family + "/" + method.getName().toLowerCase(Locale.ROOT));
            found.add(new Test(id, family, test, invoker(Modifier.isStatic(method.getModifiers()) ? null : instance, method)));
        }
        return found;
    }

    /** {@code com.carpentersblocks.test.slope.SlopeTests} -> {@code slope}. */
    static String familyOf(Class<?> testClass) {
        String pkg = testClass.getPackageName();
        String prefix = CBGameTests.class.getPackageName() + ".";
        if (!pkg.startsWith(prefix) || pkg.length() == prefix.length()) {
            throw new IllegalStateException("Test class must live in " + prefix + "<family>: " + testClass.getName());
        }
        return pkg.substring(prefix.length()).replace('.', '_');
    }

    static Identifier structureId(String structure) {
        return structure.contains(":") ? Identifier.parse(structure) : CarpentersBlocks.id(structure);
    }

    private static Object instantiate(Class<?> testClass) {
        try {
            return testClass.getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Test class needs a public no-arg constructor: " + testClass.getName(), e);
        }
    }

    private static Consumer<GameTestHelper> invoker(Object instance, Method method) {
        return helper -> {
            try {
                method.invoke(instance, helper);
            } catch (InvocationTargetException e) {
                // Let the framework see the real failure (GameTestAssertException and friends)
                if (e.getCause() instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new RuntimeException(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }
}
