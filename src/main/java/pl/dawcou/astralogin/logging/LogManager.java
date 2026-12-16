package pl.dawcou.astralogin.logging;

import org.bukkit.configuration.file.FileConfiguration;
import pl.dawcou.astralogin.AstraLogin;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;

public class LogManager {

    private final AstraLogin plugin;
    private final File logsFolder;
    private final Object writeLock = new Object();

    // Formaty czasu do nazwy pliku i do linijki logu
    private final DateTimeFormatter fileDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private final DateTimeFormatter logTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");

    public LogManager(AstraLogin plugin) {
        this.plugin = plugin;

        // Tworzymy folder 'logs' wewnątrz głównego folderu pluginu
        logsFolder = new File(plugin.getDataFolder(), "logs");
        if (!logsFolder.exists() && !logsFolder.mkdirs()) {
            plugin.getLogger().warning(
                    "Could not create security log directory: " + logsFolder.getAbsolutePath()
            );
        }
    }

    public void log(String message) {
        FileConfiguration config = plugin.getConfig();
        int limit = config.getInt("settings.logs.limit", 30);

        // Pobieramy aktualny czas od razu na głównym wątku, żeby mieć idealną dokładność zdarzenia
        LocalDateTime now = LocalDateTime.now();
        String fileName = now.format(fileDateFormatter) + ".log";
        String timePrefix = "[" + now.format(logTimeFormatter) + "] ";
        String fullLogLine = timePrefix + message;

        // Odpalamy asynchroniczny scheduler, który zapisze to na dysku w tle
        plugin.getSchedulerManager().runAsync(() -> {
            synchronized (writeLock) {
                try {
                    File logFile = new File(logsFolder, fileName);

                    try (BufferedWriter writer = Files.newBufferedWriter(
                            logFile.toPath(),
                            StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE,
                            StandardOpenOption.APPEND
                    )) {
                        writer.write(fullLogLine);
                        writer.newLine();
                    }

                } catch (IOException e) {
                    // Najpierw mięso potem kości
                    plugin.getNoticeManager().sendLogSaveError(fileName);
                    plugin.getLogger().log(
                            java.util.logging.Level.SEVERE,
                            "Could not save security log file '" + fileName + "'.",
                            e
                    );
                }

                // Pobieranie limitu z configu i czyszczenie starych logów
                int finalLimit = Math.max(5, Math.min(60, limit));
                deleteOldLogs(logsFolder, finalLimit);
            }
        });
    }

    private void deleteOldLogs(File logDirectory, int limit) {
        File[] files = logDirectory.listFiles((dir, name) -> name.endsWith(".log"));

        if (files == null || files.length <= limit) {
            return;
        }

        // Sortowanie plików od najstarszego do najnowszego
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));

        int filesToDelete = files.length - limit;
        for (int i = 0; i < filesToDelete; i++) {
            try {
                Files.deleteIfExists(files[i].toPath());
            } catch (IOException e) {
                plugin.getLogger().warning(
                        "Could not delete old security log '" + files[i].getName() + "': " + e.getMessage()
                );
            }
        }
    }
}