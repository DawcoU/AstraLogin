package pl.dawcou.astralogin.commands.pin;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.password.pin.PINManager;
import pl.dawcou.astralogin.system.SoundManager;
import pl.dawcou.astralogin.system.utils.TimeUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class PINCommand implements CommandExecutor, TabCompleter {

    private final AstraLogin plugin;
    private final PINManager pinManager;

    public PINCommand(AstraLogin plugin, PINManager pinManager) {
        this.plugin = plugin;
        this.pinManager = pinManager;
    }

    @Override
    public boolean onCommand(@NonNull CommandSender sender, @NonNull Command command, @NonNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLanguageManager().getMessage("general.only-players"));
            return true;
        }

        if (args.length < 1 || !args[0].equalsIgnoreCase("setup")) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.usage"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        UUID playerUUID = player.getUniqueId();

        if (pinManager.hasPIN(playerUUID)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.already-set"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        String method = plugin.getConfig().getString("security.pin.method", "RANDOM");
        int length = plugin.getConfig().getInt("security.pin.length", 6);
        length = Math.max(4, Math.min(9, length));

        if ("RANDOM".equalsIgnoreCase(method)) {
            if (args.length != 1) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.usage"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return true;
            }

            String generatedPIN = pinManager.generatePIN(length);
            hashAndSavePIN(player, playerUUID, generatedPIN, true);
            return true;
        }

        if ("TYPING".equalsIgnoreCase(method)) {
            if (args.length != 2) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.set-usage"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                return true;
            }

            String pin = args[1];

            if (!pin.matches("\\d+")) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.contains-letters"));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.INVALID_PASSWORD_FORMAT);
                return true;
            }

            if (pin.length() != length) {
                player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.invalid-length")
                        .replace("%length%", String.valueOf(length)));
                plugin.getSoundManager().playSound(player, SoundManager.SoundType.INVALID_PASSWORD_FORMAT);
                return true;
            }

            hashAndSavePIN(player, playerUUID, pin, false);
            return true;
        }

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.usage"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
        return true;
    }

    private void hashAndSavePIN(Player player, UUID playerUUID, String pin, boolean showPIN) {
        plugin.getSchedulerManager().runAsync(() -> {
            var result = plugin.getPasswordManager()
                    .getPasswordHasher()
                    .hashPassword(playerUUID, pin);

            plugin.getSchedulerManager().runForEntity(player, () -> {
                if (!player.isOnline()) {
                    return;
                }

                switch (result.status()) {
                    case SUCCESS -> {
                        pinManager.savePIN(playerUUID, result.hash());

                        if (showPIN) {
                            player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.set-success")
                                    .replace("%pin%", pin));
                        } else {
                            player.sendMessage(plugin.getLanguageManager().getWithPrefix("pin.typed-success"));
                        }

                        plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);
                        plugin.getLogManager().log("Player " + player.getName() + " has registered their PIN code");
                    }

                    case RATE_LIMITED_SERVER -> {
                        player.sendMessage(plugin.getLanguageManager().getWithPrefix("login.server-busy"));
                        plugin.getSoundManager().playSound(player, SoundManager.SoundType.RATE_LIMITED);
                    }

                    case RATE_LIMITED_PLAYER -> {
                        player.sendMessage(plugin.getLanguageManager().getWithPrefix("login.rate-limit")
                                .replace("%time%", TimeUtils.formatTime(result.remainingSeconds())));
                        plugin.getSoundManager().playSound(player, SoundManager.SoundType.RATE_LIMITED);
                    }

                    case ERROR, INVALID_PASSWORD -> {
                        player.sendMessage(plugin.getLanguageManager().getWithPrefix("password.error"));
                        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
                    }
                }
            });
        });
    }

    @Override
    public List<String> onTabComplete(@NonNull CommandSender sender, Command command, @NonNull String alias, String[] args) {
        List<String> hints = new ArrayList<>();

        if (command.getName().equalsIgnoreCase("pin") && args.length == 1) {
            hints.add("setup");
        }

        if (args.length == 0) {
            return hints;
        }

        String lastArg = args[args.length - 1].toLowerCase();

        return hints.stream()
                .filter(s -> s.toLowerCase().startsWith(lastArg))
                .collect(Collectors.toList());
    }
}