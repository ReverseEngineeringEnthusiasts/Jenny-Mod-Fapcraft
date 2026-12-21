package com.trolmastercard.sexmod.client;

import com.geckolib.loading.loader.GeckoLibGsonLoader;
import com.geckolib.loading.math.MathParser;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Bakes every migrated 1.12.2 model and animation with GeckoLib 5's own loader, so a file
 * GeckoLib 5 cannot read fails here instead of as an invisible girl in game.
 * <p>
 * Only the girls already ported are required to pass; the others are reported so the
 * next ports know what needs fixing.
 */
class LegacyGeckoAssetsTest {
    private static final Path ROOT = Path.of(System.getProperty("sexmod.geckolibAssets", "build/generated/legacyAssets/assets/sexmod/geckolib"));
    private static final List<String> PORTED = List.of("jenny", "ellie", "bia", "slime", "bee", "cat", "allie", "galath", "goblin", "kobold");

    @TestFactory
    Stream<DynamicTest> portedGirlsBake() throws IOException {
        List<DynamicTest> tests = new ArrayList<>();
        for (String girl : PORTED) {
            for (Path file : jsonFiles(ROOT.resolve("models").resolve(girl))) {
                tests.add(DynamicTest.dynamicTest("model " + girl + "/" + file.getFileName(), () -> bakeModel(file)));
            }
            for (Path file : jsonFiles(ROOT.resolve("animations").resolve(girl))) {
                tests.add(DynamicTest.dynamicTest("animations " + girl + "/" + file.getFileName(), () -> bakeAnimations(file)));
            }
        }
        if (tests.isEmpty()) {
            throw new IllegalStateException("No migrated assets under " + ROOT.toAbsolutePath() + "; run migrateLegacyAssets");
        }
        return tests.stream();
    }

    private static List<Path> jsonFiles(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static void bakeModel(Path file) throws IOException {
        new GeckoLibGsonLoader().bakeGeckoLibModelFile(id(file), read(file));
    }

    private static void bakeAnimations(Path file) throws IOException {
        new GeckoLibGsonLoader().bakeGeckoLibAnimationsFile(id(file), read(file), MathParser.create());
    }

    private static Identifier id(Path file) {
        String name = file.getFileName().toString().replaceAll("(\\.geo|\\.animation)?\\.json$", "");
        return Identifier.fromNamespaceAndPath("sexmod", file.getParent().getFileName() + "/" + name);
    }

    private static JsonObject read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
