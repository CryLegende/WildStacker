package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.wildstacker.utils.files.FileUtils;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BarrelMenuTest {

    @TempDir
    Path folder;

    private YamlConfiguration load(String text) throws Exception {
        File file = folder.resolve("barrel-menu.yml").toFile();
        Files.writeString(file.toPath(), text);
        return FileUtils.loadYaml(file);
    }

    @Test
    void missingOptionTakesTheValueOfTheJar() throws Exception {
        YamlConfiguration config = load("max-distance: 5\nmenu:\n  filler:\n  buttons:\n    mine:\n      slot: 1\nrequired-permission:\n");
        YamlConfiguration jar = load("""
                max-distance: 8
                required-permission: some.permission
                debug: true
                lore: [a, b]
                menu:
                  rows: 4
                  filler: stone
                  buttons:
                    theirs:
                      slot: 2
                """);
        BarrelMenuManager.complete(config, jar);

        assertEquals(5, config.getInt("max-distance"));
        assertEquals(4, config.getInt("menu.rows", 1));
        assertTrue(config.getBoolean("debug", false));
        assertEquals(List.of("a", "b"), config.getStringList("lore"));
        assertEquals("", config.getString("menu.filler", "absent"), "an option left empty stays empty");
        assertEquals("", config.getString("required-permission", "absent"), "an option left empty stays empty");
        assertEquals(List.of("mine"), List.copyOf(config.getConfigurationSection("menu.buttons").getKeys(false)),
                "a button of the jar never comes back");
    }

    @Test
    void unreadableFileGivesItsNameAndLineOnly() {
        String message = assertThrows(InvalidConfigurationException.class, () -> load("a: 1\nb: \"secret\n")).getMessage();
        assertTrue(message.startsWith("barrel-menu.yml, line "), message);
        assertFalse(message.contains("secret"), message);
    }

    @Test
    void readableNumbers() {
        assertEquals("12 480,5", BarrelWithdrawMenu.formatNumber(new BigDecimal("12480.50")));
        assertEquals("64", BarrelWithdrawMenu.formatNumber(BigDecimal.valueOf(64)));
    }

}
