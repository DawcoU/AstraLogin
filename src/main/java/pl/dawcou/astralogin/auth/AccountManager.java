package pl.dawcou.astralogin.auth;

import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.data.PlayerDataManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class AccountManager {

    private final AstraLogin plugin;
    private final PlayerDataManager playerDataManager;
    private final Object accountOperationLock = new Object();
    private final Set<UUID> lockedUUIDs = new HashSet<>();
    private final Set<String> lockedNames = new HashSet<>();
    private final Map<UUID, Long> operationVersions = new HashMap<>();

    public AccountManager(AstraLogin plugin, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
    }

    public boolean beginAccountOperation(UUID uuid, String name) {
        synchronized (accountOperationLock) {
            String nameKey = normalizeName(name);
            if (lockedUUIDs.contains(uuid) || lockedNames.contains(nameKey)) {
                return false;
            }
            lockedUUIDs.add(uuid);
            lockedNames.add(nameKey);
            bumpOperationVersion(uuid);
            return true;
        }
    }

    public boolean beginAccountMigration(UUID oldUUID, String oldName, UUID newUUID, String newName) {
        synchronized (accountOperationLock) {
            String oldNameKey = normalizeName(oldName);
            String newNameKey = normalizeName(newName);
            if (lockedUUIDs.contains(oldUUID)
                    || lockedUUIDs.contains(newUUID)
                    || lockedNames.contains(oldNameKey)
                    || lockedNames.contains(newNameKey)) {
                return false;
            }

            lockedUUIDs.add(oldUUID);
            lockedUUIDs.add(newUUID);
            lockedNames.add(oldNameKey);
            lockedNames.add(newNameKey);
            bumpOperationVersion(oldUUID);
            bumpOperationVersion(newUUID);
            return true;
        }
    }

    public void endAccountOperation(UUID uuid, String name) {
        synchronized (accountOperationLock) {
            lockedUUIDs.remove(uuid);
            lockedNames.remove(normalizeName(name));
        }
    }

    public void endAccountMigration(UUID oldUUID, String oldName, UUID newUUID, String newName) {
        synchronized (accountOperationLock) {
            lockedUUIDs.remove(oldUUID);
            lockedUUIDs.remove(newUUID);
            lockedNames.remove(normalizeName(oldName));
            lockedNames.remove(normalizeName(newName));
        }
    }

    public boolean isAccountOperationInProgress(UUID uuid, String name) {
        synchronized (accountOperationLock) {
            return lockedUUIDs.contains(uuid) || lockedNames.contains(normalizeName(name));
        }
    }

    public long getOperationVersion(UUID uuid) {
        synchronized (accountOperationLock) {
            return operationVersions.getOrDefault(uuid, 0L);
        }
    }

    public boolean isOperationVersionCurrent(UUID uuid, long version) {
        synchronized (accountOperationLock) {
            return operationVersions.getOrDefault(uuid, 0L) == version;
        }
    }

    public boolean runIfOperationVersionCurrent(UUID uuid, long version, Runnable action) {
        synchronized (accountOperationLock) {
            if (operationVersions.getOrDefault(uuid, 0L) != version || lockedUUIDs.contains(uuid)) {
                return false;
            }
            action.run();
            return true;
        }
    }

    private void bumpOperationVersion(UUID uuid) {
        operationVersions.merge(uuid, 1L, Long::sum);
    }

    private String normalizeName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    public void recordRegister(UUID uuid, String name) {
        String now = getCurrentDateTime();
        playerDataManager.set(uuid, "account.name", name);
        playerDataManager.set(uuid, "account.registered-at", now);
        playerDataManager.set(uuid, "account.last-login-at", now);

        plugin.getGlobalDataManager().set("usermap.names." + name.toLowerCase(Locale.ROOT), name);
        plugin.getGlobalDataManager().set("usermap.uuids." + name.toLowerCase(Locale.ROOT), uuid.toString());
    }

    public void recordLogin(UUID uuid, String name) {
        String previousName = playerDataManager.getString(uuid, "account.name");
        String newNameKey = name.toLowerCase(Locale.ROOT);

        if (previousName != null && !previousName.equalsIgnoreCase(name)) {
            String previousNameKey = previousName.toLowerCase(Locale.ROOT);

            String mappedUUID = plugin.getGlobalDataManager()
                    .getString("usermap.uuids." + previousNameKey);

            // Nie usuwamy wpisu, jeśli nazwa należy już do innego UUID.
            if (uuid.toString().equalsIgnoreCase(mappedUUID)) {
                plugin.getGlobalDataManager().remove("usermap.names." + previousNameKey);
                plugin.getGlobalDataManager().remove("usermap.uuids." + previousNameKey);
            }
        }

        playerDataManager.set(uuid, "account.name", name);
        playerDataManager.set(uuid, "account.last-login-at", getCurrentDateTime());

        plugin.getGlobalDataManager().set("usermap.names." + newNameKey, name);
        plugin.getGlobalDataManager().set("usermap.uuids." + newNameKey, uuid.toString());
    }

    public long getLastSecurityReminderTime(UUID uuid) {
        return playerDataManager.getLong(uuid, "account.last-security-reminder", 0L);
    }

    public void setLastSecurityReminderTime(UUID uuid, long timestamp) {
        playerDataManager.set(uuid, "account.last-security-reminder", timestamp);
    }

    public void purgeAccountData(UUID uuid) {
        purgeAccountData(uuid, playerDataManager.getString(uuid, "account.name"));
    }

    public void purgeAccountData(UUID uuid, String name) {

        if (name != null && !name.isEmpty()) {
            String lowerName = name.toLowerCase(Locale.ROOT);
            plugin.getGlobalDataManager().remove("usermap.names." + lowerName);
            plugin.getGlobalDataManager().remove("usermap.uuids." + lowerName);
        }
    }

    private String getCurrentDateTime() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    //--------------------------------------------------
    // Wyszukiwanie zarejestrowanego nicku (ignoruje wielkość liter)
    //--------------------------------------------------
    public String getRegisteredName(String inputName) {
        if (inputName == null || inputName.isEmpty()) {
            return null;
        }
        return plugin.getGlobalDataManager().getString("usermap.names." + inputName.toLowerCase(Locale.ROOT));
    }

    //--------------------------------------------------
    // Pobieranie UUID gracza na podstawie nazwy (ignoruje wielkość liter)
    //--------------------------------------------------
    public UUID getUuidByUsername(String username) {
        if (username == null || username.isEmpty()) {
            return null;
        }

        String rawUuid = plugin.getGlobalDataManager().getString("usermap.uuids." + username.toLowerCase(Locale.ROOT));
        if (rawUuid == null || rawUuid.isEmpty()) {
            return null;
        }

        try {
            return UUID.fromString(rawUuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
