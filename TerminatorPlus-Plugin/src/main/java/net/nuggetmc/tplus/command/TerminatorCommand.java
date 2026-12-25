package net.nuggetmc.tplus.command;

import net.nuggetmc.tplus.TerminatorPlus;
import net.nuggetmc.tplus.api.Terminator;
import net.nuggetmc.tplus.bot.TerminatorAIController;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.defaults.BukkitCommand;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.List;

public final class TerminatorCommand extends BukkitCommand {
    private final TerminatorPlus plugin;
    private final TerminatorAIController ai;
    public TerminatorCommand(TerminatorPlus plugin, TerminatorAIController ai) { super("terminator"); this.plugin=plugin; this.ai=ai; setAliases(List.of("tplusai")); setDescription("Manage TerminatorPlus AI bots"); }
    @Override public boolean execute(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("terminatorplus.manage")) { sender.sendMessage(ChatColor.RED+"Kamu tidak punya izin terminatorplus.manage."); return true; }
        if (args.length==0 || args[0].equalsIgnoreCase("help")) {
            sender.sendMessage(ChatColor.GOLD+"TerminatorPlus AI commands:");
            sender.sendMessage(ChatColor.YELLOW+"/terminator add <nama> "+ChatColor.GRAY+"- membuat Terminator di lokasimu");
            sender.sendMessage(ChatColor.YELLOW+"/terminator remove <nama> "+ChatColor.GRAY+"- menghapus Terminator");
            sender.sendMessage(ChatColor.YELLOW+"/terminator list "+ChatColor.GRAY+"- daftar Terminator");
            sender.sendMessage(ChatColor.YELLOW+"/terminator follow <npc> <player> "+ChatColor.GRAY+"- mengikuti pemain");
            sender.sendMessage(ChatColor.YELLOW+"/terminator stop <npc> "+ChatColor.GRAY+"- menghentikan follow/combat");
            sender.sendMessage(ChatColor.YELLOW+"/terminator come <npc> "+ChatColor.GRAY+"- memanggil NPC ke lokasimu");
            sender.sendMessage(ChatColor.YELLOW+"/terminator status "+ChatColor.GRAY+"- status AI"); return true;
        }
        switch(args[0].toLowerCase()) {
            case "add" -> {
                if(args.length<2 || !(sender instanceof Player p)){ sender.sendMessage(ChatColor.RED+"Gunakan: /terminator add <nama> (harus dari player)"); return true; }
                plugin.getManager().createBots(sender, args[1], null, 1, p.getLocation());
                sender.sendMessage(ChatColor.GREEN+"Terminator "+args[1]+" berhasil dibuat.");
            }
            case "remove" -> {
                if(args.length<2){ sender.sendMessage(ChatColor.RED+"Gunakan: /terminator remove <nama>"); return true; }
                Terminator bot=find(args[1], sender);
                if(bot==null){sender.sendMessage(ChatColor.RED+"NPC tidak ditemukan.");return true;} ai.stop(bot); bot.removeBot(); plugin.getManager().remove(bot); sender.sendMessage(ChatColor.GREEN+"NPC dihapus.");
            }
            case "list" -> {
                sender.sendMessage(ChatColor.GOLD+"Terminator aktif: "+plugin.getManager().fetch().size());
                plugin.getManager().fetch().stream().sorted(Comparator.comparing(Terminator::getBotName)).forEach(b->sender.sendMessage(ChatColor.YELLOW+"- "+b.getBotName()+(ai.isFollowing(b)?ChatColor.GREEN+" [FOLLOWING]":"")));
            }
            case "follow" -> {
                if(args.length<3){sender.sendMessage(ChatColor.RED+"Gunakan: /terminator follow <npc> <player>");return true;}
                Terminator bot=find(args[1],sender); Player target=Bukkit.getPlayerExact(args[2]);
                if(bot==null||target==null){sender.sendMessage(ChatColor.RED+"NPC atau player tidak ditemukan.");return true;}
                ai.follow(bot,target); sender.sendMessage(ChatColor.GREEN+bot.getBotName()+" mengikuti "+target.getName()+".");
            }
            case "stop" -> { if(args.length<2){sender.sendMessage(ChatColor.RED+"Gunakan: /terminator stop <npc>");return true;} Terminator b=find(args[1],sender); if(b==null){sender.sendMessage(ChatColor.RED+"NPC tidak ditemukan.");return true;} ai.stop(b); sender.sendMessage(ChatColor.GREEN+"Perintah AI dihentikan."); }
            case "come" -> { if(!(sender instanceof Player p)||args.length<2){sender.sendMessage(ChatColor.RED+"Gunakan: /terminator come <npc> (dalam game)");return true;} Terminator b=find(args[1],sender); if(b==null){sender.sendMessage(ChatColor.RED+"NPC tidak ditemukan.");return true;} ai.follow(b,p); sender.sendMessage(ChatColor.GREEN+"NPC dipanggil."); }
            case "status" -> sender.sendMessage(ChatColor.GOLD+"TerminatorPlus AI | NPC: "+plugin.getManager().fetch().size()+" | Following: "+plugin.getManager().fetch().stream().filter(ai::isFollowing).count()+" | Controller: aktif");
            default -> sender.sendMessage(ChatColor.RED+"Subcommand tidak dikenal. Gunakan /terminator help.");
        }
        return true;
    }
    private Terminator find(String name, CommandSender sender) {
        Location loc=sender instanceof Player p?p.getLocation():null;
        return plugin.getManager().getFirst(name,loc);
    }
}
