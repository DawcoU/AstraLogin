package pl.dawcou.astralogin.auth.security.twofactor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.password.PasswordHasher;
import pl.dawcou.astralogin.data.PlayerDataManager;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class BackupCodeManager {

    public record BackupCodeVerification(String matchedHash, PasswordHasher.VerificationResult result) {
        public boolean isValid() {
            return matchedHash != null && result != null
                    && result.status() == PasswordHasher.HashStatus.SUCCESS;
        }
    }

    private static final int MIN_BACKUP_CODES = 5;
    private static final int MAX_BACKUP_CODES = 15;
    private static final int DEFAULT_BACKUP_CODES = 10;

    private final AstraLogin plugin;
    private final PlayerDataManager playerDataManager;
    private final SecureRandom secureRandom = new SecureRandom();

    private final Map<UUID, List<String>> pendingBackupCodes = new ConcurrentHashMap<>();
    private volatile int backupCodeCount;

    public BackupCodeManager(AstraLogin plugin, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        reload();
    }

    // --------------------------------------------------
    // Configuration and lifecycle
    // --------------------------------------------------

    public void reload() {
        int configured = plugin.getConfig().getInt("security.2fa.backup-codes-amount", DEFAULT_BACKUP_CODES);
        this.backupCodeCount = clampCodeCount(configured);
    }

    public int getBackupCodeCount() {
        return backupCodeCount;
    }

    public List<String> startSetup(UUID uuid) {
        if (uuid == null) {
            return List.of();
        }

        Set<String> generated = new HashSet<>();
        int targetCount = this.backupCodeCount;
        while (generated.size() < targetCount) {
            generated.add(generateRandomBackupCode());
        }

        List<String> codes = new ArrayList<>(generated);
        pendingBackupCodes.put(uuid, codes);
        return new ArrayList<>(codes);
    }

    public List<String> getPendingCodes(UUID uuid) {
        List<String> codes = pendingBackupCodes.get(uuid);
        return codes == null ? null : new ArrayList<>(codes);
    }

    public void clearPending(UUID uuid) {
        if (uuid == null) {
            return;
        }
        pendingBackupCodes.remove(uuid);
    }

    // --------------------------------------------------
    // Persistence and verification
    // --------------------------------------------------

    public void hashAndSavePending(UUID uuid, boolean clearPendingAfterSave, Consumer<Boolean> callback) {
        if (uuid == null) {
            dispatchBoolean(callback, false);
            return;
        }

        List<String> codes = getPendingCodes(uuid);
        if (codes == null || codes.isEmpty()) {
            dispatchBoolean(callback, false);
            return;
        }

        plugin.getSchedulerManager().runAsync(() -> {
            List<String> hashedCodes = new ArrayList<>();

            try {
                for (String code : codes) {
                    String cleanCode = code.trim().toUpperCase();
                    String hashed = plugin.getPasswordManager()
                            .getPasswordHasher()
                            .hashPassword(cleanCode)
                            .hash();

                    if (hashed == null || hashed.isBlank()) {
                        throw new IllegalStateException("PasswordHasher returned an empty backup code hash.");
                    }

                    hashedCodes.add(hashed);
                }
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Could not hash 2FA backup codes: " + exception.getMessage());
                dispatchBoolean(callback, false);
                return;
            }

            plugin.getSchedulerManager().runSync(() -> {
                saveBackupCodes(uuid, hashedCodes);
                if (clearPendingAfterSave) {
                    pendingBackupCodes.remove(uuid);
                }
                if (callback != null) {
                    callback.accept(true);
                }
            });
        });
    }

    public void savePendingBackupCodes(UUID uuid, Consumer<Boolean> callback) {
        hashAndSavePending(uuid, true, callback);
    }

    public void useBackupCode(UUID uuid, String inputCode, Consumer<PasswordHasher.VerificationResult> callback) {
        if (uuid == null || inputCode == null || inputCode.isBlank()) {
            dispatchBackupResult(callback, invalidPasswordResult());
            return;
        }

        List<String> savedCodes = getSavedBackupCodes(uuid);
        if (savedCodes.isEmpty()) {
            dispatchBackupResult(callback, invalidPasswordResult());
            return;
        }

        String cleanInput = inputCode.trim().toUpperCase();

        plugin.getSchedulerManager().runAsync(() -> {
            String matchedCode = null;
            PasswordHasher.VerificationResult lastResult = null;

            try {
                for (String savedCode : savedCodes) {
                    PasswordHasher.VerificationResult result = plugin.getPasswordManager()
                            .getPasswordHasher()
                            .verifyPassword(cleanInput, savedCode);

                    lastResult = result;
                    if (result == null) {
                        continue;
                    }

                    switch (result.status()) {
                        case SUCCESS -> matchedCode = savedCode;
                        case INVALID_PASSWORD -> {
                            // Backwards compatibility for legacy plain-text backup codes.
                            if (savedCode.equalsIgnoreCase(cleanInput)) {
                                matchedCode = savedCode;
                            }
                        }
                        default -> {
                        }
                    }

                    if (matchedCode != null) {
                        break;
                    }
                }
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Could not verify a backup code: " + exception.getMessage());
            }

            final String codeToRemove = matchedCode;
            final PasswordHasher.VerificationResult finalResult = lastResult;

            if (codeToRemove == null) {
                dispatchBackupResult(callback, finalResult != null ? finalResult : invalidPasswordResult());
                return;
            }

            plugin.getSchedulerManager().runSync(() -> {
                // Re-read stored codes to avoid two concurrent requests consuming the same code.
                List<String> currentCodes = getSavedBackupCodes(uuid);
                boolean removed = currentCodes.removeIf(code -> code.equals(codeToRemove));

                if (!removed) {
                    if (callback != null) {
                        callback.accept(invalidPasswordResult());
                    }
                    return;
                }

                saveBackupCodes(uuid, currentCodes);
                if (callback != null) {
                    callback.accept(successResult());
                }
            });
        });
    }

    /** Verifies a backup code asynchronously without consuming it. */
    public void verifyBackupCode(UUID uuid, String inputCode, Consumer<BackupCodeVerification> callback) {
        if (uuid == null || inputCode == null || inputCode.isBlank()) {
            dispatchBackupVerification(callback, new BackupCodeVerification(null, invalidPasswordResult()));
            return;
        }

        List<String> savedCodes = getSavedBackupCodes(uuid);
        if (savedCodes.isEmpty()) {
            dispatchBackupVerification(callback, new BackupCodeVerification(null, invalidPasswordResult()));
            return;
        }

        String cleanInput = inputCode.trim().toUpperCase();
        plugin.getSchedulerManager().runAsync(() -> {
            String matchedCode = null;
            PasswordHasher.VerificationResult lastResult = null;

            try {
                for (String savedCode : savedCodes) {
                    PasswordHasher.VerificationResult result = plugin.getPasswordManager()
                            .getPasswordHasher()
                            .verifyPassword(cleanInput, savedCode);
                    lastResult = result;

                    if (result == null) {
                        continue;
                    }

                    if (result.status() == PasswordHasher.HashStatus.SUCCESS
                            || (result.status() == PasswordHasher.HashStatus.INVALID_PASSWORD
                            && savedCode.equalsIgnoreCase(cleanInput))) {
                        matchedCode = savedCode;
                        break;
                    }

                    if (result.status() == PasswordHasher.HashStatus.RATE_LIMITED_PLAYER
                            || result.status() == PasswordHasher.HashStatus.RATE_LIMITED_SERVER
                            || result.status() == PasswordHasher.HashStatus.ERROR) {
                        break;
                    }
                }
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Could not verify a backup code: " + exception.getMessage());
            }

            PasswordHasher.VerificationResult result = matchedCode != null
                    ? successResult()
                    : lastResult != null ? lastResult : invalidPasswordResult();
            dispatchBackupVerification(callback, new BackupCodeVerification(matchedCode, result));
        });
    }

    /** Consumes a hash returned by verifyBackupCode, checking the stored list again. */
    public boolean consumeBackupCode(UUID uuid, String matchedHash) {
        if (uuid == null || matchedHash == null || matchedHash.isBlank()) {
            return false;
        }

        List<String> currentCodes = getSavedBackupCodes(uuid);
        boolean removed = currentCodes.removeIf(code -> code.equals(matchedHash));
        if (!removed) {
            return false;
        }

        saveBackupCodes(uuid, currentCodes);
        return true;
    }

    private int clampCodeCount(int value) {
        return Math.max(MIN_BACKUP_CODES, Math.min(MAX_BACKUP_CODES, value));
    }

    private String generateRandomBackupCode() {
        int part1 = 1000 + secureRandom.nextInt(9000);
        int part2 = 1000 + secureRandom.nextInt(9000);
        return part1 + "-" + part2;
    }

    private List<String> getSavedBackupCodes(UUID uuid) {
        List<String> codes = new ArrayList<>();
        JsonElement element = playerDataManager.getElement(uuid, "security.two-factor.backup-codes");

        if (element == null || element.isJsonNull()) {
            return codes;
        }

        if (element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                    String code = entry.getAsString().trim();
                    if (!code.isEmpty()) {
                        codes.add(code);
                    }
                }
            }
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            for (String code : element.getAsString().split(",")) {
                String cleanCode = code.trim();
                if (!cleanCode.isEmpty()) {
                    codes.add(cleanCode);
                }
            }
        }

        return codes;
    }

    private void saveBackupCodes(UUID uuid, List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            playerDataManager.remove(uuid, "security.two-factor.backup-codes");
            return;
        }

        JsonArray array = new JsonArray();
        for (String code : codes) {
            if (code != null && !code.isBlank()) {
                array.add(new JsonPrimitive(code));
            }
        }

        if (array.isEmpty()) {
            playerDataManager.remove(uuid, "security.two-factor.backup-codes");
            return;
        }

        playerDataManager.set(uuid, "security.two-factor.backup-codes", array);
    }

    // --------------------------------------------------
    // Result helpers
    // --------------------------------------------------

    private void dispatchBoolean(Consumer<Boolean> callback, boolean value) {
        if (callback == null) {
            return;
        }
        plugin.getSchedulerManager().runSync(() -> callback.accept(value));
    }

    private void dispatchBackupResult(Consumer<PasswordHasher.VerificationResult> callback, PasswordHasher.VerificationResult result) {
        if (callback == null) {
            return;
        }
        plugin.getSchedulerManager().runSync(() -> callback.accept(result));
    }

    private void dispatchBackupVerification(Consumer<BackupCodeVerification> callback, BackupCodeVerification result) {
        if (callback == null) {
            return;
        }
        plugin.getSchedulerManager().runSync(() -> callback.accept(result));
    }

    private PasswordHasher.VerificationResult invalidPasswordResult() {
        return new PasswordHasher.VerificationResult(PasswordHasher.HashStatus.INVALID_PASSWORD, false, null);
    }

    private PasswordHasher.VerificationResult successResult() {
        return new PasswordHasher.VerificationResult(PasswordHasher.HashStatus.SUCCESS, false, null);
    }
}