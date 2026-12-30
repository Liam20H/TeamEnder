package de.liam.teamender.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Map;

public class MessageManager {
    private final de.liam.teamender.TeamEnderPlugin plugin;
    private YamlConfiguration messages;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public MessageManager(de.liam.teamender.TeamEnderPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(file);
    }

    public Component message(String key, Map<String, String> placeholders) {
        String template = messages.getString(key, key);
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                template = template.replace("<" + entry.getKey() + ">", entry.getValue());
            }
        }
        String prefix = messages.getString("prefix", "");
        return miniMessage.deserialize(prefix + template);
    }

    public Component raw(String text) {
        return miniMessage.deserialize(text);
    }

    public String string(String key) {
        return messages.getString(key, key);
    }
}
