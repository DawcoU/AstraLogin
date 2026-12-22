package pl.dawcou.astralogin.auth.security.twofactor.method;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.SessionDisconnectEvent;
import net.dv8tion.jda.api.events.session.SessionRecreateEvent;
import net.dv8tion.jda.api.events.session.SessionResumeEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.system.SoundManager;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class DiscordTwoFactorManager {

    private static final String LINK_PATH = "account.discord.user-id";
    private static final String LINK_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final AstraLogin plugin;
    private final SecureRandom secureRandom = new SecureRandom();

    private final Map<String, PendingLink> pendingLinks = new ConcurrentHashMap<>();
    private final Map<UUID, Long> activeLinkSessions = new ConcurrentHashMap<>();

    private final Map<UUID, PendingCode> pendingCodes = new ConcurrentHashMap<>();
    private final Map<UUID, Long> linkCooldowns = new ConcurrentHashMap<>();

    private final ScheduledExecutorService reconnectExecutor =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "AstraLogin-Discord");
                thread.setDaemon(true);
                return thread;
            });

    private volatile DiscordGateway gateway;
    private volatile ScheduledFuture<?> reconnectTask;
    private volatile boolean shuttingDown;
    private volatile boolean connecting;
    private long connectionGeneration;

    private volatile long linkCodeLifetimeMillis;
    private volatile long codeLifetimeMillis;
    private volatile long linkCooldownMillis;

    public DiscordTwoFactorManager(
            AstraLogin plugin,
            long linkCodeLifetimeMillis,
            long codeLifetimeMillis
    ) {
        this.plugin = plugin;
        this.linkCodeLifetimeMillis = Math.max(1L, linkCodeLifetimeMillis);
        this.codeLifetimeMillis = Math.max(1L, codeLifetimeMillis);
        reloadLinkCooldown();
    }

    // --- Configuration ---

    public void updateConfig(long linkCodeLifetimeMillis, long codeLifetimeMillis) {
        this.linkCodeLifetimeMillis = Math.max(1L, linkCodeLifetimeMillis);
        this.codeLifetimeMillis = Math.max(1L, codeLifetimeMillis);
        reloadLinkCooldown();
    }

    public void reloadLinkCooldown() {
        String configured = plugin.getConfig().getString("security.2fa.discord.cooldown-link", "5 seconds");
        this.linkCooldownMillis = Math.max(0L, TimeUtils.parseTime(configured, 5000L));
    }

    public boolean isConfigured() {
        String token = plugin.getConfig().getString("security.2fa.discord.token", "");
        return !token.isBlank();
    }

    public boolean isConnected() {
        DiscordGateway current = gateway;
        return current != null && current.isReady() && !shuttingDown;
    }

    // --- Bot lifecycle ---

    public synchronized void start() {
        if (shuttingDown) {
            plugin.getLogger().warning("[Discord 2FA] Cannot start: manager is shutting down.");
            return;
        }

        if (!isConfigured()) {
            plugin.getLogger().severe("[Discord 2FA] Missing bot token!");
            return;
        }

        if (connecting || gateway != null) {
            return;
        }

        connecting = true;
        long generation = ++connectionGeneration;
        String token = plugin.getConfig().getString("security.2fa.discord.token", "");

        reconnectExecutor.execute(() -> openGateway(token, generation));
    }

    private void openGateway(String token, long generation) {
        try {
            JdaDiscordGateway created = new JdaDiscordGateway(token, new GatewayCallbacks() {
                @Override
                public void onDirectLinkCommand(long discordUserId, String code, Consumer<String> reply) {
                    handleLinkCommand(discordUserId, code, reply);
                }

                @Override
                public void onDisconnected() {
                    plugin.getLogger().warning("[Discord 2FA] Bot disconnected from gateway.");
                }

                @Override
                public void onResumed() {
                    plugin.getLogger().info("[Discord 2FA] Bot session resumed.");
                }

                @Override
                public void onRecreated() {
                    plugin.getLogger().info("[Discord 2FA] Bot session recreated.");
                }
            }, plugin.getLogger());

            synchronized (DiscordTwoFactorManager.this) {
                if (shuttingDown || generation != connectionGeneration) {
                    created.close();
                    return;
                }

                gateway = created;
                connecting = false;
            }

            plugin.getLogger().info("[Discord 2FA] Bot connected as " + created.getBotUsername());
        } catch (RuntimeException exception) {
            synchronized (DiscordTwoFactorManager.this) {
                if (generation != connectionGeneration) {
                    return;
                }
                connecting = false;
            }

            plugin.getLogger().log(Level.SEVERE, "[Discord 2FA] Could not connect to Discord.", exception);
            scheduleReconnect();
        }
    }

    private synchronized void scheduleReconnect() {
        if (shuttingDown || !isConfigured()) {
            return;
        }

        if (reconnectTask != null && !reconnectTask.isDone()) {
            return;
        }

        reconnectTask = reconnectExecutor.schedule(() -> {
            synchronized (DiscordTwoFactorManager.this) {
                reconnectTask = null;
            }
            start();
        }, 30L, TimeUnit.SECONDS);

        plugin.getLogger().info("[Discord 2FA] Retrying connection in 30 seconds.");
    }

    public synchronized void shutdown() {
        shuttingDown = true;
        connectionGeneration++;

        if (reconnectTask != null) {
            reconnectTask.cancel(false);
            reconnectTask = null;
        }

        DiscordGateway current = gateway;
        gateway = null;
        connecting = false;

        pendingLinks.clear();
        activeLinkSessions.clear();

        pendingCodes.clear();
        linkCooldowns.clear();

        if (current != null) {
            current.close();
        }

        reconnectExecutor.shutdown();
        try {
            if (!reconnectExecutor.awaitTermination(5L, TimeUnit.SECONDS)) {
                reconnectExecutor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            reconnectExecutor.shutdownNow();
        }
    }

    public synchronized void restart() {
        if (shuttingDown) {
            return;
        }

        connectionGeneration++;

        if (reconnectTask != null) {
            reconnectTask.cancel(false);
            reconnectTask = null;
        }

        DiscordGateway current = gateway;
        gateway = null;
        connecting = false;

        reconnectExecutor.execute(() -> {
            if (current != null) {
                current.close();
            }

            start();
        });
    }

    // --- Discord profile ---

    public String getBotProfileUrl() {
        DiscordGateway current = gateway;
        if (current == null) {
            return null;
        }
        return "https://discord.com/users/" + current.getBotUserId();
    }

    // --- Account linking ---

    public boolean isLinkOnCooldown(UUID uuid) {
        if (uuid == null) {
            return false;
        }

        Long expiresAt = linkCooldowns.get(uuid);
        if (expiresAt == null) {
            return false;
        }

        if (System.currentTimeMillis() >= expiresAt) {
            linkCooldowns.remove(uuid);
            return false;
        }

        return true;
    }

    public long getLinkCooldownRemainingSeconds(UUID uuid) {
        if (uuid == null) {
            return 0L;
        }

        Long expiresAt = linkCooldowns.get(uuid);
        if (expiresAt == null) {
            return 0L;
        }

        long remainingMillis = expiresAt - System.currentTimeMillis();
        if (remainingMillis <= 0L) {
            linkCooldowns.remove(uuid);
            return 0L;
        }

        return (remainingMillis + 999L) / 1000L;
    }

    public synchronized String startLink(UUID uuid) {
        if (uuid == null || !isConnected() || getDiscordId(uuid) != null) {
            return null;
        }

        invalidateLink(uuid);

        if (linkCooldownMillis > 0L) {
            linkCooldowns.put(uuid, System.currentTimeMillis() + linkCooldownMillis);
        }

        String code = generateLinkCode();
        long expiresAt = System.currentTimeMillis() + linkCodeLifetimeMillis;

        activeLinkSessions.put(uuid, expiresAt);
        pendingLinks.put(code, new PendingLink(uuid, expiresAt));

        return code;
    }

    public synchronized void invalidateLink(UUID uuid) {
        if (uuid == null) {
            return;
        }

        activeLinkSessions.remove(uuid);
        pendingLinks.entrySet().removeIf(entry -> entry.getValue().uuid().equals(uuid));
    }

    public String getDiscordId(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        String id = plugin.getPlayerDataManager().getString(uuid, LINK_PATH);
        return id == null || id.isBlank() ? null : id;
    }

    public boolean hasDiscordAccount(UUID uuid) {
        return getDiscordId(uuid) != null;
    }

    public boolean isDiscordIdLinked(String discordId) {
        if (discordId == null || discordId.isBlank()) {
            return false;
        }

        return plugin.getPlayerDataManager().getAllPlayerUUIDs().stream()
                .anyMatch(uuid -> discordId.equals(getDiscordId(uuid)));
    }

    public void unlink(UUID uuid) {
        if (uuid == null) {
            return;
        }

        invalidateLink(uuid);
        invalidateCode(uuid);
        plugin.getPlayerDataManager().remove(uuid, LINK_PATH);
    }

    private void handleLinkCommand(long discordUserId, String rawCode, Consumer<String> reply) {
        String code = rawCode.toUpperCase(Locale.ROOT);
        PendingLink pending = pendingLinks.get(code);

        if (pending == null) {
            long now = System.currentTimeMillis();

            activeLinkSessions.entrySet().removeIf(entry -> now >= entry.getValue());

            boolean hasActiveSession = !activeLinkSessions.isEmpty();

            if (!hasActiveSession) {
                reply.accept(plugin.getNoticeManager().getDiscordLinkNoSession());
            } else {
                reply.accept(plugin.getNoticeManager().getDiscordLinkInvalidCode());
            }
            return;
        }

        UUID uuid;

        synchronized (this) {
            if (pendingLinks.get(code) != pending) {
                return;
            }

            if (System.currentTimeMillis() >= pending.expiresAt()) {
                pendingLinks.remove(code, pending);
                activeLinkSessions.remove(pending.uuid());
                reply.accept(plugin.getNoticeManager().getDiscordLinkExpired());
                return;
            }

            if (!pendingLinks.remove(code, pending)) {
                return;
            }

            uuid = pending.uuid();
            activeLinkSessions.remove(uuid);
        }

        String discordId = Long.toString(discordUserId);

        plugin.getSchedulerManager().runSync(() -> {
            if (getDiscordId(uuid) != null) {
                reply.accept(plugin.getNoticeManager().getDiscordLinkAlreadyLinked());
                return;
            }

            if (isDiscordIdLinked(discordId)) {
                reply.accept(plugin.getNoticeManager().getDiscordAlreadyLinked());
                return;
            }

            plugin.getPlayerDataManager().set(uuid, LINK_PATH, discordId);

            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                String linkedMessage = plugin.getLanguageManager()
                        .getWithPrefix("twofactor.discord.success")
                        .replace("%discord_id%", discordId);

                player.sendMessage(linkedMessage);
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
            }

            reply.accept(plugin.getNoticeManager().getDiscordLinkSuccess());
            plugin.getLogManager().log("Player UUID " + uuid + " linked their Discord account");
        });
    }

    // --- Verification code dispatch ---

    // -------------------------------------------------------------------------
    // Verification code dispatch
    // -------------------------------------------------------------------------
    public void sendVerificationCode(UUID uuid, Consumer<Boolean> callback) {
        DiscordGateway current = gateway;
        if (uuid == null || current == null || !current.isReady()) {
            dispatchBoolean(callback, false);
            return;
        }

        String discordId = getDiscordId(uuid);
        if (discordId == null) {
            dispatchBoolean(callback, false);
            return;
        }

        final long userId;
        try {
            userId = Long.parseLong(discordId);
        } catch (NumberFormatException exception) {
            dispatchBoolean(callback, false);
            return;
        }

        String code = generateVerificationCode();
        PendingCode pending = new PendingCode(code);
        pendingCodes.put(uuid, pending);

        String message = plugin.getNoticeManager().getVerificationDiscordContent(code, codeLifetimeMillis);

        current.sendDirectMessage(userId, message, sent -> {
            if (!sent) {
                boolean removed = pendingCodes.remove(uuid, pending);
                if (removed) {
                    dispatchBoolean(callback, false);
                }
                return;
            }

            synchronized (pending) {
                if (pendingCodes.get(uuid) != pending) {
                    return;
                }

                pending.expiresAt = System.currentTimeMillis() + codeLifetimeMillis;
                pending.sent = true;
            }

            dispatchBoolean(callback, true);
        });
    }

    // --- Verification ---

    public boolean verifyCode(UUID uuid, String inputCode) {
        return consumeCode(uuid, inputCode);
    }

    /** Checks a login code without consuming it. */
    public boolean isCodeValid(UUID uuid, String inputCode) {
        if (uuid == null || inputCode == null || !inputCode.matches("\\d{6}")) {
            return false;
        }

        PendingCode pending = pendingCodes.get(uuid);
        if (pending == null) {
            return false;
        }

        synchronized (pending) {
            if (pendingCodes.get(uuid) != pending || !pending.sent) {
                return false;
            }

            if (System.currentTimeMillis() >= pending.expiresAt) {
                pendingCodes.remove(uuid, pending);
                return false;
            }

            if (!constantTimeEquals(pending.code, inputCode)) {
                return false;
            }
            return true;
        }
    }

    /** Consumes a previously validated login code, rechecking it atomically. */
    public boolean consumeCode(UUID uuid, String inputCode) {
        if (uuid == null || inputCode == null || !inputCode.matches("\\d{6}")) {
            return false;
        }

        PendingCode pending = pendingCodes.get(uuid);
        if (pending == null) {
            return false;
        }

        synchronized (pending) {
            if (pendingCodes.get(uuid) != pending || !pending.sent
                    || System.currentTimeMillis() >= pending.expiresAt
                    || !constantTimeEquals(pending.code, inputCode)) {
                return false;
            }

            return pendingCodes.remove(uuid, pending);
        }
    }

    public void invalidateCode(UUID uuid) {
        if (uuid != null) {
            pendingCodes.remove(uuid);
        }
    }

    public boolean hasPendingCode(UUID uuid) {
        if (uuid == null) {
            return false;
        }

        PendingCode pending = pendingCodes.get(uuid);
        if (pending == null) {
            return false;
        }

        synchronized (pending) {
            if (pendingCodes.get(uuid) != pending) {
                return false;
            }

            if (!pending.sent) {
                return true;
            }

            if (System.currentTimeMillis() >= pending.expiresAt) {
                pendingCodes.remove(uuid, pending);
                return false;
            }

            return true;
        }
    }

    public long getRemainingTime(UUID uuid) {
        if (uuid == null) {
            return 0L;
        }

        PendingCode pending = pendingCodes.get(uuid);
        if (pending == null) {
            return 0L;
        }

        synchronized (pending) {
            if (pendingCodes.get(uuid) != pending || !pending.sent) {
                return 0L;
            }

            long remaining = pending.expiresAt - System.currentTimeMillis();
            if (remaining <= 0L) {
                pendingCodes.remove(uuid, pending);
                return 0L;
            }

            return remaining / 1000L;
        }
    }

    // --- Helpers ---

    private String generateLinkCode() {
        StringBuilder builder = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            builder.append(LINK_ALPHABET.charAt(secureRandom.nextInt(LINK_ALPHABET.length())));
        }
        return builder.substring(0, 3) + "-" + builder.substring(3);
    }

    private String generateVerificationCode() {
        return String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
    }

    private boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void dispatchBoolean(Consumer<Boolean> callback, boolean value) {
        if (callback == null) {
            return;
        }
        plugin.getSchedulerManager().runSync(() -> callback.accept(value));
    }

    private record PendingLink(UUID uuid, long expiresAt) {}

    private static final class PendingCode {
        private final String code;
        private volatile long expiresAt;
        private volatile boolean sent;

        private PendingCode(String code) {
            this.code = code;
        }
    }

    // --- Library-independent gateway contract ---

    private interface DiscordGateway {
        boolean isReady();
        String getBotUserId();
        String getBotUsername();
        void sendDirectMessage(long userId, String content, Consumer<Boolean> resultCallback);
        void close();
    }

    private interface GatewayCallbacks {
        void onDirectLinkCommand(long discordUserId, String code, Consumer<String> reply);
        void onDisconnected();
        void onResumed();
        void onRecreated();
    }

    // --- JDA adapter ---

    private static final class JdaDiscordGateway extends ListenerAdapter implements DiscordGateway {

        private final JDA jda;
        private final GatewayCallbacks callbacks;
        private final java.util.logging.Logger logger;

        private JdaDiscordGateway(String token, GatewayCallbacks callbacks, java.util.logging.Logger logger) {
            this.callbacks = callbacks;
            this.logger = logger;
            try {
                this.jda = JDABuilder.createLight(
                                token,
                                GatewayIntent.DIRECT_MESSAGES,
                                GatewayIntent.MESSAGE_CONTENT
                        )
                        .addEventListeners(this)
                        .build()
                        .awaitReady();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for JDA to become ready.", exception);
            }
        }

        @Override
        public boolean isReady() {
            return jda.getStatus() == JDA.Status.CONNECTED;
        }

        @Override
        public String getBotUserId() {
            return jda.getSelfUser().getId();
        }

        @Override
        public String getBotUsername() {
            return jda.getSelfUser().getName();
        }

        // -------------------------------------------------------------------------
        // Sends a direct message and logs any Discord API failure reason.
        // -------------------------------------------------------------------------
        @Override
        public void sendDirectMessage(long userId, String content, Consumer<Boolean> resultCallback) {
            jda.retrieveUserById(userId)
                    .flatMap(User::openPrivateChannel)
                    .flatMap(channel -> channel.sendMessage(content))
                    .queue(
                            success -> resultCallback.accept(true),
                            error -> {
                                logger.warning(
                                        "[Discord 2FA] Failed to send DM to user " + userId + ": " + error.getMessage()
                                );
                                resultCallback.accept(false);
                            }
                    );
        }

        @Override
        public void close() {
            jda.shutdown();
            try {
                if (!jda.awaitShutdown(5L, TimeUnit.SECONDS)) {
                    jda.shutdownNow();
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                jda.shutdownNow();
            }
        }

        @Override
        public void onMessageReceived(MessageReceivedEvent event) {
            if (event.isFromGuild()) {
                return;
            }

            User author = event.getAuthor();
            if (author.isBot()) {
                return;
            }

            String[] args = event.getMessage().getContentRaw().trim().split("\\s+");
            if (args.length != 2 || !args[0].equalsIgnoreCase("/link")) {
                return;
            }

            callbacks.onDirectLinkCommand(
                    author.getIdLong(),
                    args[1],
                    reply -> event.getChannel().sendMessage(reply).queue()
            );
        }

        @Override
        public void onSessionDisconnect(@NonNull SessionDisconnectEvent event) {
            callbacks.onDisconnected();
        }

        @Override
        public void onSessionResume(@NonNull SessionResumeEvent event) {
            callbacks.onResumed();
        }

        @Override
        public void onSessionRecreate(@NonNull SessionRecreateEvent event) {
            callbacks.onRecreated();
        }
    }
}