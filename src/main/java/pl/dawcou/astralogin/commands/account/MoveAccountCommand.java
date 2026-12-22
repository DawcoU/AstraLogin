package pl.dawcou.astralogin.commands.account;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import pl.dawcou.astralogin.system.events.AccountMigrationEvent;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

public final class MoveAccountCommand implements CommandExecutor {

    private final AstraLogin plugin;
    private final Gson gson = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    public MoveAccountCommand(AstraLogin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            @NonNull CommandSender sender,
            @NonNull Command command,
            @NonNull String label,
            String[] args
    ) {
        Player admin = sender instanceof Player player ? player : null;

        if (!sender.hasPermission("astralogin.moveaccount")) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.no-permission"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.usage"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        String oldNickname = args[0];
        String newNickname = args[1];

        if (oldNickname.equalsIgnoreCase(newNickname)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.player-same"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        UUID oldUUID = plugin.getAccountManager().getUuidByUsername(oldNickname);
        if (oldUUID == null) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("general.player-not-found")
                    .replace("%target%", oldNickname));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        String registeredOldName = plugin.getAccountManager().getRegisteredName(oldNickname);
        String finalOldNickname = registeredOldName != null ? registeredOldName : oldNickname;

        if (plugin.getPinVerificationState().isBusy(oldUUID)) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.pin-verification-in-progress")
                    .replace("%player%", finalOldNickname));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        String registeredNewName = plugin.getAccountManager().getRegisteredName(newNickname);
        UUID registeredNewUUID = plugin.getAccountManager().getUuidByUsername(newNickname);
        if (registeredNewName != null && registeredNewUUID == null) {
            String conflictingUUID = "?";
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.new-player-exists")
                    .replace("%uuid%", conflictingUUID));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        UUID newUUID = registeredNewUUID != null
                ? registeredNewUUID
                : UUID.nameUUIDFromBytes(
                        ("OfflinePlayer:" + newNickname).getBytes(StandardCharsets.UTF_8)
                );

        File playersFolder = new File(plugin.getDataFolder(), "data/players");
        File oldPlayerFile = new File(playersFolder, oldUUID + ".json");
        File newPlayerFile = new File(playersFolder, newUUID + ".json");

