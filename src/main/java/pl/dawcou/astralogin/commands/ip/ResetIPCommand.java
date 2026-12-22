package pl.dawcou.astralogin.commands.ip;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.security.ip.IPManager;
import pl.dawcou.astralogin.system.SoundManager;

import java.util.UUID;

//--------------------------------------------------
// ResetIPCommand - komenda do resetowania IP gracza
//--------------------------------------------------
public class ResetIPCommand implements CommandExecutor {

    private final AstraLogin plugin;
    private final IPManager ipManager;

    public ResetIPCommand(AstraLogin plugin, IPManager ipManager) {
        this.plugin = plugin;
        this.ipManager = ipManager;
    }

    @Override
    public boolean onCommand(@NonNull CommandSender sender, Command command, @NonNull String label, String[] args) {
        Player p = (sender instanceof Player) ? (Player) sender : null;

        if (command.getName().equalsIgnoreCase("zresetujip") || command.getName().equalsIgnoreCase("resetip") || command.getName().equalsIgnoreCase("delip")) {
            if (!sender.hasPermission("astralogin.resetip")) {
                sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                return true;
            }

            if (args.length != 1) {
                sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-ip.usage"));
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                return true;
            }

            String inputName = args[0];
            UUID targetUuid = plugin.getAccountManager().getUuidByUsername(inputName);

            if (targetUuid == null) {
                sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.player-not-found")
                        .replace("%target%", inputName));
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                return true;
            }

            Player onlineTarget = Bukkit.getPlayer(targetUuid);
            if (onlineTarget != null && onlineTarget.isOnline()) {
                var address = onlineTarget.getAddress();
                if (address == null || address.getAddress() == null) {
                    sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-ip.error"));
                    plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                    return true;
                }

                String currentIP = address.getAddress().getHostAddress();
                ipManager.saveIP(targetUuid, currentIP);
                onlineTarget.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-ip.player.message"));
            } else {
                if (ipManager.getIP(targetUuid) == null) {
                    sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-ip.no-ip"));
                    plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                    return true;
                }

                ipManager.deleteIP(targetUuid);
            }

            String successMsg = plugin.getLanguageManager().getWithPrefix("reset-ip.admin.success")
                    .replace("%player%", inputName);

            sender.sendMessage(successMsg);
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.SUCCESS);

            String adminName = sender.getName();
            plugin.getLogManager().log("Admin " + adminName + " reset IP for player " + inputName);
            return true;
        }
        return false;
    }
}
