package pl.dawcou.astralogin.auth;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.api.events.PlayerFailedTwoFactorEvent;
import pl.dawcou.astralogin.api.events.PlayerTwoFactorSuccessEvent;
import pl.dawcou.astralogin.auth.mail.EmailSender;
import pl.dawcou.astralogin.auth.security.attempt.AttemptType;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorMethod;
import pl.dawcou.astralogin.auth.security.twofactor.method.DiscordTwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.method.EmailTwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.method.TOTPManager;
import pl.dawcou.astralogin.system.SoundManager;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;


public class TwoFactorSystem {

    private final AstraLogin plugin;
    private final LoginSystem loginSystem;

    private final Set<UUID> waitingFor2FA = ConcurrentHashMap.newKeySet();

    public TwoFactorSystem(AstraLogin plugin, LoginSystem loginSystem) {
        this.plugin = plugin;
        this.loginSystem = loginSystem;
    }

    public boolean isWaitingFor2FA(UUID uuid) {
        return waitingFor2FA.contains(uuid);
    }

    public void addWaitingFor2FA(UUID uuid) {
        waitingFor2FA.add(uuid);
    }

    public void removeWaitingFor2FA(UUID uuid) {
        waitingFor2FA.remove(uuid);
    }

    public void removeTwoFactor(UUID uuid) {
        if (uuid == null) {
            return;
        }

        removeWaitingFor2FA(uuid);
        plugin.getSessionManager().getTwoFactorSessionManager().deleteSession2FA(uuid);
        plugin.getTwoFactorManager().delete2FA(uuid);
    }

    // ----------------------------------------------------------------
    // TWO-FACTOR AUTHENTICATION
    // ----------------------------------------------------------------

    public void requestTwoFactor(Player p, boolean playReminderSound) {
        UUID uuid = p.getUniqueId();

        if (!p.isOnline() || plugin.getAccountManager().isAccountOperationInProgress(uuid, p.getName())) {
            return;
        }

        addWaitingFor2FA(uuid);

        p.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.required"));

        Title title = Title.title(
                Component.text(plugin.getLanguageManager().getMessage("title.twofactor")),
                Component.text(plugin.getLanguageManager().getMessage("twofactor.required")),
                Title.Times.times(
                        Duration.ofMillis(500),
                        Duration.ofHours(1),
                        Duration.ofMillis(500)
                )
        );

        plugin.getAdventure().player(p).showTitle(title);

        if (playReminderSound) {
            plugin.getSoundManager().playSound(p, SoundManager.SoundType.SECURITY_REMINDER);
        }

        sendMailLoginCodeIfNeeded(p, uuid);
        sendDiscordLoginCodeIfNeeded(p, uuid);
    }

    private void sendMailLoginCodeIfNeeded(Player p, UUID uuid) {
        TwoFactorManager twoFactorManager = plugin.getTwoFactorManager();
        if (twoFactorManager == null || twoFactorManager.getMethod(uuid) != TwoFactorMethod.MAIL) {
            return;
        }

        EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
        if (!emailManager.isConfigured() || emailManager.hasPendingCode(uuid)) {
            return;
        }

        String email = emailManager.getEmailAddress(uuid);
        if (!EmailSender.isValidEmail(email)) {
            return;
        }

        emailManager.sendVerificationCode(uuid, email, success -> {
            if (!p.isOnline()) {
                return;
            }

            if (success) {
                p.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.login.code-sent"));
            } else {
                p.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.send-failed"));
            }
        });
    }

    private void sendDiscordLoginCodeIfNeeded(Player p, UUID uuid) {
        TwoFactorManager twoFactorManager = plugin.getTwoFactorManager();

        if (twoFactorManager == null
                || twoFactorManager.getMethod(uuid) != TwoFactorMethod.DISCORD) {
            return;
        }

        DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

        if (!discordManager.isConnected() || !discordManager.hasDiscordAccount(uuid)) return;

        if (discordManager.hasPendingCode(uuid)) {
            p.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.login.code-pending-discord"));
            return;
        }

        discordManager.sendVerificationCode(uuid, success -> {
            if (!p.isOnline() || !isWaitingFor2FA(uuid)) {
                return;
            }

            if (success) {
                p.sendMessage(plugin.getLanguageManager()
                        .getWithPrefix("twofactor.login.code-sent-discord"));
            } else {
                p.sendMessage(plugin.getLanguageManager()
                        .getWithPrefix("twofactor.discord.send-failed"));
            }
        });
    }

