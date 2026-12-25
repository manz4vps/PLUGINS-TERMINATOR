package net.nuggetmc.tplus.companion;

import net.nuggetmc.tplus.TerminatorPlus;
import net.nuggetmc.tplus.api.Terminator;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

public final class TerminatorCommand implements TabExecutor {
    private static final List<String> SUBS =
            List.of("help", "add", "remove", "list", "follow", "stop", "come", "release", "status");

    private final TerminatorPlus plugin;
    private final CompanionController companions;

    public TerminatorCommand(TerminatorPlus plugin, CompanionController companions) {
        this.plugin = plugin;
        this.companions = companions;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("terminatorplus.manage")) {
            return error(sender, "Kamu tidak punya izin terminatorplus.manage.");
        }
        if (!TerminatorPlus.isCorrectVersion()) {
            return error(sender, "Plugin ini butuh Minecraft " + TerminatorPlus.REQUIRED_VERSION + ".");
        }
        String sub = args.length == 0 ? "help" : args[0].toLowerCase();
        switch (sub) {
            case "help" -> help(sender);
            case "add" -> {
                if (args.length != 2) return error(sender, "Pakai: /terminator add <nama>");
                if (!(sender instanceof Player player)) return error(sender, "Hanya bisa dipakai di dalam game.");
                if (!args[1].matches("[A-Za-z0-9_]{1,16}")) return error(sender, "Nama: 1-16 huruf, angka, atau _.");
                if (find(args[1]) != null) return error(sender, "Nama itu sudah dipakai.");
                plugin.getManager().createBots(sender, args[1], null, 1, player.getLocation());
                Terminator bot = find(args[1]);
                if (bot != null) companions.idle(bot);
            }
            case "list", "status" -> {
                sender.sendMessage(ChatColor.GOLD + "Terminator aktif: " + plugin.getManager().fetch().size());
                for (Terminator bot : plugin.getManager().fetch()) {
                    String detail = sub.equals("status")
                            ? ": " + companions.describe(bot) + ", HP " + Math.round(bot.getBotHealth()) : "";
                    sender.sendMessage(ChatColor.YELLOW + "- " + bot.getBotName() + ChatColor.GRAY + detail);
                }
            }
            case "remove", "stop", "come", "follow", "release" -> {
                int needed = sub.equals("follow") ? 3 : 2;
                if (args.length != needed) {
                    return error(sender, "Pakai: /terminator " + sub + " <npc>" + (needed == 3 ? " <player>" : ""));
                }
                List<Terminator> bots = findAll(args[1]);
                if (bots.isEmpty()) return error(sender, "Terminator '" + args[1] + "' tidak ditemukan. Cek /terminator list.");
                Player target = null;
                if (sub.equals("follow")) {
                    target = Bukkit.getPlayerExact(args[2]);
                    if (target == null || plugin.getManager().getBot(target.getEntityId()) != null) {
                        return error(sender, "Player '" + args[2] + "' tidak ditemukan.");
                    }
                }
                if (sub.equals("come")) {
                    if (!(sender instanceof Player player)) return error(sender, "Hanya bisa dipakai di dalam game.");
                    for (Terminator bot : bots) {
                        if (player.getWorld().equals(bot.getLocation().getWorld())) companions.come(bot, player.getLocation());
                    }
                } else {
                    for (Terminator bot : bots) {
                        switch (sub) {
                            case "remove" -> {
                                companions.release(bot);
                                bot.removeBot();
                                plugin.getManager().remove(bot);
                            }
                            case "stop" -> companions.idle(bot);
                            case "release" -> companions.release(bot);
                            case "follow" -> companions.follow(bot, target);
                        }
                    }
                }
                sender.sendMessage(ChatColor.GREEN + "Perintah " + sub + " dijalankan untuk " + bots.size()
                        + " bot bernama " + args[1] + ".");
            }
            default -> {
                return error(sender, "Perintah tidak dikenal. Ketik /terminator help.");
            }
        }
        return true;
    }

    /** Ambil semua bot dengan nama yang sama; /bot multi membuat grup bernama identik. */
    private List<Terminator> findAll(String name) {
        return plugin.getManager().fetch().stream()
                .filter(bot -> bot.getBotName().equalsIgnoreCase(name))
                .toList();
    }

    private Terminator find(String name) {
        return findAll(name).stream().findFirst().orElse(null);
    }

    private static boolean error(CommandSender sender, String message) {
        sender.sendMessage(ChatColor.RED + message);
        return true;
    }

    private static void help(CommandSender sender) {
        List.of("help - daftar perintah",
                "add <nama> - tambah Terminator di posisimu",
                "remove <nama> - hapus Terminator",
                "list - daftar Terminator",
                "follow <npc> <player> - ikuti dan lindungi player",
                "stop <npc> - diam di tempat",
                "come <npc> - datang ke posisimu",
                "release <npc> - kembali ke AI bawaan",
                "status - kondisi semua Terminator"
        ).forEach(line -> sender.sendMessage(ChatColor.YELLOW + "/terminator " + line));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("terminatorplus.manage")) return List.of();
        String typed = args[args.length - 1].toLowerCase();
        List<String> options;
        if (args.length == 1) options = SUBS;
        else if (args.length == 2 && !args[0].equalsIgnoreCase("add")) options = plugin.getManager().fetchNames();
        else if (args.length == 3 && args[0].equalsIgnoreCase("follow")) {
            options = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        } else options = List.of();
        return options.stream().filter(o -> o.toLowerCase().startsWith(typed)).toList();
    }
}
