package pl.dawcou.astralogin.commands.twofactor;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.LoginSystem;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;
import pl.dawcou.astralogin.system.SoundManager;

import java.util.UUID;

public final class ResetTwoFactorCommand implements CommandExecutor {

    private final AstraLogin plugin;
    private final TwoFactorManager twoFactorManager;
    private final LoginSystem loginSystem;
    private final TwoFactorCommandState commandState;

    public ResetTwoFactorCommand(
            AstraLogin plugin,
            TwoFactorManager twoFactorManager,
            LoginSystem loginSystem,
            TwoFactorCommandState commandState
    ) {
        this.plugin = plugin;
        this.twoFactorManager = twoFactorManager;
        this.loginSystem = loginSystem;
        this.commandState = commandState;
    }

    @Override
    public boolean onCommand(
            @NonNull CommandSender sender,
            @NonNull Command command,
            @NonNull String label,
            String[] args
    ) {
        Player admin = sender instanceof Player player ? player : null;

        if (!sender.hasPermission("astralogin.reset2fa")) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.usage"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        String inputName = args[0];
        UUID targetUUID = plugin.getAccountManager().getUuidByUsername(inputName);
        if (targetUUID == null) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.player-not-found")
                    .replace("%target%", inputName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        String targetName = plugin.getAccountManager().getRegisteredName(inputName);
        if (targetName == null) {
            targetName = inputName;
        }

        if (commandState.isPlayerSettingUp(targetUUID, twoFactorManager)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.target.setting-up")
                    .replace("%target%", targetName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (!twoFactorManager.has2FA(targetUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.target.not-enabled")
                    .replace("%target%", targetName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (loginSystem.getTwoFactorSystem().isWaitingFor2FA(targetUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.target.waiting")
                    .replace("%target%", targetName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        commandState.clearAll(targetUUID);
        loginSystem.getTwoFactorSystem().removeTwoFactor(targetUUID);

        Player targetPlayer = Bukkit.getPlayer(targetUUID);
        if (targetPlayer != null && targetPlayer.isOnline()) {
            targetPlayer.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.player.message"));
        }

        sender.sendMessage(plugin.getLanguageManager().getWithPrefix("reset-twofactor.admin.success")
                .replace("%player%", targetName));
        plugin.getSoundManager().playSound(admin, SoundManager.SoundType.SUCCESS);

        plugin.getLogManager().log(
                "Admin " + sender.getName() + " removed two-step verification for player " + targetName
        );
        return true;
    }

}
