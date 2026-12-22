package dev.miningspeed;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

public final class MiningSpeedCommand implements CommandExecutor, TabCompleter {

    private static final Component PREFIX = Component.text("[MiningSpeed] ", NamedTextColor.GOLD);
    private static final List<String> SUGGESTED_VALUES = List.of("0.25", "0.5", "0.75", "1.0", "1.5", "2.0");
    private static final List<String> BLOCK_NAMES = buildBlockNames();

    private final MiningSpeedPlugin plugin;

    public MiningSpeedCommand(MiningSpeedPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sendStatus(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> handleSet(sender, label, args);
            case "remove" -> handleRemove(sender, label, args);
            case "reload" -> {
                plugin.reloadSettings();
                send(sender, "Config reloaded. Default mining speed multiplier: " + plugin.getDefaultMultiplier()
                        + ", block multipliers: " + plugin.getBlockMultipliers().size() + ".", NamedTextColor.GREEN);
            }
            default -> sendUsage(sender, label);
        }
        return true;
    }

    private void sendStatus(CommandSender sender) {
        send(sender, "Default mining speed multiplier: " + plugin.getDefaultMultiplier()
                + " (1.0 = normal speed)", NamedTextColor.GREEN);
        Map<Material, Double> blocks = plugin.getBlockMultipliers();
        if (blocks.isEmpty()) {
            send(sender, "Block multipliers: none", NamedTextColor.GREEN);
            return;
        }
        StringJoiner joiner = new StringJoiner(", ");
        blocks.forEach((material, value) -> joiner.add(material.getKey().getKey() + "=" + value));
        send(sender, "Block multipliers: " + joiner, NamedTextColor.GREEN);
    }

    private void handleSet(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            sendUsage(sender, label);
            return;
        }
        if (args.length >= 3) {
            Material material = Material.matchMaterial(args[1]);
            if (material == null || !material.isBlock()) {
                send(sender, "'" + args[1] + "' is not a block type.", NamedTextColor.RED);
                return;
            }
            Double value = parseMultiplier(sender, args[2]);
            if (value == null) {
                return;
            }
            plugin.setBlockMultiplier(material, value);
            send(sender, "Mining speed multiplier for " + material.getKey().getKey() + " set to "
                    + value + " and saved to config.yml.", NamedTextColor.GREEN);
            return;
        }
        Double value = parseMultiplier(sender, args[1]);
        if (value == null) {
            return;
        }
        plugin.setDefaultMultiplier(value);
        send(sender, "Default mining speed multiplier set to " + value + " and saved to config.yml.", NamedTextColor.GREEN);
    }

    private void handleRemove(CommandSender sender, String label, String[] args) {
        if (args.length < 2) {
            send(sender, "Usage: /" + label + " remove <block>", NamedTextColor.RED);
            return;
        }
        Material material = Material.matchMaterial(args[1]);
        if (material == null || !material.isBlock()) {
            send(sender, "'" + args[1] + "' is not a block type.", NamedTextColor.RED);
            return;
        }
        if (!plugin.removeBlockMultiplier(material)) {
            send(sender, material.getKey().getKey() + " has no block multiplier.", NamedTextColor.RED);
            return;
        }
        send(sender, "Block multiplier for " + material.getKey().getKey() + " removed and saved to config.yml.", NamedTextColor.GREEN);
    }

    /** Parses and checks a multiplier. Sends an error message and returns null if it is not valid. */
    private Double parseMultiplier(CommandSender sender, String text) {
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            send(sender, "'" + text + "' is not a number.", NamedTextColor.RED);
            return null;
        }
        if (Double.isNaN(value) || Double.isInfinite(value)
                || value < MiningSpeedPlugin.MIN_MULTIPLIER || value > MiningSpeedPlugin.MAX_MULTIPLIER) {
            send(sender, "The multiplier must be between " + MiningSpeedPlugin.MIN_MULTIPLIER
                    + " and " + MiningSpeedPlugin.MAX_MULTIPLIER + ".", NamedTextColor.RED);
            return null;
        }
        return value;
    }

    private static void sendUsage(CommandSender sender, String label) {
        send(sender, "Usage: /" + label + " <status|set <multiplier>|set <block> <multiplier>|remove <block>|reload>", NamedTextColor.RED);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return filter(List.of("status", "set", "remove", "reload"), args[0].toLowerCase(Locale.ROOT));
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("set")) {
                List<String> options = new ArrayList<>(SUGGESTED_VALUES);
                options.addAll(BLOCK_NAMES);
                return filter(options, args[1].toLowerCase(Locale.ROOT));
            }
            if (args[0].equalsIgnoreCase("remove")) {
                List<String> options = new ArrayList<>();
                for (Material material : plugin.getBlockMultipliers().keySet()) {
                    options.add(material.getKey().getKey());
                }
                return filter(options, args[1].toLowerCase(Locale.ROOT));
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("set") && Material.matchMaterial(args[1]) != null) {
            return filter(SUGGESTED_VALUES, args[2]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(prefix)) {
                result.add(option);
            }
        }
        return result;
    }

    private static List<String> buildBlockNames() {
        List<String> names = new ArrayList<>();
        for (Material material : Material.values()) {
            if (material.isBlock() && !material.isLegacy()) {
                names.add(material.getKey().getKey());
            }
        }
        return List.copyOf(names);
    }

    private static void send(CommandSender sender, String message, NamedTextColor color) {
        sender.sendMessage(PREFIX.append(Component.text(message, color)));
    }
}
