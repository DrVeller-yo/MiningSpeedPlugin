package dev.miningspeed;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class MiningSpeedPlugin extends JavaPlugin implements Listener {

    public static final double MIN_MULTIPLIER = 0.01;
    public static final double MAX_MULTIPLIER = 100.0;
    private static final String CONFIG_KEY = "break-speed-multiplier";
    private static final String BLOCK_SECTION = "block-multipliers";

    private final NamespacedKey modifierKey = new NamespacedKey(this, "break_speed");
    private final Map<Material, Double> blockMultipliers = new EnumMap<>(Material.class);
    private final Map<UUID, Material> miningBlocks = new HashMap<>();
    private double defaultMultiplier = 1.0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        getServer().getPluginManager().registerEvents(this, this);

        MiningSpeedCommand command = new MiningSpeedCommand(this);
        PluginCommand pluginCommand = Objects.requireNonNull(getCommand("miningspeed"), "Command 'miningspeed' is not defined in plugin.yml");
        pluginCommand.setExecutor(command);
        pluginCommand.setTabCompleter(command);

        applyToAllPlayers();
        getLogger().info("Mining speed multiplier: " + defaultMultiplier + ", block overrides: " + blockMultipliers.size());
    }

    /** Reads the default and per-block multipliers from config.yml and checks them. */
    public void loadSettings() {
        this.defaultMultiplier = checkValue(CONFIG_KEY, getConfig().getDouble(CONFIG_KEY, 1.0));
        blockMultipliers.clear();
        ConfigurationSection section = getConfig().getConfigurationSection(BLOCK_SECTION);
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            if (material == null || !material.isBlock()) {
                getLogger().warning("Config value '" + BLOCK_SECTION + "." + key + "' is not a block type. Skipped.");
                continue;
            }
            blockMultipliers.put(material, checkValue(BLOCK_SECTION + "." + key, section.getDouble(key)));
        }
    }

    /** Checks the value range and returns the value to use. */
    private double checkValue(String path, double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            getLogger().warning("Config value '" + path + "' is not a valid number. Using 1.0.");
            return 1.0;
        }
        if (value < MIN_MULTIPLIER || value > MAX_MULTIPLIER) {
            double clamped = Math.clamp(value, MIN_MULTIPLIER, MAX_MULTIPLIER);
            getLogger().warning("Config value '" + path + "' = " + value + " is out of range ["
                    + MIN_MULTIPLIER + ", " + MAX_MULTIPLIER + "]. Using " + clamped + ".");
            return clamped;
        }
        return value;
    }

    public double getDefaultMultiplier() {
        return defaultMultiplier;
    }

    public Map<Material, Double> getBlockMultipliers() {
        return Map.copyOf(blockMultipliers);
    }

    /** Returns the multiplier for one block type: its own value, or the default value. */
    public double getMultiplierFor(Material material) {
        return blockMultipliers.getOrDefault(material, defaultMultiplier);
    }

    /** Sets the default multiplier, saves it to config.yml and applies it to all online players. */
    public void setDefaultMultiplier(double value) {
        this.defaultMultiplier = value;
        getConfig().set(CONFIG_KEY, value);
        saveConfig();
        applyToAllPlayers();
    }

    /** Sets the multiplier for one block type, saves it to config.yml and updates online players. */
    public void setBlockMultiplier(Material material, double value) {
        blockMultipliers.put(material, value);
        getConfig().set(BLOCK_SECTION + "." + material.getKey().getKey(), value);
        saveConfig();
        applyToAllPlayers();
    }

    /** Removes the multiplier for one block type. Returns false if it was not set. */
    public boolean removeBlockMultiplier(Material material) {
        if (!blockMultipliers.containsKey(material)) {
            return false;
        }
        blockMultipliers.remove(material);
        getConfig().set(BLOCK_SECTION + "." + material.getKey().getKey(), null);
        saveConfig();
        applyToAllPlayers();
        return true;
    }

    /** Reloads config.yml and applies the new multipliers. */
    public void reloadSettings() {
        reloadConfig();
        loadSettings();
        applyToAllPlayers();
    }

    public void applyToAllPlayers() {
        for (Player player : getServer().getOnlinePlayers()) {
            applyToPlayer(player);
        }
    }

    /** Applies the multiplier for the block the player is breaking now, or the default multiplier. */
    public void applyToPlayer(Player player) {
        Material block = miningBlocks.get(player.getUniqueId());
        applyMultiplier(player, block == null ? defaultMultiplier : getMultiplierFor(block));
    }

    /** Applies the multiplier as a transient attribute modifier on the player. */
    private void applyMultiplier(Player player, double multiplier) {
        AttributeInstance attribute = player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (attribute == null) {
            return;
        }
        if (attribute.getModifier(modifierKey) != null) {
            attribute.removeModifier(modifierKey);
        }
        if (multiplier == 1.0) {
            return;
        }
        attribute.addTransientModifier(new AttributeModifier(
                modifierKey,
                multiplier - 1.0,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1
        ));
    }

    @EventHandler
    public void onBlockDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        miningBlocks.put(player.getUniqueId(), block.getType());
        applyMultiplier(player, getMultiplierFor(block.getType()));
    }

    @EventHandler
    public void onBlockDamageAbort(BlockDamageAbortEvent event) {
        stopMining(event.getPlayer());
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        stopMining(event.getPlayer());
    }

    private void stopMining(Player player) {
        if (miningBlocks.remove(player.getUniqueId()) != null) {
            applyMultiplier(player, defaultMultiplier);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        miningBlocks.remove(event.getPlayer().getUniqueId());
        applyToPlayer(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        miningBlocks.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        miningBlocks.remove(player.getUniqueId());
        applyToPlayer(player);
        // Apply again on the next tick, after the server finishes the respawn.
        getServer().getScheduler().runTask(this, () -> applyToPlayer(player));
    }
}
