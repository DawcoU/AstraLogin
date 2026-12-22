package pl.dawcou.astralogin.commands.twofactor;

import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks command-side setup and removal flows that are not persisted by the 2FA managers. */
public final class TwoFactorCommandState {

    public TwoFactorCommandState() {}

    private final Set<UUID> emailSetupRequests = ConcurrentHashMap.newKeySet();
    private final Set<UUID> completingEmailSetups = ConcurrentHashMap.newKeySet();
    private final Set<UUID> emailUnsetupRequests = ConcurrentHashMap.newKeySet();

    private final Set<UUID> discordSetupRequests = ConcurrentHashMap.newKeySet();
    private final Set<UUID> completingDiscordSetups = ConcurrentHashMap.newKeySet();
    private final Set<UUID> discordUnsetupRequests = ConcurrentHashMap.newKeySet();

    boolean isEmailSetupRequested(UUID uuid) { return emailSetupRequests.contains(uuid); }
    void startEmailSetup(UUID uuid) { emailSetupRequests.add(uuid); }
    void beginEmailSetupCompletion(UUID uuid) {
        emailSetupRequests.remove(uuid);
        completingEmailSetups.add(uuid);
    }
    boolean isCompletingEmailSetup(UUID uuid) { return completingEmailSetups.contains(uuid); }
    void finishEmailSetupCompletion(UUID uuid) { completingEmailSetups.remove(uuid); }
    void clearEmailSetup(UUID uuid) {
        emailSetupRequests.remove(uuid);
        completingEmailSetups.remove(uuid);
    }

    boolean isDiscordSetupRequested(UUID uuid) { return discordSetupRequests.contains(uuid); }
    void startDiscordSetup(UUID uuid) { discordSetupRequests.add(uuid); }
    void beginDiscordSetupCompletion(UUID uuid) {
        discordSetupRequests.remove(uuid);
        completingDiscordSetups.add(uuid);
    }
    boolean isCompletingDiscordSetup(UUID uuid) { return completingDiscordSetups.contains(uuid); }
    void finishDiscordSetupCompletion(UUID uuid) { completingDiscordSetups.remove(uuid); }
    void clearDiscordSetup(UUID uuid) {
        discordSetupRequests.remove(uuid);
        completingDiscordSetups.remove(uuid);
    }

    boolean isEmailUnsetupRequested(UUID uuid) { return emailUnsetupRequests.contains(uuid); }
    void startEmailUnsetup(UUID uuid) { emailUnsetupRequests.add(uuid); }
    void clearEmailUnsetup(UUID uuid) { emailUnsetupRequests.remove(uuid); }

    boolean isDiscordUnsetupRequested(UUID uuid) { return discordUnsetupRequests.contains(uuid); }
    void startDiscordUnsetup(UUID uuid) { discordUnsetupRequests.add(uuid); }
    void clearDiscordUnsetup(UUID uuid) { discordUnsetupRequests.remove(uuid); }

    boolean isPlayerSettingUp(UUID uuid, TwoFactorManager manager) {
        return manager.getTotpManager().isSetupActive(uuid)
                || hasCommandSetup(uuid);
    }

    boolean hasSetupOrPendingCode(UUID uuid, TwoFactorManager manager) {
        return manager.isSetupActive(uuid) || hasCommandSetup(uuid);
    }

    private boolean hasCommandSetup(UUID uuid) {
        return emailSetupRequests.contains(uuid)
                || completingEmailSetups.contains(uuid)
                || discordSetupRequests.contains(uuid)
                || completingDiscordSetups.contains(uuid);
    }

    void clearAll(UUID uuid) {
        clearEmailSetup(uuid);
        clearEmailUnsetup(uuid);
        clearDiscordSetup(uuid);
        clearDiscordUnsetup(uuid);
    }
}
