package pl.dawcou.astralogin.commands.account;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.system.SoundManager;

import java.util.UUID;

public class ResetAccountCommand implements CommandExecutor {

    private static final int DISCONNECT_TIMEOUT_TICKS = 40;

    private final AstraLogin plugin;

    public ResetAccountCommand(AstraLogin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NonNull CommandSender sender, @NonNull Command command, @NonNull String label, String[] args) {
        Player p = (sender instanceof Player) ? (Player) sender : null;

        if (!sender.hasPermission("astralogin.resetaccount")) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.usage"));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        String inputName = args[0];
        String targetName = plugin.getAccountManager().getRegisteredName(inputName);
        UUID targetUUID = plugin.getAccountManager().getUuidByUsername(inputName);

        if (targetUUID == null || targetName == null) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.player-not-found")
                    .replace("%target%", inputName));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        if (plugin.getPinVerificationState().isBusy(targetUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.target.pin-verification-in-progress")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        if (p != null) {
            boolean confirmed = (args.length > 1 && args[1].equalsIgnoreCase("confirm"));

            if (!confirmed) {
                String baseMsgStr = plugin.getLanguageManager().getWithPrefix("purge-account.confirm");
                String btnTextStr = plugin.getLanguageManager().getMessage("purge-account.button");
                String hoverTextStr = plugin.getLanguageManager().getMessage("purge-account.hover");

                Component baseMsg = LegacyComponentSerializer.legacySection()
                        .deserialize(baseMsgStr + " ");

                Component confirmBtn = LegacyComponentSerializer.legacySection()
                        .deserialize(btnTextStr.replace("&", "§"))
                        .clickEvent(ClickEvent.runCommand("/resetaccount " + targetName + " confirm"))
                        .hoverEvent(LegacyComponentSerializer.legacySection().deserialize(hoverTextStr.replace("&", "§")));

                plugin.getAdventure().sender(sender).sendMessage(baseMsg.append(confirmBtn));
                plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
                return true;
            }
        }

        Player targetP = Bukkit.getPlayer(targetUUID);
        if (targetP != null && targetP.isOnline() && !plugin.getLoginSystem().isLoggedIn(targetUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.target.logging-in")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        if (!plugin.getAccountManager().beginAccountOperation(targetUUID, targetName)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.in-progress"));
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.FAIL);
            return true;
        }

        if (targetP != null && targetP.isOnline()) {
            String purgeReason = plugin.getLanguageManager().getMessage("purge-account.player.kick");
            try {
                targetP.kickPlayer(purgeReason);
                plugin.getSchedulerManager().runSyncLater(
                        () -> waitForDisconnect(sender, p, targetUUID, targetName,
                                DISCONNECT_TIMEOUT_TICKS),
                        1L
                );
            } catch (RuntimeException exception) {
                plugin.getAccountManager().endAccountOperation(targetUUID, targetName);
                plugin.getLogger().warning("Could not disconnect " + targetName + " before account reset: "
                        + exception.getMessage());
                sendStillOnline(sender, p, targetName);
            }
            return true;
        }

        purgeAccount(sender, p, targetUUID, targetName);
        return true;
    }

    private void waitForDisconnect(
            CommandSender sender,
            Player admin,
            UUID targetUUID,
            String targetName,
            int ticksRemaining
    ) {
        if (Bukkit.getPlayer(targetUUID) == null) {
            purgeAccount(sender, admin, targetUUID, targetName);
            return;
        }

        if (ticksRemaining <= 0) {
            plugin.getAccountManager().endAccountOperation(targetUUID, targetName);
            sendStillOnline(sender, admin, targetName);
            return;
        }

        try {
            plugin.getSchedulerManager().runSyncLater(
                    () -> waitForDisconnect(sender, admin, targetUUID, targetName, ticksRemaining - 1),
                    1L
            );
        } catch (RuntimeException exception) {
            plugin.getAccountManager().endAccountOperation(targetUUID, targetName);
            plugin.getLogger().warning("Could not wait for " + targetName + " to disconnect before account reset: "
                    + exception.getMessage());
            sendStillOnline(sender, admin, targetName);
        }
    }

    private void sendStillOnline(CommandSender sender, Player admin, String targetName) {
        sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.target.still-online")
                .replace("%player%", targetName));
        plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
    }

    private void purgeAccount(CommandSender sender, Player admin, UUID targetUUID, String targetName) {
        try {
            boolean playerDataDeleted = plugin.getPlayerDataManager().tryDeletePlayerData(targetUUID);
            boolean globalDataSaved = plugin.getGlobalDataManager().saveAndWait();
            if (!playerDataDeleted || !globalDataSaved) {
                throw new IllegalStateException("Player data or global account mappings could not be fully saved");
            }

            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.admin.success")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.SUCCESS);

            plugin.getLogManager().log(
                    "Admin " + sender.getName() + " PURGED all account data for player " + targetName
            );
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Could not purge account " + targetName + ": " + exception.getMessage());
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("purge-account.admin.failure")
                    .replace("%player%", targetName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
        } finally {
            plugin.getAccountManager().endAccountOperation(targetUUID, targetName);
        }
    }
}
