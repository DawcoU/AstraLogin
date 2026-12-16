package pl.dawcou.astralogin.auth.password;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.mindrot.jbcrypt.BCrypt;
import pl.dawcou.astralogin.AstraLogin;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PasswordHasher {

    private final AstraLogin plugin;
    private final boolean argon2Available;
    private final SecureRandom secureRandom = new SecureRandom();

    // Globalny czas ostatniego przeliczenia hasła na serwerze (w ms)
    private final Object hashingLock = new Object();
    private int activeHashings;
    private final Map<UUID, Long> playerCooldowns = new ConcurrentHashMap<>();

    //--------------------------------------------------
    // Checks Argon2 availability even when package is relocated
    //--------------------------------------------------
    private boolean checkArgon2Available() {
        try {
            Class.forName(Argon2BytesGenerator.class.getName());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public PasswordHasher(AstraLogin plugin) {
        this.plugin = plugin;
        this.argon2Available = checkArgon2Available();
        if (!this.argon2Available) {
            plugin.getLogger().warning("Argon2 classes not found! Falling back to BCrypt.");
        }
    }

    public enum HashAlgorithm {
        ARGON2ID,
        BCRYPT
    }

    /*-----------------------------------------------------------------------------------
     * Statusy weryfikacji uwzględniające limiter prędkości.
     -----------------------------------------------------------------------------------*/
    public enum HashStatus {
        SUCCESS,
        INVALID_PASSWORD,
        RATE_LIMITED_PLAYER,   // Gracz zbyt szybko próbuje ponownego logowania
        RATE_LIMITED_SERVER,   // Serwer przetwarza maksymalną liczbę haseł w locie (max-concurrent-hashings)
        ERROR
    }

    public record HashingResult(HashStatus status, String hash, long remainingSeconds) {
        public HashingResult(HashStatus status, String hash) {
            this(status, hash, 0L);
        }

        public boolean isSuccess() {
            return status == HashStatus.SUCCESS && hash != null;
        }
    }

    public record VerificationResult(HashStatus status, boolean rehashNeeded, String newHash, long remainingSeconds) {
        // Konstruktor pomocniczy dla zwykłych statusów (bez czasu)
        public VerificationResult(HashStatus status, boolean success, String newHash) {
            this(status, success, newHash, 0L);
        }

        public boolean isSuccess() {
            return status == HashStatus.SUCCESS;
        }
    }

    private record HashSlotResult(HashStatus status, long remainingSeconds) {}

    /**
     * Atomowo sprawdza cooldown gracza i limit równoległych operacji.
     */
    private HashSlotResult acquireHashingSlot(UUID playerUuid) {
        synchronized (hashingLock) {
            long rawCooldownMs = plugin.getConfig().getLong(
                    "security.hashing.rate-limit.player-cooldown-ms", 2000L
            );

            long safeCooldownMs = Math.max(100L, Math.min(60000L, rawCooldownMs));
            long now = System.nanoTime() / 1_000_000L;

            if (playerUuid != null) {
                Long lastTry = playerCooldowns.get(playerUuid);

                if (lastTry != null) {
                    long elapsed = Math.max(0L, now - lastTry);

                    if (elapsed < safeCooldownMs) {
                        long remainingMs = safeCooldownMs - elapsed;
                        long remainingSeconds = (long) Math.ceil(remainingMs / 1000.0);

                        return new HashSlotResult(
                                HashStatus.RATE_LIMITED_PLAYER,
                                remainingSeconds
                        );
                    }
                }
            }

            int rawMaxConcurrent = plugin.getConfig().getInt(
                    "security.hashing.rate-limit.max-concurrent-hashings", 2
            );

            int safeMaxConcurrent = Math.max(
                    1,
                    Math.min(Runtime.getRuntime().availableProcessors(), rawMaxConcurrent)
            );

            if (activeHashings >= safeMaxConcurrent) {
                return new HashSlotResult(HashStatus.RATE_LIMITED_SERVER, 0L);
            }

            activeHashings++;

            if (playerUuid != null) {
                playerCooldowns.put(playerUuid, now);
            }

            return new HashSlotResult(HashStatus.SUCCESS, 0L);
        }
    }

    private void releaseHashingSlot() {
        synchronized (hashingLock) {
            if (activeHashings > 0) {
                activeHashings--;
            }
        }
    }

    // Główna z UUID gracza (do komend /register, /zmienhaslo)
    // --- GENEROWANIE HASHA ---
    public HashingResult hashPassword(String password) {
        return hashPassword(null, password);
    }

    public HashingResult hashPassword(UUID playerUuid, String password) {
        if (password == null || password.isEmpty()) {
            return new HashingResult(HashStatus.INVALID_PASSWORD, null);
        }

        HashSlotResult slot = acquireHashingSlot(playerUuid);

        if (slot.status() != HashStatus.SUCCESS) {
            return new HashingResult(
                    slot.status(),
                    null,
                    slot.remainingSeconds()
            );
        }

        try {
            String generatedHash = generateHashByConfig(password);

            if (generatedHash == null) {
                return new HashingResult(HashStatus.ERROR, null);
            }

            return new HashingResult(HashStatus.SUCCESS, generatedHash);
        } catch (Throwable t) {
            plugin.getLogger().severe("Error while hashing password: " + t.getMessage());
            return new HashingResult(HashStatus.ERROR, null);
        } finally {
            releaseHashingSlot();
        }
    }

    private String generateHashByConfig(String password) {
        String algorithmStr = plugin.getConfig().getString("security.hashing.algorithm", "ARGON2ID");
        HashAlgorithm algorithm;

        try {
            algorithm = HashAlgorithm.valueOf(algorithmStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            algorithm = HashAlgorithm.ARGON2ID;
        }

        if (algorithm == HashAlgorithm.ARGON2ID && !argon2Available) {
            algorithm = HashAlgorithm.BCRYPT;
        }

        return (algorithm == HashAlgorithm.BCRYPT)
                ? hashBCrypt(password)
                : hashArgon2(password);
    }

    private int getBCryptCost() {
        int cost = plugin.getConfig().getInt("security.hashing.bcrypt.cost", 12);
        return Math.max(10, Math.min(16, cost));
    }

    private int getArgon2Iterations() {
        int iterations = plugin.getConfig().getInt("security.hashing.argon2.iterations", 3);
        return Math.max(1, Math.min(10, iterations));
    }

    private int getArgon2MemoryKb() {
        int memoryKb = plugin.getConfig().getInt("security.hashing.argon2.memory-kb", 32768);
        return Math.max(4096, Math.min(131072, memoryKb));
    }

    private int getArgon2Parallelism() {
        int parallelism = plugin.getConfig().getInt("security.hashing.argon2.parallelism", 1);
        return Math.max(1, Math.min(4, parallelism));
    }

    private String hashBCrypt(String password) {
        int cost = getBCryptCost();

        try {
            return BCrypt.hashpw(password, BCrypt.gensalt(cost));
        } catch (Exception e) {
            plugin.getLogger().severe("Error while hashing password with BCrypt: " + e.getMessage());
            return null;
        }
    }

    private String hashArgon2(String password) {
        if (!argon2Available) {
            return hashBCrypt(password);
        }

        int iterations = getArgon2Iterations();
        int memoryKb = getArgon2MemoryKb();
        int parallelism = getArgon2Parallelism();

        char[] passArray = password.toCharArray();
        try {
            byte[] salt = new byte[16];
            secureRandom.nextBytes(salt);

            byte[] hash = generateArgon2idBytes(passArray, salt, iterations, memoryKb, parallelism, 32);

            Base64.Encoder encoder = Base64.getEncoder().withoutPadding();
            return String.format("$argon2id$v=19$m=%d,t=%d,p=%d$%s$%s",
                    memoryKb, iterations, parallelism,
                    encoder.encodeToString(salt),
                    encoder.encodeToString(hash));
        } catch (Throwable t) {
            plugin.getLogger().severe("Error while hashing password with Argon2: " + t.getMessage());
            return null;
        } finally {
            wipeArray(passArray);
        }
    }

    // --- WERYFIKACJA ORAZ MIGRACJA ---
    public VerificationResult verifyPassword(String rawPassword, String storedHash) {
        return verifyPassword(null, rawPassword, storedHash);
    }

    public VerificationResult verifyPassword(UUID playerUuid, String rawPassword, String storedHash) {
        if (storedHash == null || rawPassword == null || rawPassword.isEmpty() || storedHash.isEmpty()) {
            return new VerificationResult(HashStatus.INVALID_PASSWORD, false, null);
        }

        HashSlotResult slot = acquireHashingSlot(playerUuid);

        if (slot.status() != HashStatus.SUCCESS) {
            return new VerificationResult(
                    slot.status(),
                    false,
                    null,
                    slot.remainingSeconds()
            );
        }

        try {
            boolean matches = false;
            boolean isArgonHash = storedHash.startsWith("$argon2id$");
            boolean isBCryptHash = storedHash.startsWith("$2a$") || storedHash.startsWith("$2b$") || storedHash.startsWith("$2y$");

            char[] passArray = rawPassword.toCharArray();

            try {
                if (isArgonHash) {
                    if (argon2Available) {
                        matches = verifyArgon2(passArray, storedHash);
                    } else {
                        plugin.getLogger().warning("Cannot verify Argon2 password because native library is not available!");
                        return new VerificationResult(HashStatus.ERROR, false, null);
                    }
                } else if (isBCryptHash) {
                    matches = BCrypt.checkpw(rawPassword, storedHash);
                }
            } finally {
                wipeArray(passArray);
            }

            if (!matches) {
                return new VerificationResult(HashStatus.INVALID_PASSWORD, false, null);
            }

            String preferredAlgo = plugin.getConfig().getString("security.hashing.algorithm", "ARGON2ID").toUpperCase();
            if (preferredAlgo.equals("ARGON2ID") && !argon2Available) {
                preferredAlgo = "BCRYPT";
            }

            boolean needsRehash = false;

            if (preferredAlgo.equals("ARGON2ID")) {
                if (!isArgonHash) {
                    needsRehash = true;
                } else {
                    needsRehash = needsArgon2Rehash(storedHash);
                }
            } else if (preferredAlgo.equals("BCRYPT")) {
                if (!isBCryptHash) {
                    needsRehash = true;
                } else {
                    needsRehash = needsBCryptRehash(storedHash);
                }
            }

            String newHash = null;
            if (needsRehash) {
                newHash = generateHashByConfig(rawPassword);
            }

            return new VerificationResult(HashStatus.SUCCESS, needsRehash, newHash);

        } catch (Throwable t) {
            plugin.getLogger().severe("Error while verifying password: " + t.getMessage());
            return new VerificationResult(HashStatus.ERROR, false, null);
        } finally {
            releaseHashingSlot();
        }
    }

    // --- METODY POMOCNICZE BOUNCYCASTLE ARGON2 ---
    private byte[] generateArgon2idBytes(char[] password, byte[] salt, int iterations, int memoryKb, int parallelism, int outputLength) {
        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(iterations)
                .withMemoryAsKB(memoryKb)
                .withParallelism(parallelism)
                .withSalt(salt)
                .build();

        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(params);

        byte[] result = new byte[outputLength];
        generator.generateBytes(password, result, 0, result.length);
        return result;
    }

    private boolean verifyArgon2(char[] password, String storedHash) {
        String[] parts = storedHash.split("\\$", -1);
        if (parts.length != 6 || !"argon2id".equals(parts[1]) || !"v=19".equals(parts[2])) {
            return false;
        }

        // Standard PHC format: $argon2id$v=19$m=32768,t=3,p=1$salt$hash
        int memoryKb = 32768;
        int iterations = 3;
        int parallelism = 1;

        String[] params = parts[3].split(",");
        for (String param : params) {
            String[] kv = param.split("=");
            if (kv.length == 2) {
                switch (kv[0]) {
                    case "m" -> memoryKb = Integer.parseInt(kv[1]);
                    case "t" -> iterations = Integer.parseInt(kv[1]);
                    case "p" -> parallelism = Integer.parseInt(kv[1]);
                }
            }
        }


        if (memoryKb < 4096 || memoryKb > 131072
                || iterations < 1 || iterations > 10
                || parallelism < 1 || parallelism > 4) {
            plugin.getLogger().warning("Rejected Argon2 hash with invalid parameters.");
            return false;
        }

        Base64.Decoder decoder = Base64.getDecoder();
        byte[] salt = decoder.decode(parts[4]);
        byte[] expectedHash = decoder.decode(parts[5]);

        if (salt.length < 8 || salt.length > 64
                || expectedHash.length < 16 || expectedHash.length > 64) {
            return false;
        }

        byte[] actualHash = generateArgon2idBytes(password, salt, iterations, memoryKb, parallelism, expectedHash.length);

        if (actualHash.length != expectedHash.length) {
            return false;
        }

        return java.security.MessageDigest.isEqual(actualHash, expectedHash);
    }

    private boolean needsArgon2Rehash(String storedHash) {
        try {
            String[] parts = storedHash.split("\\$", -1);

            if (parts.length != 6 || !"argon2id".equals(parts[1]) || !"v=19".equals(parts[2])) {
                return true;
            }

            int memoryKb = -1;
            int iterations = -1;
            int parallelism = -1;

            String[] params = parts[3].split(",");
            for (String param : params) {
                String[] kv = param.split("=", -1);

                if (kv.length != 2) {
                    return true;
                }

                switch (kv[0]) {
                    case "m" -> memoryKb = Integer.parseInt(kv[1]);
                    case "t" -> iterations = Integer.parseInt(kv[1]);
                    case "p" -> parallelism = Integer.parseInt(kv[1]);
                }
            }

            return memoryKb != getArgon2MemoryKb()
                    || iterations != getArgon2Iterations()
                    || parallelism != getArgon2Parallelism();

        } catch (RuntimeException e) {
            return true;
        }
    }

    private boolean needsBCryptRehash(String storedHash) {
        try {
            String[] parts = storedHash.split("\\$", -1);

            if (parts.length != 4) {
                return true;
            }

            int storedCost = Integer.parseInt(parts[2]);

            return storedCost != getBCryptCost();

        } catch (RuntimeException e) {
            return true;
        }
    }

    private void wipeArray(char[] array) {
        if (array != null) {
            Arrays.fill(array, '\0');
        }
    }

    public void cleanupPlayer(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }

        synchronized (hashingLock) {
            playerCooldowns.remove(playerUuid);
        }
    }
}