package com.example.donatroulette;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class RouletteSession implements Listener {

    private static final int INVENTORY_SIZE = 54; // 6 рядов
    private static final int CENTER_SLOT = 22;     // Центральный слот выигрыша (3-й ряд, 5-й слот)

    private final DonatRoulettePlugin plugin;
    private final CommandSender initiator;
    private final String targetName;
    private final boolean donateMode;
    private final double moneyAmount;
    private final List<String> donatePool;
    private final List<String> tapeEntries;

    private final Inventory inventory;
    private BukkitTask task;
    private BukkitTask closeTask;
    private int step = 0;
    private int totalSteps = 38;
    private int tickInterval = 2;
    private int ticksSinceLastMove = 0;
    private boolean finished = false;
    private boolean cancelled = false;

    private RouletteSession(DonatRoulettePlugin plugin,
                            CommandSender initiator,
                            String targetName,
                            boolean donateMode,
                            double moneyAmount,
                            List<String> donatePool) {
        this.plugin = plugin;
        this.initiator = initiator;
        this.targetName = targetName;
        this.donateMode = donateMode;
        this.moneyAmount = moneyAmount;
        this.donatePool = donatePool;
        this.tapeEntries = buildTape();

        Component title = donateMode
                ? Component.text("DonatRoulette • Привилегии", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                : Component.text("DonatRoulette • Валюта", NamedTextColor.GOLD, TextDecoration.BOLD);
        this.inventory = Bukkit.createInventory(null, INVENTORY_SIZE, title);
    }

    public static RouletteSession forMoney(DonatRoulettePlugin plugin,
                                           CommandSender initiator,
                                           String targetName,
                                           double amount) {
        return new RouletteSession(plugin, initiator, targetName, false, amount, List.of());
    }

    public static RouletteSession forDonates(DonatRoulettePlugin plugin,
                                             CommandSender initiator,
                                             String targetName,
                                             List<String> donates) {
        return new RouletteSession(plugin, initiator, targetName, true, 0.0, donates);
    }

    private List<String> buildTape() {
        List<String> tape = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        if (donateMode) {
            for (int i = 0; i < 64; i++) {
                tape.add(donatePool.get(random.nextInt(donatePool.size())));
            }
        } else {
            List<Double> rawMults = plugin.getConfig().getDoubleList("money-multipliers");
            double[] multipliers = rawMults.isEmpty()
                    ? new double[]{0.5, 0.75, 1.0, 1.25, 1.5, 2.0}
                    : rawMults.stream().filter(d -> d > 0 && Double.isFinite(d)).mapToDouble(Double::doubleValue).toArray();
            if (multipliers.length == 0) {
                multipliers = new double[]{1.0};
            }

            DecimalFormat df = new DecimalFormat("0.##");
            for (int i = 0; i < 64; i++) {
                double val = moneyAmount * multipliers[random.nextInt(multipliers.length)];
                tape.add(df.format(val).replace(',', '.'));
            }
        }
        return tape;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        decorateFrame();
        renderTape(0);

        boolean openForAll = plugin.getConfig().getBoolean("open-for-all-online", false);
        if (openForAll) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.openInventory(inventory);
            }
        } else {
            if (initiator instanceof Player player) {
                player.openInventory(inventory);
            }
            Player targetPlayer = Bukkit.getPlayerExact(targetName);
            if (targetPlayer != null && !targetPlayer.equals(initiator)) {
                targetPlayer.openInventory(inventory);
            }
        }

        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        if (finished || cancelled) {
            return;
        }

        ticksSinceLastMove++;
        if (ticksSinceLastMove < tickInterval) {
            return;
        }
        ticksSinceLastMove = 0;

        step++;
        renderTape(step);
        playTickSound();

        if (step > totalSteps - 6) {
            tickInterval = 8;
        } else if (step > totalSteps - 12) {
            tickInterval = 5;
        } else if (step > totalSteps - 20) {
            tickInterval = 3;
        }

        if (step >= totalSteps) {
            finishRoulette();
        }
    }

    private void renderTape(int offset) {
        for (int rel = -4; rel <= 4; rel++) {
            int slot = CENTER_SLOT + rel;
            int tapeIndex = Math.floorMod(offset + rel + 4, tapeEntries.size());
            String label = tapeEntries.get(tapeIndex);
            inventory.setItem(slot, createPrizeItem(label, rel == 0));
        }
    }

    private ItemStack createPrizeItem(String value, boolean isCenter) {
        Material mat;
        Component title;
        List<Component> lore = new ArrayList<>();

        if (donateMode) {
            mat = getDonateMaterial(value);
            title = Component.text(value.toUpperCase(Locale.ROOT),
                            isCenter ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA,
                            TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false);
            lore.add(Component.text("Привилегия", NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Игрок: " + targetName, NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
        } else {
            mat = Material.GOLD_INGOT;
            title = Component.text("+" + value + " монет",
                            isCenter ? NamedTextColor.GOLD : NamedTextColor.YELLOW,
                            TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false);
            lore.add(Component.text("Награда баланса", NamedTextColor.GRAY)
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Игрок: " + targetName, NamedTextColor.AQUA)
                    .decoration(TextDecoration.ITALIC, false));
        }

        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(title);
            meta.lore(lore);
            if (isCenter) {
                meta.setEnchantmentGlintOverride(true);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private Material getDonateMaterial(String donateName) {
        return switch (donateName.toLowerCase(Locale.ROOT)) {
            case "dragon" -> Material.DRAGON_HEAD;
            case "bull" -> Material.NETHERITE_INGOT;
            case "tiger" -> Material.ORANGE_DYE;
            case "bunyy", "rabbit" -> Material.RABBIT_FOOT;
            case "pegas" -> Material.FEATHER;
            case "dadmin" -> Material.COMMAND_BLOCK;
            case "downer" -> Material.END_CRYSTAL;
            default -> Material.AMETHYST_SHARD;
        };
    }

    private void decorateFrame() {
        ItemStack glass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta glassMeta = glass.getItemMeta();
        if (glassMeta != null) {
            glassMeta.displayName(Component.text(" "));
            glass.setItemMeta(glassMeta);
        }

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inventory.setItem(i, glass);
        }

        ItemStack marker = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta markerMeta = marker.getItemMeta();
        if (markerMeta != null) {
            markerMeta.displayName(Component.text("▼ ВЫИГРЫШ ▼", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            marker.setItemMeta(markerMeta);
        }
        inventory.setItem(13, marker);
        inventory.setItem(31, marker);
    }

    private void playTickSound() {
        for (var viewer : new ArrayList<>(inventory.getViewers())) {
            if (viewer instanceof Player player) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            }
        }
    }

    private void finishRoulette() {
        if (finished || cancelled) {
            return;
        }
        finished = true;

        if (task != null) {
            task.cancel();
            task = null;
        }

        String winningValue = tapeEntries.get(Math.floorMod(step + 4, tapeEntries.size()));

        for (var viewer : new ArrayList<>(inventory.getViewers())) {
            if (viewer instanceof Player player) {
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
            }
        }

        String prefix = color(plugin.getConfig().getString("messages.prefix", ""));
        if (donateMode) {
            String cmdTemplate = plugin.getConfig().getString("donate-reward-command", "lp user %player% parent add %donate%");
            String finalCmd = cmdTemplate
                    .replace("%player%", targetName)
                    .replace("%donate%", winningValue);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd);

            String msg = plugin.getConfig().getString("messages.win-donate", "")
                    .replace("%player%", targetName)
                    .replace("%donate%", winningValue);
            Bukkit.broadcast(Component.text(prefix + color(msg)));
        } else {
            String cmdTemplate = plugin.getConfig().getString("money-reward-command", "eco give %player% %amount%");
            String finalCmd = cmdTemplate
                    .replace("%player%", targetName)
                    .replace("%amount%", winningValue);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd);

            String msg = plugin.getConfig().getString("messages.win-money", "")
                    .replace("%player%", targetName)
                    .replace("%amount%", winningValue);
            Bukkit.broadcast(Component.text(prefix + color(msg)));
        }

        int delay = Math.max(20, plugin.getConfig().getInt("auto-close-delay-ticks", 50));
        this.closeTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (var viewer : new ArrayList<>(inventory.getViewers())) {
                if (viewer instanceof Player player) {
                    player.closeInventory();
                }
            }
            cleanup();
        }, delay);
    }

    public void cancel() {
        cancelled = true;
        finished = true;
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (closeTask != null) {
            closeTask.cancel();
            closeTask = null;
        }
        for (var viewer : new ArrayList<>(inventory.getViewers())) {
            if (viewer instanceof Player player) {
                player.closeInventory();
            }
        }
        cleanup();
    }

    private void cleanup() {
        HandlerList.unregisterAll(this);
        if (plugin.getActiveSession() == this) {
            plugin.setActiveSession(null);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().equals(inventory)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().equals(inventory) && finished && inventory.getViewers().isEmpty()) {
            if (closeTask != null) {
                closeTask.cancel();
                closeTask = null;
            }
            cleanup();
        }
    }

    private String color(String text) {
        return text == null ? "" : text.replace('&', '§');
    }
}
