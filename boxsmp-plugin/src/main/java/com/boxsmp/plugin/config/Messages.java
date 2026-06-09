package com.boxsmp.plugin.config;

import com.boxsmp.plugin.text.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Map;

public final class Messages {

    private final JavaPlugin plugin;
    private FileConfiguration config;
    private String prefix = "";

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
        this.prefix = config.getString("prefix", "");
    }

    public String raw(String path) {
        return config.getString(path, "&c<missing: " + path + ">");
    }

    public Component get(String path, Object... placeholders) {
        return Text.of(prefix + apply(raw(path), placeholders));
    }

    public Component plain(String path, Object... placeholders) {
        return Text.of(apply(raw(path), placeholders));
    }

    public void send(CommandSender to, String path, Object... placeholders) {
        to.sendMessage(get(path, placeholders));
    }

    private String apply(String message, Object... placeholders) {
        if (placeholders.length == 0) {
            return message;
        }
        String out = message;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            out = out.replace("{" + placeholders[i] + "}", String.valueOf(placeholders[i + 1]));
        }
        return out;
    }

    public Object[] vars(Map<String, Object> map) {
        Object[] arr = new Object[map.size() * 2];
        int i = 0;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            arr[i++] = e.getKey();
            arr[i++] = e.getValue();
        }
        return arr;
    }
}
