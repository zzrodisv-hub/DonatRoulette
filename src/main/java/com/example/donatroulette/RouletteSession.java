package com.example.donatroulette;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.text.DecimalFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class RouletteSession {

    private final DonatRoulettePlugin plugin;
    private final CommandSender initiator;
    private final String targetName;
    private final boolean donateMode;
    private final double moneyAmount;
    private final List<String> donatePool;
    private final List<String> tapeEntries;

    private BukkitTask task;
    private int step = 0;
    private final int totalSteps = 38;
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
        renderScreenStep(0, false);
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
        renderScreenStep(step, false);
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

    private void renderScreenStep(int offset, boolean isFinal) {
        List<String> visible = new ArrayList<>(5);
        for (int rel = -2; rel <= 2; rel++) {
            int idx = Math.floorMod(offset + rel, tapeEntries.size());
            visible.add(formatItem(tapeEntries.get(idx), rel == 0));
        }

        String barText = "§7« " + visible.get(0) + " §7| " + visible.get(1) + " §7| "
                + visible.get(2) + " §7| " + visible.get(3) + " §7| " + visible.get(4) + " §7»";

        Component actionBar = Component.text(barText);
        String currentCenterRaw = tapeEntries.get(Math.floorMod(offset, tapeEntries.size()));
        String formattedCenter = donateMode
                ? currentCenterRaw.toUpperCase(Locale.ROOT)
                : "+" + currentCenterRaw;

        Title.Times times = isFinal
                ? Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(2), Duration.ofMillis(500))
                : Title.Times.times(Duration.ZERO, Duration.ofMillis(450), Duration.ofMillis(100));

        Title title = Title.title(
                Component.text(formattedCenter,
                        donateMode ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.GOLD,
                        TextDecoration.BOLD),
                Component.text("Игрок: " + targetName, NamedTextColor.YELLOW),
                times
        );

        boolean broadcastChat = plugin.getConfig().getBoolean("broadcast-chat-steps", false);
        String prefix = color(plugin.getConfig().getString("messages.prefix", ""));

        for (Player player : getRecipients()) {
            player.sendActionBar(actionBar);
            player.showTitle(title);
            if (broadcastChat) {
                player.sendMessage(prefix + barText);
            }
        }
    }

    private String formatItem(String raw, boolean selected) {
        String text = donateMode ? raw.toUpperCase(Locale.ROOT) : "+" + raw;
        if (selected) {
            return "§a§l[" + text + "§a§l]";
        }
        return "§f" + text;
    }

    private List<Player> getRecipients() {
        boolean allOnline = plugin.getConfig().getBoolean("show-to-all-online", true);
        if (allOnline) {
            return new ArrayList<>(Bukkit.getOnlinePlayers());
        }
        List<Player> list = new ArrayList<>();
        if (initiator instanceof Player p) {
            list.add(p);
        }
        Player target = Bukkit.getPlayerExact(targetName);
        if (target != null && !list.contains(target)) {
            list.add(target);
        }
        return list;
    }

    private void playTickSound() {
        for (Player player : getRecipients()) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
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

        String winningValue = tapeEntries.get(Math.floorMod(step, tapeEntries.size()));
        renderScreenStep(step, true);

        for (Player player : getRecipients()) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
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
            String cmdTemplate = plugin.getConfig().getString("money-reward-command", "p give %player% %amount%");
            String finalCmd = cmdTemplate
                    .replace("%player%", targetName)
                    .replace("%amount%", winningValue);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd);

            String msg = plugin.getConfig().getString("messages.win-money", "")
                    .replace("%player%", targetName)
                    .replace("%amount%", winningValue);
            Bukkit.broadcast(Component.text(prefix + color(msg)));
        }

        cleanup();
    }

    public void cancel() {
        cancelled = true;
        finished = true;
        if (task != null) {
            task.cancel();
            task = null;
        }
        cleanup();
    }

    private void cleanup() {
        if (plugin.getActiveSession() == this) {
            plugin.setActiveSession(null);
        }
    }

    private String color(String text) {
        return text == null ? "" : text.replace('&', '§');
    }
}