        if (!oldPlayerFile.isFile()) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.old-player-no-data")
                    .replace("%target%", finalOldNickname));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (newPlayerFile.exists()) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.new-player-exists")
                    .replace("%uuid%", newUUID.toString()));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (isEitherPlayerOnline(oldUUID, newUUID, finalOldNickname, newNickname)) {
            sendPlayersOnline(sender, admin, finalOldNickname, newNickname);
            return true;
        }

        if (admin != null && !isConfirmed(args)) {
            String base = plugin.getLanguageManager().getWithPrefix("account-move.confirm");
            String button = plugin.getLanguageManager().getMessage("account-move.button");
            String hover = plugin.getLanguageManager().getMessage("account-move.hover");

            Component baseComponent = LegacyComponentSerializer.legacySection().deserialize(base + " ");
            Component confirmButton = LegacyComponentSerializer.legacySection()
                    .deserialize(button)
                    .clickEvent(ClickEvent.runCommand(
                            "/moveaccount " + finalOldNickname + " " + newNickname + " confirm"
                    ))
                    .hoverEvent(LegacyComponentSerializer.legacySection().deserialize(hover));

            plugin.getAdventure().sender(sender).sendMessage(baseComponent.append(confirmButton));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        if (!plugin.getAccountManager().beginAccountMigration(
                oldUUID, finalOldNickname, newUUID, newNickname
        )) {
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.in-progress"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
            return true;
        }

        sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.start")
                .replace("%old%", finalOldNickname)
                .replace("%new%", newNickname));

        try {
            CompletableFuture<Boolean> unload = plugin.getPlayerDataManager()
                    .unloadPlayer(oldUUID)
                    .thenCompose(sourceSaved -> {
                        if (!sourceSaved) {
                            return CompletableFuture.completedFuture(false);
                        }
                        return plugin.getPlayerDataManager().unloadPlayer(newUUID);
                    });

            unload.whenComplete((success, error) -> plugin.getSchedulerManager().runSync(() ->
                    finishMigration(
                            sender,
                            admin,
                            oldUUID,
                            newUUID,
                            finalOldNickname,
                            newNickname,
                            oldPlayerFile,
                            newPlayerFile,
                            success,
                            error
                    )
            ));
        } catch (RuntimeException exception) {
            plugin.getAccountManager().endAccountMigration(
                    oldUUID, finalOldNickname, newUUID, newNickname
            );
            plugin.getLogger().severe("Could not schedule account migration: " + exception.getMessage());
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.error-migration"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
        }

        return true;
    }

    private boolean isConfirmed(String[] args) {
        return args.length > 2 && args[2].equalsIgnoreCase("confirm");
    }

    private boolean isEitherPlayerOnline(UUID oldUUID, UUID newUUID, String oldName, String newName) {
        return Bukkit.getPlayer(oldUUID) != null
                || Bukkit.getPlayer(newUUID) != null
                || Bukkit.getPlayerExact(oldName) != null
                || Bukkit.getPlayerExact(newName) != null;
    }

    private void sendPlayersOnline(CommandSender sender, Player admin, String oldName, String newName) {
        sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.players-online")
                .replace("%old%", oldName)
                .replace("%new%", newName));
        plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
    }

    private void finishMigration(
            CommandSender sender,
            Player admin,
            UUID oldUUID,
            UUID newUUID,
            String oldName,
            String newName,
            File oldPlayerFile,
            File newPlayerFile,
            Boolean unloaded,
            Throwable unloadError
    ) {
        try {
            if (unloadError != null || !Boolean.TRUE.equals(unloaded)) {
                throw new IOException("Could not flush player data before migration", unloadError);
            }

            if (isEitherPlayerOnline(oldUUID, newUUID, oldName, newName)) {
                throw new IOException("A player connected while the migration was in progress");
            }

            String oldNameKey = oldName.toLowerCase(Locale.ROOT);
            String newNameKey = newName.toLowerCase(Locale.ROOT);
            String oldMappedUUID = plugin.getGlobalDataManager()
                    .getString("usermap.uuids." + oldNameKey);
            if (!oldUUID.toString().equalsIgnoreCase(oldMappedUUID)) {
                throw new IOException("The source account mapping changed during migration");
            }

            File backupFile = new File(oldPlayerFile.getParentFile(), oldUUID + ".json.migration-backup");
            File stagedFile = new File(newPlayerFile.getParentFile(), newUUID + ".json.migrating");
            if (newPlayerFile.exists() || backupFile.exists() || stagedFile.exists()) {
                throw new IOException("A migration file already exists");
            }

            String oldMappedName = plugin.getGlobalDataManager().getString("usermap.names." + oldNameKey);
            String newMappedName = plugin.getGlobalDataManager().getString("usermap.names." + newNameKey);
            String newMappedUUID = plugin.getGlobalDataManager().getString("usermap.uuids." + newNameKey);

            boolean newFileCreated = false;
            boolean sourceBackedUp = false;
            boolean mappingsChanged = false;
            try {
                writeStagedPlayerData(oldPlayerFile, stagedFile, newName);
                moveFile(stagedFile, newPlayerFile);
                newFileCreated = true;

                moveFile(oldPlayerFile, backupFile);
                sourceBackedUp = true;

                mappingsChanged = true;
                plugin.getGlobalDataManager().remove("usermap.names." + oldNameKey);
                plugin.getGlobalDataManager().remove("usermap.uuids." + oldNameKey);
                plugin.getGlobalDataManager().set("usermap.names." + newNameKey, newName);
                plugin.getGlobalDataManager().set("usermap.uuids." + newNameKey, newUUID.toString());

                if (!plugin.getGlobalDataManager().saveAndWait()) {
                    throw new IOException("Could not save account mappings");
                }
            } catch (Exception exception) {
                if (mappingsChanged) {
                    try {
                        restoreGlobalValue("usermap.names." + oldNameKey, oldMappedName);
                        restoreGlobalValue("usermap.uuids." + oldNameKey, oldMappedUUID);
                        restoreGlobalValue("usermap.names." + newNameKey, newMappedName);
                        restoreGlobalValue("usermap.uuids." + newNameKey, newMappedUUID);
                        plugin.getGlobalDataManager().saveAndWait();
                    } catch (RuntimeException rollbackError) {
                        plugin.getLogger().log(Level.SEVERE, "Could not restore account mappings after a failed migration", rollbackError);
                    }
                }

                if (sourceBackedUp) {
                    try {
                        moveFile(backupFile, oldPlayerFile);
                    } catch (IOException rollbackError) {
                        plugin.getLogger().log(Level.SEVERE, "Could not restore the source account file after a failed migration", rollbackError);
                    }
                }
                if (newFileCreated) {
                    try {
                        Files.deleteIfExists(newPlayerFile.toPath());
                    } catch (IOException rollbackError) {
                        plugin.getLogger().log(Level.SEVERE, "Could not remove the destination account file after a failed migration", rollbackError);
                    }
                }
                throw exception;
            } finally {
                try {
                    Files.deleteIfExists(stagedFile.toPath());
                } catch (IOException cleanupError) {
                    plugin.getLogger().log(Level.WARNING, "Could not remove temporary migration file", cleanupError);
                }
            }

            try {
                Files.deleteIfExists(backupFile.toPath());
            } catch (IOException exception) {
                plugin.getLogger().warning(
                        "Account migration succeeded, but backup file could not be removed: "
                                + backupFile.getName()
                );
            }

            try {
                Bukkit.getPluginManager().callEvent(new AccountMigrationEvent(oldUUID, newUUID));
            } catch (RuntimeException eventError) {
                plugin.getLogger().log(Level.SEVERE, "Account data moved, but migration listeners failed", eventError);
            }
            plugin.getLogManager().log(
                    "Player " + oldName + " has been successfully migrated to " + newName
                            + " by " + sender.getName()
            );
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.success")
                    .replace("%old%", oldName)
                    .replace("%new%", newName));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.SUCCESS);
        } catch (Exception exception) {
            plugin.getLogger().log(
                    Level.SEVERE,
                    "Account migration failed for " + oldName + " -> " + newName,
                    exception
            );
            sender.sendMessage(plugin.getLanguageManager().getWithPrefix("account-move.error-migration"));
            plugin.getSoundManager().playSound(admin, SoundManager.SoundType.FAIL);
        } finally {
            plugin.getAccountManager().endAccountMigration(oldUUID, oldName, newUUID, newName);
        }
    }

    private void restoreGlobalValue(String key, String value) {
        if (value == null) {
            plugin.getGlobalDataManager().remove(key);
        } else {
            plugin.getGlobalDataManager().set(key, value);
        }
    }

    private void writeStagedPlayerData(File source, File staged, String newName) throws IOException {
        JsonObject root;
        try (BufferedReader reader = Files.newBufferedReader(source.toPath(), StandardCharsets.UTF_8)) {
            JsonElement element = JsonParser.parseReader(reader);
            if (element == null || !element.isJsonObject()) {
                throw new IOException("Player data does not contain a JSON object");
            }
            root = element.getAsJsonObject();
        }

        JsonObject account = root.getAsJsonObject("account");
        if (account == null) {
            account = new JsonObject();
            root.add("account", account);
        }
        account.addProperty("name", newName);

        try (BufferedWriter writer = Files.newBufferedWriter(
                staged.toPath(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE
        )) {
            gson.toJson(root, writer);
        }
    }

    private void moveFile(File source, File target) throws IOException {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source.toPath(), target.toPath());
        }
    }
}
