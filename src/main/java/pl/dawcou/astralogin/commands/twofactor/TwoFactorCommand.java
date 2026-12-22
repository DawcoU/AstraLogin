package pl.dawcou.astralogin.commands.twofactor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;

import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.TwoFactorSystem;
import pl.dawcou.astralogin.auth.mail.EmailSender;
import pl.dawcou.astralogin.auth.LoginSystem;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorMethod;
import pl.dawcou.astralogin.auth.security.twofactor.method.DiscordTwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.method.EmailTwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.method.TOTPManager;
import pl.dawcou.astralogin.system.SoundManager;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class TwoFactorCommand implements CommandExecutor, TabCompleter {

    private final AstraLogin plugin;
    private final TwoFactorManager twoFactorManager;
    private final LoginSystem loginSystem;

    // Sets distinguish the purpose of an email verification code because EmailTwoFactorManager only tracks the code and expiration.
    private final TwoFactorCommandState commandState;

    public TwoFactorCommand(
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

    // --------------------------------------------------
    // Command routing
    // --------------------------------------------------

    @Override
    public boolean onCommand(@NonNull CommandSender sender, @NonNull Command command, @NonNull String label, String[] args) {
        Player player = sender instanceof Player p ? p : null;

        if (player == null) {
            sender.sendMessage(plugin.getLanguageManager().getMessage("general.only-players"));
            return true;
        }

        UUID uuid = player.getUniqueId();

        if (args.length == 0) {
            sendUsage(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("setup")) {
            if (args.length != 2) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.setup-method-usage"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return true;
            }
            return handleSetup(player, uuid, args[1]);
        }

        if (args[0].equalsIgnoreCase("unsetup")) {
            if (args.length == 1) {
                return handleUnsetup(player, uuid, null);
            }
            String unsetupCode = String.join("", java.util.Arrays.copyOfRange(args, 1, args.length)).replaceAll("\\s+", "");
            return handleUnsetup(player, uuid, unsetupCode);
        }

        String codeInput = String.join("", args).replaceAll("\\s+", "");
        handleCode(player, uuid, codeInput);
        return true;
    }

    // --------------------------------------------------
    // Setup flow and timer
    // --------------------------------------------------

    private boolean handleSetup(Player player, UUID uuid, String methodInput) {
        if (twoFactorManager.has2FA(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.already-enabled"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        if (commandState.hasSetupOrPendingCode(uuid, twoFactorManager)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.setup-already-active"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        TwoFactorMethod method = switch (methodInput.toLowerCase()) {
            case "totp" -> TwoFactorMethod.TOTP;
            case "mail", "email" -> TwoFactorMethod.MAIL;
            case "discord" -> TwoFactorMethod.DISCORD;
            default -> null;
        };

        if (method == null) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.setup-method-usage"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        switch (method) {
            case TOTP -> startTotpSetup(player, uuid);
            case MAIL -> startEmailSetup(player, uuid);
            case DISCORD -> startDiscordSetup(player, uuid);
        }

        return true;
    }

    private void startTotpSetup(Player player, UUID uuid) {
        TOTPManager totpManager = twoFactorManager.getTotpManager();
        String secret = totpManager.startSetup(uuid);
        plugin.getLogManager().log("Player " + player.getName() + " started configuring TOTP 2FA");

        for (String line : plugin.getLanguageManager().getMessageList("twofactor.setup.instructions.totp-instruction")) {
            String formattedLine = line.replace("%secret%", secret);

            if (line.contains("%secret%")) {
                String secretHover = plugin.getLanguageManager()
                        .getMessage("twofactor.setup.instructions.secret.hover")
                        .replace("%secret%", secret);

                Component component =
                        LegacyComponentSerializer.legacyAmpersand()
                                .deserialize(formattedLine)
                                .clickEvent(ClickEvent.copyToClipboard(secret))
                                .hoverEvent(HoverEvent.showText(
                                        LegacyComponentSerializer.legacyAmpersand()
                                                .deserialize(secretHover)
                                ));

                plugin.getAdventure().player(player).sendMessage(component);
            } else {
                player.sendMessage(formattedLine);
            }
        }

        // Building a QR Code Link
        String qrText = plugin.getLanguageManager().getMessage("twofactor.setup.instructions.qr-code.text");
        String qrHover = plugin.getLanguageManager().getMessage("twofactor.setup.instructions.qr-code.hover");

        String issuer = "AstraLogin";
        String encodedIssuer = java.net.URLEncoder.encode(issuer, StandardCharsets.UTF_8);
        String encodedAccount = java.net.URLEncoder.encode(issuer + ":" + player.getName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String otpAuthUri = "otpauth://totp/" + encodedAccount
                + "?secret=" + secret
                + "&issuer=" + encodedIssuer
                + "&digits=6&period=30";
        String qrUrl = "https://api.qrserver.com/v1/create-qr-code/?size=250x250&data="
                + java.net.URLEncoder.encode(otpAuthUri, StandardCharsets.UTF_8);

        LegacyComponentSerializer serializer =
                LegacyComponentSerializer.legacyAmpersand();

        Component qrComponent = serializer
                .deserialize(qrText)
                .clickEvent(ClickEvent.openUrl(qrUrl))
                .hoverEvent(HoverEvent.showText(
                        serializer.deserialize(qrHover)
                ));

        plugin.getAdventure().player(player).sendMessage(qrComponent);

        // Sending backup codes and starting the timer
        sendBackupCodes(player, totpManager.getPendingBackupCodes(uuid));
        startSetupTimer(player, uuid, TwoFactorMethod.TOTP);
    }

    private void startEmailSetup(Player player, UUID uuid) {
        EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
        if (!emailManager.isConfigured()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.not-configured"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        String email = emailManager.getEmailAddress(uuid);
        if (email == null || email.isBlank()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.not-set"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        // Generate backup codes before sending the email; save them only after verification.
        List<String> backupCodes = twoFactorManager.getTotpManager().startBackupCodeSetup(uuid);
        if (backupCodes.isEmpty()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.save-failed"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            twoFactorManager.invalidateSetup(uuid);
            return;
        }

        commandState.startEmailSetup(uuid);
        plugin.getLogManager().log("Player " + player.getName() + " started configuring MAIL 2FA");

        emailManager.sendVerificationCode(uuid, email, success -> {
            if (!player.isOnline()) {
                clearEmailSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);
                return;
            }

            if (!success) {
                clearEmailSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.send-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            for (String line : plugin.getLanguageManager().getMessageList("twofactor.setup.instructions.mail-instruction")) {
                player.sendMessage(line.replace("%email%", email));
            }

            sendBackupCodes(player, backupCodes);
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.setup-code-sent").replace("%email%", email));
            startSetupTimer(player, uuid, TwoFactorMethod.MAIL);
        });
    }

    private void startDiscordSetup(Player player, UUID uuid) {
        DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

        if (!discordManager.isConnected()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.bot-offline"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        if (!discordManager.hasDiscordAccount(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.not-linked"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        List<String> backupCodes = twoFactorManager.getTotpManager().startBackupCodeSetup(uuid);

        if (backupCodes.isEmpty()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.save-failed"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            twoFactorManager.invalidateSetup(uuid);
            return;
        }

        commandState.startDiscordSetup(uuid);

        plugin.getLogManager().log(
                "Player " + player.getName() + " started configuring DISCORD 2FA"
        );

        discordManager.sendVerificationCode(uuid, success -> {
            if (!player.isOnline()) {
                clearDiscordSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);
                return;
            }

            if (!success) {
                clearDiscordSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);

                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.send-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            for (String line : plugin.getLanguageManager().getMessageList("twofactor.setup.instructions.discord-instruction")) {
                player.sendMessage(line);
            }

            sendBackupCodes(player, backupCodes);

            player.sendMessage(
                    plugin.getLanguageManager().getWithPrefix("twofactor.discord.setup-code-sent")
            );

            startSetupTimer(player, uuid, TwoFactorMethod.DISCORD);
        });
    }

    private void clearDiscordSetupState(UUID uuid) {
        commandState.clearDiscordSetup(uuid);
    }

    private void sendBackupCodes(Player player, List<String> backupCodes) {
        if (backupCodes == null || backupCodes.isEmpty()) {
            return;
        }

        List<String> template = plugin.getLanguageManager().getMessageList("twofactor.setup.backup-codes");
        if (template == null) {
            return;
        }

        for (String line : template) {
            if (line.contains("%codes%")) {
                for (String code : backupCodes) {
                    player.sendMessage(line.replace("%codes%", code));
                }
            } else {
                player.sendMessage(line);
            }
        }
    }

    private void startSetupTimer(Player player, UUID uuid, TwoFactorMethod method) {
        String timerFormat = plugin.getLanguageManager().getMessage("twofactor.setup-timer");
        String expiredMessage = plugin.getLanguageManager().getWithPrefix("twofactor.expired");

        plugin.getSchedulerManager().runSyncRepeating(task -> {
            if (!player.isOnline()) {
                task.cancel();

                if (method == TwoFactorMethod.MAIL) {
                    clearEmailSetupState(uuid);
                } else if (method == TwoFactorMethod.DISCORD) {
                    clearDiscordSetupState(uuid);
                }

                twoFactorManager.invalidateSetup(uuid);
                return;
            }

            if (twoFactorManager.has2FA(uuid)) {
                task.cancel();

                if (method == TwoFactorMethod.MAIL) {
                    clearEmailSetupState(uuid);
                } else if (method == TwoFactorMethod.DISCORD) {
                    clearDiscordSetupState(uuid);
                }

                return;
            }

            if (method == TwoFactorMethod.MAIL && commandState.isCompletingEmailSetup(uuid)) {
                task.cancel();
                return;
            }

            if (method == TwoFactorMethod.DISCORD && commandState.isCompletingDiscordSetup(uuid)) {
                task.cancel();
                return;
            }

            String remainingTime;

            if (method == TwoFactorMethod.TOTP) {
                TOTPManager totpManager = twoFactorManager.getTotpManager();

                if (!totpManager.isSetupActive(uuid)) {
                    task.cancel();

                    player.sendMessage(expiredMessage);
                    plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);

                    plugin.getLogManager().log(
                            "Player " + player.getName() + " did not complete TOTP 2FA setup in time"
                    );
                    return;
                }

                remainingTime = totpManager.getRemainingTime(uuid);

            } else if (method == TwoFactorMethod.MAIL) {
                if (!commandState.isEmailSetupRequested(uuid)) {
                    task.cancel();
                    return;
                }

                EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();

                if (!emailManager.hasPendingCode(uuid)) {
                    task.cancel();

                    clearEmailSetupState(uuid);
                    twoFactorManager.invalidateSetup(uuid);

                    player.sendMessage(expiredMessage);
                    plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);

                    plugin.getLogManager().log(
                            "Player " + player.getName() + " did not complete MAIL 2FA setup in time"
                    );
                    return;
                }

                remainingTime = TimeUtils.formatTime(emailManager.getRemainingTime(uuid));

            } else {
                if (!commandState.isDiscordSetupRequested(uuid)) {
                    task.cancel();
                    return;
                }

                DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

                if (!discordManager.hasPendingCode(uuid)) {
                    task.cancel();

                    clearDiscordSetupState(uuid);
                    twoFactorManager.invalidateSetup(uuid);

                    player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.code-expired"));
                    plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);

                    plugin.getLogManager().log(
                            "Player " + player.getName() + " did not complete DISCORD 2FA setup in time"
                    );
                    return;
                }

                remainingTime = TimeUtils.formatTime(discordManager.getRemainingTime(uuid));
            }

            plugin.getSchedulerManager().runForEntity(player, () -> player.sendActionBar(timerFormat.replace("%seconds%", remainingTime)));

        }, 0, 1, TimeUnit.SECONDS);
    }

    // --------------------------------------------------
    // Code verification
    // --------------------------------------------------

    private void handleCode(Player player, UUID uuid, String inputCode) {
        if (inputCode == null || inputCode.isBlank()) {
            sendUsage(player);
            return;
        }

        String code = inputCode.trim();
        String ip = getPlayerIp(player);

        if (commandState.isEmailSetupRequested(uuid)) {
            handleEmailSetupCode(player, uuid, code);
            return;
        }
        if (commandState.isDiscordSetupRequested(uuid)) {
            handleDiscordSetupCode(player, uuid, code);
            return;
        }
        if (twoFactorManager.getTotpManager().isSetupActive(uuid)) {
            handleTotpSetupCode(player, uuid, code);
            return;
        }
        if (commandState.isEmailUnsetupRequested(uuid)) {
            handleEmailUnsetupCode(player, uuid, code);
            return;
        }
        if (loginSystem.getTwoFactorSystem().isWaitingFor2FA(uuid)) {
            loginSystem.getTwoFactorSystem().handleLoginCode(player, code, ip);
            return;
        }

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.not-needed"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
    }

    private void handleTotpSetupCode(Player player, UUID uuid, String inputCode) {
        if (!requireSixDigitCode(player, inputCode)) {
            return;
        }

        TOTPManager totpManager = twoFactorManager.getTotpManager();
        String secret = totpManager.getPendingSecret(uuid);
        if (!totpManager.verifyCode(secret, Integer.parseInt(inputCode))) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.wrong-code"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.WRONG_PASSWORD);
            return;
        }

        totpManager.save2FA(uuid, secret, success -> {
            if (!player.isOnline()) {
                return;
            }
            if (!success) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.save-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                twoFactorManager.invalidateSetup(uuid);
                return;
            }

            plugin.getLogManager().log("Player " + player.getName() + " successfully completed TOTP 2FA setup");
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.success"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
        });
    }

    private void handleEmailSetupCode(Player player, UUID uuid, String inputCode) {
        if (!requireSixDigitCode(player, inputCode)) {
            return;
        }

        EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
        if (!emailManager.verifyCode(uuid, inputCode)) {
            if (!emailManager.hasPendingCode(uuid)) {
                clearEmailSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.code-expired"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            } else {
                loginSystem.getTwoFactorSystem().handleInvalidTwoFactorCode(player, getPlayerIp(player));
            }
            return;
        }

        String email = emailManager.getEmailAddress(uuid);
        if (!EmailSender.isValidEmail(email)) {
            clearEmailSetupState(uuid);
            twoFactorManager.invalidateSetup(uuid);
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.save-failed"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        // Mark completion immediately so the setup timer does not treat the consumed code as expiration.
        commandState.beginEmailSetupCompletion(uuid);

        twoFactorManager.getTotpManager().savePendingBackupCodes(uuid, success -> {
            commandState.finishEmailSetupCompletion(uuid);

            if (success) {
                plugin.getPlayerDataManager().set(uuid, "security.two-factor.enabled", true);
                plugin.getPlayerDataManager().set(uuid, "security.two-factor.method", TwoFactorMethod.MAIL.getConfigValue());
                plugin.getPlayerDataManager().remove(uuid, "security.two-factor.secret");
                emailManager.invalidateCode(uuid);
            }

            if (!player.isOnline()) {
                if (!success) {
                    twoFactorManager.invalidateSetup(uuid);
                }
                return;
            }

            if (!success) {
                twoFactorManager.invalidateSetup(uuid);
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.save-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            plugin.getLogManager().log("Player " + player.getName() + " successfully completed MAIL 2FA setup");
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.success"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
        });
    }

    private void handleDiscordSetupCode(Player player, UUID uuid, String inputCode) {
        if (!requireSixDigitCode(player, inputCode)) {
            return;
        }

        DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

        if (!discordManager.verifyCode(uuid, inputCode)) {
            if (!discordManager.hasPendingCode(uuid)) {
                clearDiscordSetupState(uuid);
                twoFactorManager.invalidateSetup(uuid);

                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.code-expired"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            } else {
                loginSystem.getTwoFactorSystem().handleInvalidTwoFactorCode(player, getPlayerIp(player));
            }

            return;
        }

        commandState.beginDiscordSetupCompletion(uuid);

        twoFactorManager.getTotpManager().savePendingBackupCodes(uuid, success -> {
            commandState.finishDiscordSetupCompletion(uuid);

            if (success) {
                plugin.getPlayerDataManager().set(uuid, "security.two-factor.enabled", true);
                plugin.getPlayerDataManager().set(
                        uuid,
                        "security.two-factor.method",
                        TwoFactorMethod.DISCORD.getConfigValue()
                );

                plugin.getPlayerDataManager().remove(uuid, "security.two-factor.secret");
                discordManager.invalidateCode(uuid);
            }

            if (!player.isOnline()) {
                if (!success) {
                    twoFactorManager.invalidateSetup(uuid);
                }
                return;
            }

            if (!success) {
                twoFactorManager.invalidateSetup(uuid);

                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.save-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            plugin.getLogManager().log(
                    "Player " + player.getName() + " successfully completed DISCORD 2FA setup"
            );

            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.success"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
        });
    }

    // --------------------------------------------------
    // Unsetup and removal
    // --------------------------------------------------

    private boolean handleUnsetup(Player player, UUID uuid, String inputCode) {
        if (!twoFactorManager.has2FA(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.not-enabled"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        TwoFactorMethod method = twoFactorManager.getMethod(uuid);
        if (inputCode == null) {
            if (method == TwoFactorMethod.MAIL) {
                requestMailUnsetupCode(player, uuid);
            } else if (method == TwoFactorMethod.DISCORD) {
                requestDiscordUnsetupCode(player, uuid);
            } else {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.unsetup.instructions"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            }

            return true;
        }

        String code = inputCode.trim();
        if (TwoFactorSystem.isBackupCode(code)) {
            loginSystem.getTwoFactorSystem().verifyBackupCode(
                    player,
                    uuid,
                    code,
                    getPlayerIp(player),
                    () -> completeTwoFactorRemoval(player, uuid, true)
            );
            return true;
        }

        if (method == TwoFactorMethod.MAIL) {
            if (!commandState.isEmailUnsetupRequested(uuid)) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.unsetup.mail-required"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return true;
            }
            handleEmailUnsetupCode(player, uuid, code);
            return true;
        }

        if (method == TwoFactorMethod.DISCORD) {
            if (!commandState.isDiscordUnsetupRequested(uuid)) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.unsetup-required"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return true;
            }

            handleDiscordUnsetupCode(player, uuid, code);
            return true;
        }

        if (method == TwoFactorMethod.TOTP) {
            if (!requireSixDigitCode(player, code)) {
                return true;
            }

            TOTPManager totpManager = twoFactorManager.getTotpManager();
            String savedSecret = totpManager.getSavedSecret(uuid);
            if (totpManager.verifyCode(savedSecret, Integer.parseInt(code))) {
                completeTwoFactorRemoval(player, uuid, false);
            } else {
                loginSystem.getTwoFactorSystem().handleInvalidTwoFactorCode(player, getPlayerIp(player));
            }
            return true;
        }

        sendVerificationError(player);
        return true;
    }

    private void requestMailUnsetupCode(Player player, UUID uuid) {
        EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
        if (!emailManager.isConfigured()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.not-configured"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        if (commandState.isEmailUnsetupRequested(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.unsetup.code-pending"));
            return;
        }

        String email = emailManager.getEmailAddress(uuid);
        if (email == null || email.isBlank()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.not-set"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        if (emailManager.hasPendingCode(uuid)) {
            emailManager.invalidateCode(uuid);
        }

        commandState.startEmailUnsetup(uuid);

        emailManager.sendVerificationCode(uuid, email, success -> {
            if (!player.isOnline()) {
                commandState.clearEmailUnsetup(uuid);
                emailManager.invalidateCode(uuid);
                return;
            }

            if (!success) {
                commandState.clearEmailUnsetup(uuid);
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.send-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.unsetup.code-sent").replace("%email%", email));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
        });
    }

    private void requestDiscordUnsetupCode(Player player, UUID uuid) {
        DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

        if (!discordManager.isConnected() || !discordManager.hasDiscordAccount(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.not-linked"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        if (commandState.isDiscordUnsetupRequested(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.unsetup.code-pending"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return;
        }

        discordManager.invalidateCode(uuid);
        commandState.startDiscordUnsetup(uuid);

        discordManager.sendVerificationCode(uuid, success -> {
            if (!player.isOnline()) {
                commandState.clearDiscordUnsetup(uuid);
                discordManager.invalidateCode(uuid);
                return;
            }

            if (!success) {
                commandState.clearDiscordUnsetup(uuid);

                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.send-failed"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return;
            }

            player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.unsetup-code-sent"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
        });
    }

    private void handleEmailUnsetupCode(Player player, UUID uuid, String inputCode) {
        if (!requireSixDigitCode(player, inputCode)) {
            return;
        }

        EmailTwoFactorManager emailManager = twoFactorManager.getEmailManager();
        if (!emailManager.verifyCode(uuid, inputCode)) {
            if (!emailManager.hasPendingCode(uuid)) {
                commandState.clearEmailUnsetup(uuid);
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.mail.code-expired"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            } else {
                loginSystem.getTwoFactorSystem().handleInvalidTwoFactorCode(player, getPlayerIp(player));
            }
            return;
        }

        commandState.clearEmailUnsetup(uuid);
        completeTwoFactorRemoval(player, uuid, false);
    }

    private void handleDiscordUnsetupCode(Player player, UUID uuid, String inputCode) {
        if (!requireSixDigitCode(player, inputCode)) {
            return;
        }

        DiscordTwoFactorManager discordManager = twoFactorManager.getDiscordManager();

        if (!discordManager.verifyCode(uuid, inputCode)) {
            if (!discordManager.hasPendingCode(uuid)) {
                commandState.clearDiscordUnsetup(uuid);

                player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.discord.code-expired"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            } else {
                loginSystem.getTwoFactorSystem().handleInvalidTwoFactorCode(player, getPlayerIp(player));
            }

            return;
        }

        commandState.clearDiscordUnsetup(uuid);
        completeTwoFactorRemoval(player, uuid, false);
    }

    private void completeTwoFactorRemoval(Player player, UUID uuid, boolean backupCode) {
        commandState.clearAll(uuid);
        loginSystem.getTwoFactorSystem().removeTwoFactor(uuid);
        if (!loginSystem.isLoggedIn(uuid)) {
            loginSystem.finishLogin(player);
        }

        plugin.getLogManager().log(
                backupCode
                        ? "Player " + player.getName() + " removed 2FA protection using a backup code"
                        : "Player " + player.getName() + " removed 2FA protection"
        );

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.removed-success"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
    }

    // --------------------------------------------------
    // Security, state and helpers
    // --------------------------------------------------

    private void clearEmailSetupState(UUID uuid) {
        commandState.clearEmailSetup(uuid);
    }

    private boolean requireSixDigitCode(Player player, String code) {
        if (code != null && code.matches("\\d{6}")) {
            return true;
        }

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.wrong-code"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.INVALID_PASSWORD_FORMAT);
        return false;
    }

    private void sendVerificationError(Player player) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix("password.error"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
    }

    private void sendUsage(Player player) {
        player.sendMessage(plugin.getLanguageManager().getWithPrefix("twofactor.usage"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
    }

    private String getPlayerIp(Player player) {
        InetSocketAddress address = player.getAddress();
        if (address == null || address.getAddress() == null) {
            return "unknown";
        }
        return address.getAddress().getHostAddress();
    }

    // --------------------------------------------------
    // Tab completion
    // --------------------------------------------------

    @Override
    public List<String> onTabComplete(@NonNull CommandSender sender, Command command, @NonNull String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("2fa") && !command.getName().equalsIgnoreCase("tfa")) {
        return null;
        }

        if (args.length == 1) {
            String input = args[0].toLowerCase();
            if (input.matches("\\d+")) {
                return Collections.emptyList();
            }

            return Stream.of("setup", "unsetup")
                    .filter(value -> value.startsWith(input))
                    .collect(Collectors.toList());
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("setup")) {
            String input = args[1].toLowerCase();
            return Stream.of("totp", "mail", "discord")
                    .filter(value -> value.startsWith(input))
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }
}
