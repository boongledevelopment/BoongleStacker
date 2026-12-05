package com.boongle.stacker.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigUpdaterTest {

    @TempDir
    Path tempDir;

    @Test
    void insertsNewKeysAtRightPositionPreservingValues() throws Exception {
        String oldConfig = """
                mobs:
                  enabled: true
                  multiply-health: false
                """;
        String newDefault = """
                mobs:
                  enabled: true
                  # New setting inserted in middle
                  kill-entire-stack: true
                  multiply-health: false
                """;

        File target = tempDir.resolve("config.yml").toFile();
        Files.writeString(target.toPath(), oldConfig, StandardCharsets.UTF_8);

        boolean modified = ConfigUpdater.update(
                new ByteArrayInputStream(newDefault.getBytes(StandardCharsets.UTF_8)),
                target
        );

        assertTrue(modified);
        String result = Files.readString(target.toPath(), StandardCharsets.UTF_8);
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(target);

        assertTrue(loaded.getBoolean("mobs.kill-entire-stack"));
        assertFalse(loaded.getBoolean("mobs.multiply-health"));
        assertTrue(result.indexOf("enabled:") < result.indexOf("kill-entire-stack:"));
        assertTrue(result.indexOf("kill-entire-stack:") < result.indexOf("multiply-health:"));
    }
}
