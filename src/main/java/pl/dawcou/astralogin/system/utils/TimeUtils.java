package pl.dawcou.astralogin.system.utils;

public class TimeUtils {

    public static long parseTime(String input, long defaultValue) {
        if (input == null || input.isBlank()) return defaultValue;

        try {
            String[] parts = input.toLowerCase().trim().split("\\s+");
            long value = Long.parseLong(parts[0]);

            if (parts.length < 2) return value * 60000L; // Domyślnie minuty

            String unit = parts[1];

            // Obsługa różnych końcówek (np. "seconds" i "second")
            if (unit.startsWith("sec")) return value * 1000L;
            if (unit.startsWith("min")) return value * 60000L;
            if (unit.startsWith("hour")) return value * 3600000L;
            if (unit.startsWith("day")) return value * 86400000L;

            return value * 60000L; // Domyślny fallback
        } catch (Exception e) {
            return defaultValue;
        }
    }

    public static String formatTime(long totalSeconds) {
        if (totalSeconds <= 0) {
            return "0s";
        }

        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        StringBuilder sb = new StringBuilder();
        if (hours > 0) {
            sb.append(hours).append("h ");
        }
        if (minutes > 0) {
            sb.append(minutes).append("m ");
        }
        if (seconds > 0) {
            sb.append(seconds).append("s");
        }

        return sb.toString().trim();
    }
}