package pl.dawcou.astralogin.commands.discord;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;

import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorManager;
import pl.dawcou.astralogin.auth.security.twofactor.TwoFactorMethod;
import pl.dawcou.astralogin.system.SoundManager;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class DiscordCommand implements CommandExecutor, TabCompleter {

    private final AstraLogin plugin;
    private final TwoFactorManager twoFactorManager;

    public DiscordCommand(AstraLogin plugin, TwoFactorManager twoFactorManager) {
        this.plugin = plugin;
        this.twoFactorManager = twoFactorManager;
    }

    // --------------------------------------------------
    // Command routing
    // --------------------------------------------------

    @Override
    public boolean onCommand(@NonNull CommandSender sender, @NonNull Command command, @NonNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLanguageManager().getMessage("general.only-players"));
            return true;
        }

        if (args.length != 1) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.usage"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        String action = args[0];

        if (action.equalsIgnoreCase("link")) {
            return linkAccount(player);
        }

        if (action.equalsIgnoreCase("unlink")) {
            return unlinkAccount(player);
        }

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.usage"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
        return true;
    }

    // --------------------------------------------------
    // Discord account linking
    // --------------------------------------------------

    private boolean linkAccount(Player player) {
        var discordManager = twoFactorManager.getDiscordManager();
        var uuid = player.getUniqueId();

        if (!discordManager.isConnected()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.bot-offline"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        if (discordManager.hasDiscordAccount(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.already-linked"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        if (discordManager.isLinkOnCooldown(uuid)) {
            long remainingSeconds = discordManager.getLinkCooldownRemainingSeconds(uuid);
            String formattedTime = pl.dawcou.astralogin.system.utils.TimeUtils.formatTime(remainingSeconds);
            player.sendMessage(
                    plugin.getLanguageManager()
                            .getWithPrefix("discord.link.cooldown")
                            .replace("%time%", formattedTime)
            );
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        String profileUrl = discordManager.getBotProfileUrl();

        if (profileUrl == null || profileUrl.isBlank()) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.bot-offline"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        String code = discordManager.startLink(uuid);

        if (code == null) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.link.setup-failed"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        String startedMessage = plugin.getLanguageManager()
                .getWithPrefix("discord.link.started")
                .replace("%code%", code);

        player.sendMessage(startedMessage);

        String fullLinkCommand = "/link " + code;

        for (String line : plugin.getLanguageManager().getMessageList("discord.link.instructions")) {
            String formattedLine = line.replace("%code%", code);

            if (line.contains("/link")) {
                String commandHover = plugin.getLanguageManager()
                        .getMessage("discord.link.command.hover")
                        .replace("%command%", fullLinkCommand);

                Component interactiveLine = LegacyComponentSerializer.legacyAmpersand()
                        .deserialize(formattedLine)
                        .clickEvent(ClickEvent.copyToClipboard(fullLinkCommand))
                        .hoverEvent(
                                LegacyComponentSerializer.legacyAmpersand()
                                        .deserialize(commandHover)
                        );

                plugin.getAdventure().player(player).sendMessage(interactiveLine);
            } else {
                player.sendMessage(formattedLine);
            }
        }

        String buttonText = plugin.getLanguageManager().getMessage("discord.link.command.profile.text");
        String profileHover = plugin.getLanguageManager().getMessage("discord.link.command.profile.hover");

        Component profileButton = LegacyComponentSerializer.legacySection()
                .deserialize(buttonText)
                .clickEvent(ClickEvent.openUrl(profileUrl))
                .hoverEvent(
                        LegacyComponentSerializer.legacySection()
                                .deserialize(profileHover)
                );

        plugin.getAdventure().player(player).sendMessage(profileButton);

        plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);

        plugin.getLogManager().log(
                "Player " + player.getName() + " started Discord account linking"
        );

        return true;
    }

    // --------------------------------------------------
    // Discord account unlinking
    // --------------------------------------------------

    private boolean unlinkAccount(Player player) {
        var discordManager = twoFactorManager.getDiscordManager();
        var uuid = player.getUniqueId();

        if (!discordManager.hasDiscordAccount(uuid)) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.not-linked"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        if (twoFactorManager.has2FA(uuid) && twoFactorManager.getMethod(uuid) == TwoFactorMethod.DISCORD) {
            player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.2fa-enabled"));
            plugin.getSoundManager().playSound(player, SoundManager.SoundType.FAIL);
            return true;
        }

        discordManager.unlink(uuid);

        player.sendMessage(plugin.getLanguageManager().getWithPrefix("discord.unlink.success"));
        plugin.getSoundManager().playSound(player, SoundManager.SoundType.SUCCESS);

        plugin.getLogManager().log(
                "Player " + player.getName() + " unlinked their Discord account"
        );

        return true;
    }

    // --------------------------------------------------
    // Tab completion
    // --------------------------------------------------

    @Override
    public List<String> onTabComplete(@NonNull CommandSender sender, Command command, @NonNull String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("discord") && !command.getName().equalsIgnoreCase("dc")) {
            return null;
        }

        if (args.length == 1) {
            String input = args[0].toLowerCase();

            return Stream.of("link", "unlink")
                    .filter(value -> value.startsWith(input))
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }
}