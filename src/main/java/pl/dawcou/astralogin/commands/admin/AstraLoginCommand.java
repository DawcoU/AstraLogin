package pl.dawcou.astralogin.commands.admin;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.system.SoundManager;
import pl.dawcou.astralogin.system.utils.BuildInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class AstraLoginCommand implements CommandExecutor, TabCompleter {

    private final AstraLogin plugin;

    public AstraLoginCommand(AstraLogin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NonNull CommandSender sender, Command command, @NonNull String label, String[] args) {
        Player p = (sender instanceof Player) ? (Player) sender : null;

        if (command.getName().equalsIgnoreCase("astralogin") || command.getName().equalsIgnoreCase("al")) {

            // Brak argumentów lub komenda /al help /al pomoc
            if (args.length == 0 || (args.length == 1 && (args[0].equalsIgnoreCase("help") || args[0].equalsIgnoreCase("pomoc")))) {
                plugin.getNoticeManager().sendHelp(sender);
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.SUCCESS);
                return true;
            }

            // Komenda /al reload
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                if (!sender.hasPermission("astralogin.reload")) {
                    sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
                    plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                    return true;
                }

                plugin.reload();

                sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.reload-success"));
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.SUCCESS);
                return true;
            }

            // Komenda /al info
            if (args.length == 1 && args[0].equalsIgnoreCase("info")) {
                String prefix = (sender instanceof ConsoleCommandSender) ? AstraLogin.PREFIX2 : AstraLogin.PREFIX;
                int build = BuildInfo.getBuildNumber();

                sender.sendMessage("§7------------ " + plugin.getLanguageManager().parseToLegacy(prefix) + " §7----------");
                sender.sendMessage("§aPlugin created by: §e" + BuildInfo.getAuthor());
                sender.sendMessage("§aPlugin version: §ev" + plugin.getDescription().getVersion());
                sender.sendMessage("§aPlugin build: §e#" + build);
                sender.sendMessage("");
                sender.sendMessage("§6Copyright © 2026-2027 " + BuildInfo.getAuthor() + " All rights reserved");
                sender.sendMessage("§7-----------------------");

                plugin.getSoundManager().playSound(p, SoundManager.SoundType.SUCCESS);
                return true;
            }

            // Komenda /al update
            if (args.length == 1 && args[0].equalsIgnoreCase("update")) {
                if (!sender.hasPermission("astralogin.update")) {
                    sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
                    plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                    return true;
                }

                plugin.getAutoUpdater().checkAndDownload(sender);
                return true;
            }
        }

        plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
        return false;
    }

    @Override
    public List<String> onTabComplete(@NonNull CommandSender sender, Command command, @NonNull String alias, String[] args) {
        List<String> hints = new ArrayList<>();
        String cmd = command.getName();

        if (cmd.equalsIgnoreCase("astralogin") || cmd.equalsIgnoreCase("al")) {
            if (args.length == 1) {
                hints.add("info");
                hints.add("help");
                if (sender.hasPermission("astralogin.reload")) hints.add("reload");
                if (sender.hasPermission("astralogin.update")) hints.add("update");
            }
        }

        String lastArg = args[args.length - 1].toLowerCase();
        return hints.stream()
                .filter(s -> s.toLowerCase().startsWith(lastArg))
                .collect(Collectors.toList());
    }
}