package pl.dawcou.astralogin.auth.security.ip;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.security.attempt.AttemptType;
import pl.dawcou.astralogin.data.GlobalDataManager;
import pl.dawcou.astralogin.system.events.AccountDeleteEvent;
import pl.dawcou.astralogin.system.events.AccountMigrationEvent;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class IPBanManager implements Listener {

    private final AstraLogin plugin;
    private final GlobalDataManager globalDataManager;

    private final Map<String, IPAttemptData> ipAttempts = new ConcurrentHashMap<>();

    private final Map<String, Long> ipBans = new ConcurrentHashMap<>();
    private final Map<String, AttemptType> banReasons = new ConcurrentHashMap<>();
    private final Map<String, String> ipBannedUuid = new ConcurrentHashMap<>();

    private final Set<String> ipBypassUuids = ConcurrentHashMap.newKeySet();

    public IPBanManager(AstraLogin plugin, GlobalDataManager globalDataManager) {
        this.plugin = plugin;
        this.globalDataManager = globalDataManager;
        loadBans();
    }

    @EventHandler
    public void onAccountDelete(AccountDeleteEvent event) {
        String uuid = event.getUuid().toString();

        ipBypassUuids.remove(uuid);
        ipBannedUuid.entrySet().removeIf(entry -> entry.getValue().equals(uuid));

        saveBans();
    }

    @EventHandler
    public void onAccountMigration(AccountMigrationEvent event) {
        String oldUUID = event.getOldUUID().toString();
        String newUUID = event.getNewUUID().toString();

        if (ipBypassUuids.remove(oldUUID)) {
            ipBypassUuids.add(newUUID);
        }

        ipBannedUuid.replaceAll((ip, uuid) ->
                uuid.equals(oldUUID) ? newUUID : uuid
        );

        saveBans();
    }

    private static class IPAttemptData {
        private int attempts;
        private final long windowStart;

        public IPAttemptData(int attempts, long windowStart) {
            this.attempts = attempts;
            this.windowStart = windowStart;
        }
    }

    public boolean isIPBanned(String ip) {
        if (!ipBans.containsKey(ip)) return false;
        if (System.currentTimeMillis() > ipBans.get(ip)) {
            unbanIP(ip);
            return false;
        }
        return true;
    }

    public AttemptType getBanReason(String ip) {
        return banReasons.getOrDefault(ip, AttemptType.UNKNOWN);
    }

    public void banIPWithMillis(String ip, long durationMillis, AttemptType reason, String uuid) {
        ipBans.put(ip, System.currentTimeMillis() + durationMillis);
        banReasons.put(ip, reason);
        if (uuid != null) {
            ipBannedUuid.put(ip, uuid);
        }
        saveBans();
    }

    public void unbanIP(String ip) {
        ipAttempts.remove(ip);
        ipBans.remove(ip);
        banReasons.remove(ip);
        ipBannedUuid.remove(ip);
        saveBans();
    }

    public void addIPAttempt(String ip, String uuid) {
        String path = "security.anti-spam.";

        if (!plugin.getConfig().getBoolean(path + "enabled", true)) {
            return;
        }

        int max = plugin.getConfig().getInt(path + "max-attempts", 5);
        int withinSeconds = plugin.getConfig().getInt(path + "within-seconds", 60);
        String timeStr = plugin.getConfig().getString(path + "tempban-time", "30 minutes");

        if (max <= 0 || withinSeconds <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
        long windowMillis = withinSeconds * 1000L;

        IPAttemptData data = ipAttempts.compute(ip, (key, current) -> {
            if (current == null || now - current.windowStart >= windowMillis) {
                return new IPAttemptData(1, now);
            }

            current.attempts++;
            return current;
        });

        if (data.attempts >= max) {
            long banMillis = TimeUtils.parseTime(timeStr, 600000L);

            banIPWithMillis(ip, banMillis, AttemptType.SPAM, uuid);
            ipAttempts.remove(ip);

            plugin.getIpTrustManager().changeTrustScore(
                    ip,
                    plugin.getIpTrustManager().getIpSpamPoints()
            );
        }
    }

    public long getIPBanTimeLeft(String ip) {
        if (!ipBans.containsKey(ip)) return 0;
        long timeLeft = (ipBans.get(ip) - System.currentTimeMillis()) / 1000;
        return Math.max(0, timeLeft);
    }

    public void resetIPAttempts(String ip) {
        ipAttempts.remove(ip);
    }

    public boolean hasBypass(String uuid) {
        return ipBypassUuids.contains(uuid);
    }

    public void setBypass(String uuid, boolean status) {
        if (status) {
            ipBypassUuids.add(uuid);
        } else {
            ipBypassUuids.remove(uuid);
        }
        saveBans();
    }

    public void saveBans() {
        JsonObject bansJson = new JsonObject();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, Long> entry : ipBans.entrySet()) {
            String ip = entry.getKey();
            long expireTime = entry.getValue();

            if (expireTime > now) {
                JsonObject banData = new JsonObject();
                banData.addProperty("expire", expireTime);
                AttemptType reason = banReasons.getOrDefault(ip, AttemptType.UNKNOWN);
                banData.addProperty("reason", reason.name());
                banData.addProperty("uuid", ipBannedUuid.getOrDefault(ip, "UNKNOWN"));

                bansJson.add(ip, banData);
            }
        }

        JsonArray bypassesArray = new JsonArray();
        for (String uuid : ipBypassUuids) {
            bypassesArray.add(uuid);
        }

        // Zapisujemy cały obiekt banów i tablicę bypassów przez setExplicit
        globalDataManager.setExplicit(bansJson, "ip_bans");
        globalDataManager.setExplicit(bypassesArray, "ip_bypasses");
    }

    public void loadBans() {
        ipBans.clear();
        banReasons.clear();
        ipBannedUuid.clear();
        ipBypassUuids.clear();

        JsonElement bansElement = globalDataManager.getElementExplicit("ip_bans");
        if (bansElement != null && bansElement.isJsonObject()) {
            JsonObject bansJson = bansElement.getAsJsonObject();
            long now = System.currentTimeMillis();

            for (Map.Entry<String, JsonElement> entry : bansJson.entrySet()) {
                if (entry.getValue().isJsonObject()) {
                    JsonObject banData = entry.getValue().getAsJsonObject();
                    String ip = entry.getKey(); // Klucz to bezpośrednio IP
                    long expire = banData.has("expire") ? banData.get("expire").getAsLong() : 0;
                    AttemptType reason = AttemptType.UNKNOWN;
                    if (banData.has("reason")) {
                        try {
                            reason = AttemptType.valueOf(banData.get("reason").getAsString());
                        } catch (IllegalArgumentException ignored) {}
                    }
                    String uuid = banData.has("uuid") ? banData.get("uuid").getAsString() : "UNKNOWN";

                    if (ip != null && expire > now) {
                        ipBans.put(ip, expire);
                        banReasons.put(ip, reason);
                        ipBannedUuid.put(ip, uuid);
                    }
                }
            }
        }

        // Pobieramy bezpośrednio JsonElement, sprawdzamy czy to JsonArray
        JsonElement bypassesElement = globalDataManager.getElementExplicit("ip_bypasses");
        if (bypassesElement != null && bypassesElement.isJsonArray()) {
            for (JsonElement element : bypassesElement.getAsJsonArray()) {
                ipBypassUuids.add(element.getAsString());
            }
        }
    }
}
