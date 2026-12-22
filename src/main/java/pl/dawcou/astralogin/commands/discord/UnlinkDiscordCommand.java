package pl.dawcou.astralogin.commands.discord;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorMethod;
import pl.dawcou.astralogin.system.SoundManager;

import java.util.Objects;
import java.util.UUID;

public final class UnlinkDiscordCommand implements CommandExecutor {

    private static final String PERMISSION = "astralogin.unlinkdiscord";

    private final AstraLogin plugin;
    private final TwoFactorManager twoFactorManager;

    public UnlinkDiscordCommand(AstraLogin plugin, TwoFactorManager twoFactorManager) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.twoFactorManager = Objects.requireNonNull(twoFactorManager, "twoFactorManager");
    }

    @Override
    public boolean onCommand(
            @NonNull CommandSender sender,
            @NonNull Command command,
            @NonNull String label,
            String[] args
    ) {
        Player senderPlayer = sender instanceof Player player ? player : null;

        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
            plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.FAIL);
            return true;
        }

        if (args.length != 1) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.admin.usage"));
            plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.FAIL);
            return true;
        }

        String inputName = args[0];
        UUID targetUUID = plugin.getAccountManager().getUuidByUsername(inputName);
        if (targetUUID == null) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.player-not-found")
                    .replace("%target%", inputName));
            plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.FAIL);
            return true;
        }

        String targetName = plugin.getAccountManager().getRegisteredName(inputName);
        if (targetName == null) {
            targetName = inputName;
        }

        var discordManager = twoFactorManager.getDiscordManager();
        if (!discordManager.hasDiscordAccount(targetUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.admin.not-linked")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.FAIL);
            return true;
        }

        if (twoFactorManager.has2FA(targetUUID)
                && twoFactorManager.getMethod(targetUUID) == TwoFactorMethod.DISCORD) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.admin.2fa-enabled")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.FAIL);
            return true;
        }

        discordManager.unlink(targetUUID);

        sender.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.admin.success")
                .replace("%player%", targetName));
        plugin.getSoundManager().playSound(senderPlayer, SoundManager.SoundType.SUCCESS);

        Player targetPlayer = Bukkit.getPlayer(targetUUID);
        if (targetPlayer != null && (senderPlayer == null || !targetUUID.equals(senderPlayer.getUniqueId()))) {
            targetPlayer.sendMessage(
                    plugin.getLanguageManager().getWithPrefix("discord.unlink.admin.player-notification")
            );
        }

        plugin.getLogManager().log(
                "Admin " + sender.getName() + " unlinked Discord account for player " + targetName
        );
        return true;
    }
}
