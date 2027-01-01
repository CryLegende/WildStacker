package com.bgsoftware.wildstacker.barrelmenu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * Texts of barrel-menu-messages.yml. Placeholders are given by pairs: "%amount%", "64".
 */
record BarrelMenuMessages(ConfigurationSection messages) {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexCharacter('#')
            .hexColors()
            .build();

    /** An empty message is not sent. */
    void send(CommandSender target, String path, String... placeholders) {
        Component message = component(path, placeholders);
        if (message != null)
            target.sendMessage(message);
    }

    /** The message, or null when it is empty. */
    Component component(String path, String... placeholders) {
        String text = messages.getString(path, "");
        return text.isEmpty() ? null : LEGACY.deserialize(apply(text, placeholders));
    }

    /** The text with its color codes, to be put inside another message. */
    String raw(String path, String... placeholders) {
        return apply(messages.getString(path, ""), placeholders);
    }

    Component title() {
        return LEGACY.deserialize(raw("menu.title"));
    }

    Component itemName(String path, String... placeholders) {
        return plain(raw(path + ".name", placeholders));
    }

    List<Component> itemLore(String path, String... placeholders) {
        return messages.getStringList(path + ".lore").stream().map(line -> plain(apply(line, placeholders))).toList();
    }

    /** Without the italic the game adds to custom names. */
    private static Component plain(String text) {
        return LEGACY.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static String apply(String text, String... placeholders) {
        for (int i = 0; i + 1 < placeholders.length; i += 2)
            text = text.replace(placeholders[i], placeholders[i + 1]);
        return text;
    }

}