    public void completeTwoFactorLogin(Player p, String ip, boolean backupCode) {
        completeTwoFactorLogin(p, ip, backupCode, () -> true);
    }

    private void completeTwoFactorLogin(
            Player p,
            String ip,
            boolean backupCode,
            BooleanSupplier consumeVerifiedCode
    ) {
        UUID uuid = p.getUniqueId();

        if (!p.isOnline() || plugin.getAccountManager().isAccountOperationInProgress(uuid, p.getName())) {
            return;
        }

        PlayerTwoFactorSuccessEvent event = new PlayerTwoFactorSuccessEvent(p, ip);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return;
        }

        boolean passwordLogin = loginSystem.hasPendingPasswordLogin(uuid);
        if (passwordLogin && !loginSystem.firePendingPasswordLoginEvent(p, ip)) {
            return;
        }

        if (passwordLogin) {
            if (!loginSystem.commitPendingPasswordLogin(p, consumeVerifiedCode)) {
                return;
            }
        } else if (consumeVerifiedCode != null && !consumeVerifiedCode.getAsBoolean()) {
            handleInvalidTwoFactorCode(p, ip);
            return;
        }

        removeWaitingFor2FA(uuid);
        loginSystem.finishLogin(p);

        if (plugin.getConfig().getBoolean("security.2fa.session.enabled")) {
            plugin.getSessionManager().getTwoFactorSessionManager()
                    .saveSession2FA(uuid, ip);
        }

        plugin.getLogManager().log(
                "Player " + p.getName() +
                        (backupCode
                                ? " entered a valid backup code and was logged in"
                                : " entered the correct 2FA code and was logged in")
        );

        plugin.getIpTrustManager().changeTrustScore(
                ip,
                plugin.getIpTrustManager().getTwofaSuccessPoints()
        );

        p.sendMessage(plugin.getLanguageManager().getWithPrefix("login.success"));
        plugin.getSuspicionManager().decrementSuspicion(uuid);
        plugin.getSoundManager().playSound(p, SoundManager.SoundType.LOGIN);

