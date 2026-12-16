package com.envsync.core;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

class ProfileResolverTest {

    @TempDir
    Path tempDir;

    private void createFile(Path path) throws IOException {
        Files.createFile(path);
    }

    @Test
    void resolveDefaultsToDefaultProfile() throws IOException {
        Path base = tempDir.resolve(".env");
        createFile(base);

        ProfileResolver.ResolutionResult result = ProfileResolver.resolve(tempDir, null);

        assertThat(result.activeProfile()).isEqualTo("default");
        assertThat(result.filesToLoad()).containsExactly(base);
    }

    @Test
    void resolveExplicitProfile() throws IOException {
        Path base = tempDir.resolve(".env");
        createFile(base);
        Path profile = tempDir.resolve(".env.dev");
        createFile(profile);

        ProfileResolver.ResolutionResult result = ProfileResolver.resolve(tempDir, "dev");

        assertThat(result.activeProfile()).isEqualTo("dev");
        assertThat(result.filesToLoad()).containsExactly(profile, base);
    }

    @Test
    void resolveLoadsLocalFirst() throws IOException {
        Path local = tempDir.resolve(".env.local");
        createFile(local);
        Path base = tempDir.resolve(".env");
        createFile(base);

        ProfileResolver.ResolutionResult result = ProfileResolver.resolve(tempDir, null);

        assertThat(result.filesToLoad()).containsExactly(local, base);
    }

    @Test
    void resolvePriorityLocalOverProfileOverBase() throws IOException {
        Path local = tempDir.resolve(".env.local");
        createFile(local);
        Path profile = tempDir.resolve(".env.dev");
        createFile(profile);
        Path base = tempDir.resolve(".env");
        createFile(base);

        ProfileResolver.ResolutionResult result = ProfileResolver.resolve(tempDir, "dev");

        assertThat(result.filesToLoad()).containsExactly(local, profile, base);
    }

    @Test
    void resolveIgnoresExampleFile() throws IOException {
        Path example = tempDir.resolve(".env.example");
        createFile(example);
        Path base = tempDir.resolve(".env");
        createFile(base);

        ProfileResolver.ResolutionResult result = ProfileResolver.resolve(tempDir, null);

        assertThat(result.allDiscoveredFiles()).doesNotContainKey(".env.example");
        assertThat(result.filesToLoad()).containsExactly(base);
    }

    @Test
    void getAvailableProfiles() throws IOException {
        createFile(tempDir.resolve(".env.dev"));
        createFile(tempDir.resolve(".env.test"));
        createFile(tempDir.resolve(".env.prod"));
        createFile(tempDir.resolve(".env.local"));
        createFile(tempDir.resolve(".env.example"));

        Map<String, Path> discovered = new LinkedHashMap<>();
        discovered.put(".env.dev", tempDir.resolve(".env.dev"));
        discovered.put(".env.test", tempDir.resolve(".env.test"));
        discovered.put(".env.prod", tempDir.resolve(".env.prod"));
        discovered.put(".env.local", tempDir.resolve(".env.local"));
        discovered.put(".env.example", tempDir.resolve(".env.example"));

        List<String> profiles = ProfileResolver.getAvailableProfiles(discovered);

        assertThat(profiles).containsExactly("dev", "prod", "test");
    }

    @Test
    void createDefaultEnvFile() throws IOException {
        Path created = ProfileResolver.createDefaultEnvFile(tempDir);

        assertThat(created).exists();
        assertThat(created.getFileName().toString()).isEqualTo(".env");
    }

    private static final SpringProfiles.Hints NONE = new SpringProfiles.Hints(null, null, null, null, null);

    @Test
    void baseAndLegacyDefaultNeverDetectOrLoadReservedFiles() throws Exception {
        var local = Files.writeString(tempDir.resolve(".env.local"), "SPRING_PROFILES_ACTIVE=dev");
        var base = Files.writeString(tempDir.resolve(".env"), "BASE=1");
        var dev = Files.createFile(tempDir.resolve(".env.dev"));
        for (String name : List.of(".env.default", ".env.EXAMPLE", ".environment", ".env.a..b")) {
            Files.createFile(tempDir.resolve(name));
        }
        Files.createDirectory(tempDir.resolve(".env.dir"));
        assertThat(ProfileResolver.getAvailableProfiles(ProfileResolver.discoverEnvFiles(tempDir))).containsExactly("dev");
        assertThat(ProfileResolver.resolve(tempDir, ProfileResolver.AUTO, NONE).filesToLoad())
                .containsExactly(local, dev, base);
        for (String name : List.of(ProfileResolver.BASE, "default", "local", "example", "../outside")) {
            assertThat(ProfileResolver.resolve(tempDir, name, NONE).filesToLoad()).containsExactly(local, base);
        }
    }

