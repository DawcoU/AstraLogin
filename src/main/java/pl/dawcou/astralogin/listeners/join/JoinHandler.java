package pl.dawcou.astralogin.listeners.join;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.api.events.PlayerPremiumLoginEvent;
import pl.dawcou.astralogin.auth.LoginSystem;
import pl.dawcou.astralogin.auth.manage.spawn.SpawnType;
import pl.dawcou.astralogin.auth.security.ip.IPTrustManager;
import pl.dawcou.astralogin.auth.security.suspicious.SuspicionLevel;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

public class JoinHandler {

    private final AstraLogin plugin;
    private final JoinSessionHandler sessionHandler;
    private final JoinTimerHandler timerHandler;

    public JoinHandler(AstraLogin plugin) {
        this.plugin = plugin;
        this.sessionHandler = new JoinSessionHandler(plugin);
        this.timerHandler = new JoinTimerHandler(plugin);
    }

    public void handleJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        if (plugin.getAccountManager().isAccountOperationInProgress(uuid, p.getName())) {
            p.kickPlayer(plugin.getLanguageManager().getMessage("account-move.in-progress"));
            return;
        }

        String ip = Objects.requireNonNull(p.getAddress()).getAddress().getHostAddress();

        // Sprawdzenie wymagania Captchy na samym starcie
        if (plugin.getCaptchaManager().needsCaptcha(uuid)) {
            applyUnauthenticatedRestrictions(p);
            plugin.getCaptchaManager().startCaptcha(p);
            timerHandler.startCaptchaTimer(p);
        } else {
            continueLoginFlow(p, uuid, ip);
        }
    }

    /**
     * Wspólna metoda nakładająca restrykcje na niezweryfikowanego gracza
     */
    private void applyUnauthenticatedRestrictions(Player p) {
        if (plugin.getConfig().getBoolean("visuals.hide-unlogged-players")) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                plugin.getSchedulerManager().runForEntity(online, () -> online.hidePlayer(plugin, p));
            }
        }

        plugin.getInventoryManager().save(p);
        plugin.getSpawnManager().teleport(p, SpawnType.BEFORE_LOGIN);

        if (plugin.getConfig().getBoolean("visuals.use-blindness")) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Integer.MAX_VALUE, 0, false, false));
        }
    }

    public void continueLoginFlow(Player p, UUID uuid, String ip) {
        LoginSystem loginSystem = plugin.getLoginSystem();
        long accountOperationVersion = plugin.getAccountManager().getOperationVersion(uuid);

        if (plugin.getAccountManager().isAccountOperationInProgress(uuid, p.getName())) {
            p.kickPlayer(plugin.getLanguageManager().getMessage("account-move.in-progress"));
            return;
        }

        // Update Checker
        if (plugin.getConfig().getBoolean("settings.update.check-updates", true)
                && p.hasPermission("astralogin.update")) {

            plugin.getUpdateChecker().checkForUpdates(p);
        }

        plugin.getSchedulerManager().runAsync(() -> {
            boolean premium = plugin.getPremiumManager().isPremium(p);

            plugin.getSchedulerManager().runForEntity(p, () -> {
                if (!p.isOnline()
                        || !plugin.getAccountManager().isOperationVersionCurrent(uuid, accountOperationVersion)
                        || plugin.getAccountManager().isAccountOperationInProgress(uuid, p.getName())) {
                    return;
                }

                IPTrustManager.TrustLevel level = plugin.getIpTrustManager().getTrustLevel(ip);
                if (premium && (level != IPTrustManager.TrustLevel.FATAL && !plugin.getSuspicionManager().hasAtLeast(uuid, SuspicionLevel.MEDIUM))) {
                    PlayerPremiumLoginEvent event = new PlayerPremiumLoginEvent(p, ip);
                    Bukkit.getPluginManager().callEvent(event);
                    if (event.isCancelled()) {
                        return;
                    }

                    p.sendMessage(plugin.getLanguageManager().getWithPrefix("premium.success"));
                    plugin.getLogManager().log("Premium account detected for player " + p.getName());

                    plugin.getSuspicionManager().clearSuspicion(uuid);
                    loginSystem.finishSession(p);
                    return;
                }

                boolean passwordBypassedBySession = sessionHandler.handleSession(p, uuid, level, loginSystem);

                // Jeśli sesja przywróciła gracza całkowicie (hasło + 2FA lub samo hasło bez 2FA), przerwij
                if (loginSystem.isLoggedIn(uuid) && !loginSystem.getTwoFactorSystem().isWaitingFor2FA(uuid)) {
                    return;
                }

                // --- LOGIKA POZA SESJĄ LUB DLA BLOKADY 2FA ---
                applyUnauthenticatedRestrictions(p);

                loginSystem.removeLoggedIn(uuid);

                // Dostosowanie przypomnienia w zależności od statusu
                if (passwordBypassedBySession) {
                    p.sendMessage(plugin.getLanguageManager().getWithPrefix("session.twofactor-expired"));
                    Title title2fa = Title.title(
                            Component.text(plugin.getLanguageManager().getMessage("title.twofactor")),
                            Component.text(plugin.getLanguageManager().getMessage("twofactor.required")),
                            Title.Times.times(Duration.ofMillis(500), Duration.ofHours(1), Duration.ofMillis(500))
                    );
                    plugin.getAdventure().player(p).showTitle(title2fa);
                } else {
                    if (plugin.getPasswordManager().isRegistered(uuid)) {
                        p.sendMessage(plugin.getLanguageManager().getWithPrefix("login.reminder"));

                        Title titleLogin = Title.title(
                                Component.empty(),
                                Component.text(plugin.getLanguageManager().getMessage("login.reminder")),
                                Title.Times.times(Duration.ofMillis(500), Duration.ofHours(1), Duration.ofMillis(500))
                        );
                        plugin.getAdventure().player(p).showTitle(titleLogin);
                    } else {
                        p.sendMessage(plugin.getLanguageManager().getWithPrefix("register.reminder"));

                        Title titleRegister = Title.title(
                                Component.empty(),
                                Component.text(plugin.getLanguageManager().getMessage("register.reminder")),
                                Title.Times.times(Duration.ofMillis(500), Duration.ofHours(1), Duration.ofMillis(500))
                        );
                        plugin.getAdventure().player(p).showTitle(titleRegister);
                    }
                }

                // Timer logowania / wpisania kodu 2FA
                timerHandler.startLoginTimer(p, uuid, loginSystem);
            });
        });
    }
}
