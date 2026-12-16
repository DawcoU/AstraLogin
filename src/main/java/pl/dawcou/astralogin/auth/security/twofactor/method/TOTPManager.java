package pl.dawcou.astralogin.auth.security.twofactor.method;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;

import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.password.PasswordHasher;
import pl.dawcou.astralogin.auth.security.encryption.EncryptedDataType;
import pl.dawcou.astralogin.auth.security.encryption.EncryptionException;
import pl.dawcou.astralogin.data.PlayerDataManager;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class TOTPManager {

    private final AstraLogin plugin;
    private final PlayerDataManager playerDataManager;
    private final GoogleAuthenticator gAuth;

    private volatile long setupTimeoutMillis;

    private final Map<UUID, String> pendingSetups = new ConcurrentHashMap<>();
    private final Map<UUID, Long> setupExpirations = new ConcurrentHashMap<>();

    public TOTPManager(AstraLogin plugin, PlayerDataManager playerDataManager, long setupTimeoutMillis) {
        this.plugin = plugin;
        this.playerDataManager = playerDataManager;
        this.setupTimeoutMillis = Math.max(1L, setupTimeoutMillis);
        this.gAuth = new GoogleAuthenticator();
    }

    // --------------------------------------------------
    // Configuration and lifecycle
    // --------------------------------------------------

    public void updateSetupTimeout(long setupTimeoutMillis) {
        this.setupTimeoutMillis = Math.max(1L, setupTimeoutMillis);
    }

    public void reload() {
        String configuredTimeout = plugin.getConfig().getString("security.2fa.setup-timeout", "2 minutes");
        updateSetupTimeout(TimeUtils.parseTime(configuredTimeout, 120000L));
    }

    // --------------------------------------------------
    // Setup lifecycle and timeouts
    // --------------------------------------------------

    public String startSetup(UUID uuid) {
        invalidateSetup(uuid);

        GoogleAuthenticatorKey key = gAuth.createCredentials();
        String secret = key.getKey();

        pendingSetups.put(uuid, secret);
        setupExpirations.put(uuid, System.currentTimeMillis() + setupTimeoutMillis);
        plugin.getTwoFactorManager().getBackupCodeManager().startSetup(uuid);

        return secret;
    }

    public List<String> startBackupCodeSetup(UUID uuid) {
        return plugin.getTwoFactorManager().getBackupCodeManager().startSetup(uuid);
    }

    public boolean isSetupActive(UUID uuid) {
        String secret = pendingSetups.get(uuid);
        Long expiration = setupExpirations.get(uuid);

        if (secret == null || expiration == null) {
            return false;
        }

        if (System.currentTimeMillis() >= expiration) {
            invalidateSetup(uuid);
            return false;
        }

        return true;
    }

    public String getPendingSecret(UUID uuid) {
        return pendingSetups.get(uuid);
    }

    public List<String> getPendingBackupCodes(UUID uuid) {
        return plugin.getTwoFactorManager().getBackupCodeManager().getPendingCodes(uuid);
    }

    public String getRemainingTime(UUID uuid) {
        Long expiration = setupExpirations.get(uuid);
        if (expiration == null) {
            return "0m 0s";
        }

        long remainingSeconds = (expiration - System.currentTimeMillis()) / 1000;
        if (remainingSeconds <= 0) {
            invalidateSetup(uuid);
            return "0m 0s";
        }

        return TimeUtils.formatTime(remainingSeconds);
    }

    public void invalidateSetup(UUID uuid) {
        if (uuid == null) {
            return;
        }

        pendingSetups.remove(uuid);
        setupExpirations.remove(uuid);
        plugin.getTwoFactorManager().getBackupCodeManager().clearPending(uuid);
    }

    // --------------------------------------------------
    // TOTP verification and storage
    // --------------------------------------------------

    public boolean verifyCode(String secret, int code) {
        if (secret == null || secret.isBlank() || code < 0 || code > 999999) {
            return false;
        }

        try {
            return gAuth.authorize(secret, code);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    public String getSavedSecret(UUID uuid) {
        if (uuid == null) {
            return null;
        }

        String encryptedSecret = playerDataManager.getString(uuid, "security.two-factor.secret");
        if (encryptedSecret == null || encryptedSecret.isBlank()) {
            return null;
        }

        // Backwards compatibility for secrets stored before encryption was added.
        if (!encryptedSecret.startsWith("v1.")) {
            return encryptedSecret;
        }

        try {
            return plugin.getEncryptionManager().decrypt(encryptedSecret, uuid, EncryptedDataType.TWO_FACTOR_SECRET);
        } catch (EncryptionException exception) {
            plugin.getLogger().warning("Could not decrypt TOTP secret for player " + uuid + ".");
            return null;
        }
    }

    public void save2FA(UUID uuid, String secret, Consumer<Boolean> callback) {
        if (uuid == null || secret == null || secret.isBlank() || !isSetupActive(uuid) || !secret.equals(pendingSetups.get(uuid))) {
            dispatchBoolean(callback, false);
            return;
        }

        plugin.getTwoFactorManager().getBackupCodeManager().hashAndSavePending(uuid, false, saved -> {
            if (!saved) {
                dispatchBoolean(callback, false);
                return;
            }

            // Setup could expire while backup codes were being hashed asynchronously.
            if (!isSetupActive(uuid) || !secret.equals(pendingSetups.get(uuid))) {
                dispatchBoolean(callback, false);
                return;
            }

            final String encryptedSecret;
            try {
                encryptedSecret = plugin.getEncryptionManager().encrypt(secret, uuid, EncryptedDataType.TWO_FACTOR_SECRET);
            } catch (EncryptionException exception) {
                plugin.getLogger().severe("Could not encrypt TOTP secret for player " + uuid + ".");
                dispatchBoolean(callback, false);
                return;
            }

            playerDataManager.set(uuid, "security.two-factor.enabled", true);
            playerDataManager.set(uuid, "security.two-factor.method", "TOTP");
            playerDataManager.set(uuid, "security.two-factor.secret", encryptedSecret);

            invalidateSetup(uuid);
            dispatchBoolean(callback, true);
        });
    }

    // --------------------------------------------------
    // Backup code delegation
    // --------------------------------------------------

    public void savePendingBackupCodes(UUID uuid, Consumer<Boolean> callback) {
        plugin.getTwoFactorManager().getBackupCodeManager().savePendingBackupCodes(uuid, callback);
    }

    public void useBackupCode(UUID uuid, String inputCode, Consumer<PasswordHasher.VerificationResult> callback) {
        plugin.getTwoFactorManager().getBackupCodeManager().useBackupCode(uuid, inputCode, callback);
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
}