    @Test
    void springHintPrecedenceAndExplicitOverride() throws Exception {
        for (String name : List.of("program", "boot", "vm", "manual", "parent", "chosen")) {
            Files.createFile(tempDir.resolve(".env." + name));
        }
        var hints = new SpringProfiles.Hints("program,other", "boot", "vm", "manual", "parent");
        assertThat(ProfileResolver.resolve(tempDir, "chosen", hints).activeProfile()).isEqualTo("chosen");
        assertThat(ProfileResolver.resolve(tempDir, null, hints).activeProfile()).isEqualTo("program");
        assertThat(ProfileResolver.resolve(tempDir, null, new SpringProfiles.Hints(null,"boot","vm","manual","parent"))
                .activeProfile()).isEqualTo("boot");
        assertThat(ProfileResolver.resolve(tempDir, null, new SpringProfiles.Hints(null,null,"vm","manual","parent"))
                .activeProfile()).isEqualTo("vm");
        assertThat(ProfileResolver.resolve(tempDir, null, new SpringProfiles.Hints(null,null,null,"manual","parent"))
                .activeProfile()).isEqualTo("manual");
        assertThat(ProfileResolver.resolve(tempDir, null, new SpringProfiles.Hints(null,null,null,null,"parent"))
                .activeProfile()).isEqualTo("parent");
    }

    @Test
    void argumentsRespectBoundariesAndLastOccurrence() {
        assertThat(SpringProfiles.argument(new String[]{"--spring.profiles.active=x", "--spring.profiles.active",
                "dev", "--", "--spring.profiles.active=z"}, "--")).isEqualTo("dev");
        assertThat(SpringProfiles.argument(new String[]{"-Dspring.profiles.active=qa"}, "-D")).isEqualTo("qa");
        assertThat(SpringProfiles.argument(new String[]{"x--spring.profiles.active=no", "--spring.profiles.activeX=a"},
                "--")).isNull();
    }

    @Test
    void readsPropertiesAndCommonYamlShapes() throws Exception {
        Path dir = Files.createDirectories(tempDir.resolve("src/main/resources"));
        createFile(tempDir.resolve(".env.stage"));
        for (String yaml : List.of("spring.profiles.active: 'stage' # comment", "spring:\n  profiles:\n    active: stage,test",
                "spring:\n  profiles:\n    active:\n      - stage\n      - prod", "spring.profiles:\n  active: [stage, prod]")) {
            Files.writeString(dir.resolve("application.yaml"), yaml);
            assertThat(ProfileResolver.resolve(tempDir, null, NONE).activeProfile()).isEqualTo("stage");
        }
        createFile(tempDir.resolve(".env.dev"));
        Files.writeString(dir.resolve("application.properties"), "spring.profiles.active = dev,stage");
        assertThat(ProfileResolver.resolve(tempDir, null, NONE).activeProfile()).isEqualTo("dev");
        Files.writeString(tempDir.resolve(".env"), "spring.profiles.active=stage");
        assertThat(ProfileResolver.resolve(tempDir, null, NONE).activeProfile()).isEqualTo("stage");
        Files.writeString(tempDir.resolve(".env.local"), "export SPRING_PROFILES_ACTIVE=\"dev\" # local");
        assertThat(ProfileResolver.resolve(tempDir, null, NONE).activeProfile()).isEqualTo("dev");
    }

    @Test
    void deletedProfileDoesNotSwitchToAnotherSpringProfile() throws Exception {
        var base = Files.writeString(tempDir.resolve(".env"), "SPRING_PROFILES_ACTIVE=prod");
        createFile(tempDir.resolve(".env.prod"));
        var selected = Files.createFile(tempDir.resolve(".env.qa"));
        Files.delete(selected);
        var missing = ProfileResolver.resolve(tempDir, "qa", NONE);
        assertThat(missing.missingProfile()).isTrue();
        assertThat(missing.filesToLoad()).containsExactly(base);
        Files.createFile(selected);
        assertThat(ProfileResolver.resolve(tempDir, "qa", NONE).filesToLoad()).containsExactly(selected, base);
    }

    @Test
    void missingAndMalformedSourcesDoNotLeakContents() throws Exception {
        assertThat(ProfileResolver.resolve(tempDir.resolve("absent"), null, NONE).filesToLoad()).isEmpty();
        var broken = Files.writeString(tempDir.resolve(".env"), "invalid private-content");
        assertThat(ProfileResolver.resolve(tempDir, null, NONE).activeProfile()).isEqualTo("default");
        assertThatThrownBy(() -> EnvFileParser.parse(broken)).hasMessageNotContaining("private-content");
    }
}
