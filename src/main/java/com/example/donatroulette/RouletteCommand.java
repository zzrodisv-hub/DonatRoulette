package com.example.donatroulette;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class RouletteCommand implements CommandExecutor, TabCompleter {

    private static final List<String> FALLBACK_DONATES = List.of(
            "dragon", "bull", "tiger", "bunyy", "rabbit", "pegas", "dadmin", "downer"
    );

    private final DonatRoulettePlugin plugin;

    public RouletteCommand(DonatRoulettePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender,
                             @NotNull Command command,
                             @NotNull String label,
                             @NotNull String[] args) {

        String prefix = color(plugin.getConfig().getString("messages.prefix", ""));

        if (args.length == 0) {
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.usage", "")));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.reloaded", "")));
            return true;
        }

        if (args[0].equalsIgnoreCase("cancel")) {
            RouletteSession session = plugin.getActiveSession();
            if (session == null) {
                sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.not-running", "")));
                return true;
            }
            session.cancel();
            plugin.setActiveSession(null);
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.cancelled", "")));
            return true;
        }

        if (!args[0].equalsIgnoreCase("start") || args.length < 2) {
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.usage", "")));
            return true;
        }

        if (plugin.getActiveSession() != null) {
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.already-running", "")));
            return true;
        }

        // Режим 1: /roulette start donate [rank1] [rank2] ...
        if (args[1].equalsIgnoreCase("donate")) {
            List<String> donates = args.length > 2
                    ? new ArrayList<>(Arrays.asList(args).subList(2, args.length))
                    : getConfiguredDonates();

            if (donates.isEmpty()) {
                donates = new ArrayList<>(FALLBACK_DONATES);
            }

            String targetName = resolveDonateTarget(sender);
            if (targetName == null) {
                sender.sendMessage(prefix + "§cКонсоль должна указать игрока в default-donate-target или запускать от имени игрока.");
                return true;
            }

            RouletteSession session = RouletteSession.forDonates(plugin, sender, targetName, donates);
            plugin.setActiveSession(session);
            session.start();
            return true;
        }

        // Режим 2: /roulette start <ник> <сумма>
        if (args.length != 3) {
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.usage", "")));
            return true;
        }

        String targetName = args[1];
        double amount;
        try {
            amount = Double.parseDouble(args[2]);
            if (amount <= 0 || !Double.isFinite(amount)) {
                sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.invalid-amount", "")));
                return true;
            }
        } catch (NumberFormatException ex) {
            sender.sendMessage(prefix + color(plugin.getConfig().getString("messages.invalid-amount", "")));
            return true;
        }

        RouletteSession session = RouletteSession.forMoney(plugin, sender, targetName, amount);
        plugin.setActiveSession(session);
        session.start();
        return true;
    }

    private List<String> getConfiguredDonates() {
        List<String> list = plugin.getConfig().getStringList("default-donates");
        List<String> cleaned = new ArrayList<>();
        for (String s : list) {
            if (s != null && !s.isBlank()) {
                cleaned.add(s.trim());
            }
        }
        return cleaned;
    }

    private String resolveDonateTarget(CommandSender sender) {
        String configured = plugin.getConfig().getString("default-donate-target", "SELF");
        if (configured == null || configured.isBlank() || configured.equalsIgnoreCase("SELF")) {
            if (sender instanceof Player player) {
                return player.getName();
            }
            return null;
        }
        return configured;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender,
                                                @NotNull Command command,
                                                @NotNull String label,
                                                @NotNull String[] args) {
        if (args.length == 1) {
            return filterPrefix(List.of("start", "reload", "cancel"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            List<String> suggestions = new ArrayList<>();
            suggestions.add("donate");
            for (Player p : Bukkit.getOnlinePlayers()) {
                suggestions.add(p.getName());
            }
            return filterPrefix(suggestions, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("start") && !args[1].equalsIgnoreCase("donate")) {
            return filterPrefix(List.of("100", "500", "1000", "2500", "5000"), args[2]);
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("start") && args[1].equalsIgnoreCase("donate")) {
            List<String> pool = getConfiguredDonates();
            if (pool.isEmpty()) {
                pool = FALLBACK_DONATES;
            }
            return filterPrefix(pool, args[args.length - 1]);
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> source, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        return source.stream()
                .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower))
                .toList();
    }

    private String color(String text) {
        return text == null ? "" : text.replace('&', '§');
    }
}