        p.sendTitle(
                plugin.getLanguageManager().getMessage("title.login"),
                plugin.getLanguageManager().getMessage("title.login-subtitle"),
                10, 40, 10
        );
    }

    public void handleInvalidTwoFactorCode(Player player, String ip) {
        PlayerFailedTwoFactorEvent event = new PlayerFailedTwoFactorEvent(player, ip);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return;
        }

        plugin.getAttemptManager().addTrial(player, AttemptType.TWOFACTOR);

        plugin.getIpTrustManager().changeTrustScore(
                ip,
                plugin.getIpTrustManager().getTwofaFailedPoints()
        );

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.wrong-code"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.WRONG_PASSWORD);
    }

    public void handleLoginCode(Player player, String inputCode, String ip) {
        UUID uuid = player.getUniqueId();

        if (isBackupCode(inputCode)) {
            verifyBackupCodeForLogin(player, uuid, inputCode, ip);
            return;
        }

        TwoFactorManager twoFactorManager = plugin.getTwoFactorManager();
        TwoFactorMethod method = twoFactorManager.getMethod(uuid);

        if (method == TwoFactorMethod.MAIL) {
            if (!requireSixDigitCode(player, inputCode)) {
                return;
            }

            EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
            if (emailManager.isCodeValid(uuid, inputCode)) {
                completeTwoFactorLogin(player, ip, false,
                        () -> emailManager.consumeCode(uuid, inputCode));
            } else if (!emailManager.hasPendingCode(uuid)) {
                sendCodeExpired(player, "twofactor.login.code-expired");
            } else {
                handleInvalidTwoFactorCode(player, ip);
            }
            return;
        }

        if (method == TwoFactorMethod.DISCORD) {
            if (!requireSixDigitCode(player, inputCode)) {
                return;
            }

            DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();
            if (discordManager.isCodeValid(uuid, inputCode)) {
                completeTwoFactorLogin(player, ip, false,
                        () -> discordManager.consumeCode(uuid, inputCode));
            } else if (!discordManager.hasPendingCode(uuid)) {
                sendCodeExpired(player, "twofactor.discord.code-expired");
            } else {
                handleInvalidTwoFactorCode(player, ip);
            }
            return;
        }

        if (method == TwoFactorMethod.TOTP) {
            if (!requireSixDigitCode(player, inputCode)) {
                return;
            }

            TOTPManager totpManager = twoFactorManager.getTotpManager();
            String savedSecret = totpManager.getSavedSecret(uuid);
            if (totpManager.verifyCode(savedSecret, Integer.parseInt(inputCode))) {
                completeTwoFactorLogin(player, ip, false, () -> true);
            } else {
                handleInvalidTwoFactorCode(player, ip);
            }
            return;
        }

        sendVerificationError(player);
    }

    public static boolean isBackupCode(String code) {
        return code != null && code.contains("-");
    }

    public void verifyBackupCode(
            Player player,
            UUID uuid,
            String inputCode,
            String ip,
            Runnable onSuccess
    ) {
        if (onSuccess == null) {
            sendVerificationError(player);
            return;
        }

        plugin.getTwoFactorManager().getTotpManager().useBackupCode(uuid, inputCode, result -> {
            if (!player.isOnline()) {
                return;
            }

            if (result == null) {
                sendVerificationError(player);
                return;
            }

            switch (result.status()) {
                case SUCCESS -> onSuccess.run();
                case INVALID_PASSWORD -> handleInvalidTwoFactorCode(player, ip);
                case RATE_LIMITED_SERVER -> sendServerBusy(player);
                case RATE_LIMITED_PLAYER -> sendRateLimit(player, result.remainingSeconds());
                default -> sendVerificationError(player);
            }
        });
    }

    private void verifyBackupCodeForLogin(Player player, UUID uuid, String inputCode, String ip) {
        var backupCodeManager = plugin.getTwoFactorManager().getBackupCodeManager();
        backupCodeManager.verifyBackupCode(uuid, inputCode, verification -> {
            if (!player.isOnline() || !isWaitingFor2FA(uuid)) {
                return;
            }

            if (verification == null || !verification.isValid()) {
                if (verification == null || verification.result() == null) {
                    sendVerificationError(player);
                    return;
                }

                switch (verification.result().status()) {
                    case INVALID_PASSWORD -> handleInvalidTwoFactorCode(player, ip);
                    case RATE_LIMITED_SERVER -> sendServerBusy(player);
                    case RATE_LIMITED_PLAYER -> sendRateLimit(player, verification.result().remainingSeconds());
                    default -> sendVerificationError(player);
                }
                return;
            }

            completeTwoFactorLogin(player, ip, true,
                    () -> backupCodeManager.consumeBackupCode(uuid, verification.matchedHash()));
        });
    }

    private boolean requireSixDigitCode(Player player, String code) {
        if (code != null && code.matches("\\d{6}")) {
            return true;
        }

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.wrong-code"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.INVALID_PASSWORD_FORMAT);
        return false;
    }

    private void sendCodeExpired(Player player, String messageKey) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix(messageKey));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
    }

    private void sendServerBusy(Player player) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix("login.server-busy"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.RATE_LIMITED);
    }

    private void sendRateLimit(Player player, long remainingSeconds) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix("login.rate-limit")
                .replace("%time%", TimeUtils.formatTime(remainingSeconds)));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.RATE_LIMITED);
    }

    private void sendVerificationError(Player player) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix("password.error"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
    }
}
