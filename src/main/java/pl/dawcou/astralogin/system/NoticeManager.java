package pl.dawcou.astralogin.system;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.system.utils.BuildInfo;
import pl.dawcou.astralogin.system.utils.TimeUtils;

public class NoticeManager {

    private final AstraLogin plugin;

    public NoticeManager(AstraLogin plugin) {
        this.plugin = plugin;
    }

    // --- POMOCNICZE METODY DO PREFIXU I JĘZYKA ---

    private String getLang() {
        return plugin.getLanguageManager().getLang();
    }

    private String getPrefix(CommandSender sender) {
        String rawPrefix = (sender instanceof ConsoleCommandSender) ? AstraLogin.PREFIX2 : AstraLogin.PREFIX;
        return plugin.getLanguageManager().parseToLegacy(rawPrefix);
    }

    private String getConsolePrefix() {
        return getPrefix(Bukkit.getConsoleSender());
    }

    // --- METODY POWIADOMIEŃ KOMEND I POMOCY ---

    public void sendHelp(CommandSender sender) {
        String p = getPrefix(sender) + " ";
        String lang = getLang().toLowerCase();

        String helpTitle;
        String versionLabel;
        String authorLabel;
        String playerCmds;

        // Zmienne dla komend i parametrów gracza
        String regCmd, regSyntax;
        String loginCmd, loginSyntax;
        String logoutCmd;
        String changePassCmd, changePassSyntax;
        String pinCmd, pinSyntax;
        String forgotCmd, forgotSyntax;
        String tfaCmd, tfaSyntax;
        String mailCmd, mailSyntax;
        String discordCmd, discordSyntax;

        // Zmienne dla komend i parametrów admina
        String adminCmds;
        String accountCmd, accountSyntax;
        String listCmd;
        String resetPassCmd, resetPassSyntax;
        String resetIpCmd, resetIpSyntax;
        String resetPinCmd, resetPinSyntax;
        String resetEmailCmd, resetEmailSyntax;
        String resetAccountCmd, resetAccountSyntax;
        String moveCmd, moveSyntax;
        String spawnCmd, spawnSyntax;
        String ipManagerCmd, ipManagerSyntax;
        String ipTrustCmd, ipTrustSyntax;
        String reloadCmd, reloadSyntax;
        String updateCmd, updateSyntax;
        String reset2faCmd, reset2faSyntax;
        String ipListCmd;
        String unlinkDiscordCmd, unlinkDiscordSyntax;

        String[] messages = switch (lang) {
            case "pl" -> new String[]{
                    "AstraLogin System Pomocy",
                    "Wersja:",
                    "Autor:",
                    "Komendy Gracza:",
                    "/register",
                    "<pass> <repeat>",
                    "/login",
                    "<pass>",
                    "/logout",
                    "/changepass",
                    "<old> <new> <repeat>",
                    "/pin",
                    "<set> <PIN/Auto>",
                    "/forgotpass",
                    "<PIN>",
                    "/2fa",
                    "setup <totp/mail> | unsetup | code",
                    "/mail",
                    "<set <mail>/del>",
                    "/discord",
                    "<link>/unlink>",
                    "Komendy Administracji:",
                    "/account",
                    "<player>",
                    "/accountslist",
                    "/resetpassword",
                    "<player>",
                    "/resetip",
                    "<player>",
                    "/resetpin",
                    "<player>",
                    "/zresetujmail",
                    "<gracz>",
                    "/resetaccount",
                    "<player>",
                    "/moveaccount",
                    "<old> <new>",
                    "/loginspawn",
                    "<setspawn/delspawn> <type>",
                    "/ipmanager",
                    "<info/unban/bypass/unbypass> <player>",
                    "/iptrust",
                    "<info/set/reset> <IP> <score>",
                    "/astralogin",
                    "reload",
                    "/astralogin",
                    "update",
                    "/reset2fa",
                    "<gracz>",
                    "/iplist",
                    "/odlaczdiscord",
                    "<gracz>"
            };
            case "de" -> new String[]{
                    "AstraLogin Hilfesystem",
                    "Version:",
                    "Autor:",
                    "Spieler-Befehle:",
                    "/register",
                    "<passwort> <wiederholen>",
                    "/login",
                    "<passwort>",
                    "/logout",
                    "/changepass",
                    "<altes> <neues> <wiederholen>",
                    "/pin",
                    "<setzen> <PIN/Auto>",
                    "/forgotpass",
                    "<PIN>",
                    "/2fa",
                    "setup <totp/mail> | entfernen | code",
                    "/mail",
                    "<setzen <mail>/entfernen>",
                    "/discord",
                    "<link>/unlink>",
                    "Admin-Befehle:",
                    "/account",
                    "<spieler>",
                    "/accountslist",
                    "/resetpassword",
                    "<spieler>",
                    "/resetip",
                    "<spieler>",
                    "/resetpin",
                    "<spieler>",
                    "/resetmail",
                    "<spieler>",
                    "/resetaccount",
                    "<spieler>",
                    "/moveaccount",
                    "<alt> <neu>",
                    "/loginspawn",
                    "<setzen/entfernen> <typ>",
                    "/ipmanager",
                    "<info/entbannen/umgehung/unumgehung> <spieler>",
                    "/iptrust",
                    "<info/setzen/zurücksetzen> <IP> <punkte>",
                    "/astralogin",
                    "reload",
                    "/astralogin",
                    "update",
                    "/reset2fa",
                    "<spieler>",
                    "/iplist",
                    "/unlinkdiscord",
                    "<spieler>"
            };
            case "es" -> new String[]{
                    "AstraLogin Sistema de Ayuda",
                    "Versión:",
                    "Autor:",
                    "Comandos de Jugador:",
                    "/register",
                    "<contraseña> <repetir>",
                    "/login",
                    "<contraseña>",
                    "/logout",
                    "/changepass",
                    "<anterior> <nueva> <repetir>",
                    "/pin",
                    "<establecer> <PIN/Auto>",
                    "/forgotpass",
                    "<PIN>",
                    "/2fa",
                    "setup <totp/mail> | eliminar | código",
                    "/mail",
                    "<establecer <mail>/eliminar>",
                    "/discord",
                    "<link>/unlink>",
                    "Comandos de Administración:",
                    "/account",
                    "<jugador>",
                    "/accountslist",
                    "/resetpassword",
                    "<jugador>",
                    "/resetip",
                    "<jugador>",
                    "/resetpin",
                    "<jugador>",
                    "/resetmail",
                    "<jugador>",
                    "/resetaccount",
                    "<jugador>",
                    "/moveaccount",
                    "<anterior> <nuevo>",
                    "/loginspawn",
                    "<establecer/eliminar> <tipo>",
                    "/ipmanager",
                    "<info/desbanear/excepción/quitarexcepción> <jugador>",
                    "/iptrust",
                    "<info/establecer/restablecer> <IP> <puntuación>",
                    "/astralogin",
                    "reload",
                    "/astralogin",
                    "update",
                    "/reset2fa",
                    "<jugador>",
                    "/iplist",
                    "/unlinkdiscord",
                    "<jugador>"
            };
            default -> new String[]{
                    "AstraLogin Help System",
                    "Version:",
                    "Author:",
                    "Player Commands:",
                    "/register",
                    "<pass> <repeat>",
                    "/login",
                    "<pass>",
                    "/logout",
                    "/changepass",
                    "<old> <new> <repeat>",
                    "/pin",
                    "<set> <PIN/Auto>",
                    "/forgotpass",
                    "<PIN>",
                    "/2fa",
                    "setup <totp/mail> | unsetup | code",
                    "/mail",
                    "<set <mail>/del>",
                    "/discord",
                    "<link>/unlink>",
                    "Admin Commands:",
                    "/account",
                    "<player>",
                    "/accountslist",
                    "/resetpassword",
                    "<player>",
                    "/resetip",
                    "<player>",
                    "/resetpin",
                    "<player>",
                    "/resetmail",
                    "<player>",
                    "/resetaccount",
                    "<player>",
                    "/moveaccount",
                    "<old> <new>",
                    "/loginspawn",
                    "<setspawn/delspawn> <type>",
                    "/ipmanager",
                    "<info/unban/bypass/unbypass> <player>",
                    "/iptrust",
                    "<info/set/reset> <IP> <score>",
                    "/astralogin",
                    "reload",
                    "/astralogin",
                    "update",
                    "/reset2fa",
                    "<player>",
                    "/iplist",
                    "/unlinkdiscord",
                    "<player>"
            };
        };
        helpTitle = messages[0];
        versionLabel = messages[1];
        authorLabel = messages[2];
        playerCmds = messages[3];
        regCmd = messages[4];
        regSyntax = messages[5];
        loginCmd = messages[6];
        loginSyntax = messages[7];
        logoutCmd = messages[8];
        changePassCmd = messages[9];
        changePassSyntax = messages[10];
        pinCmd = messages[11];
        pinSyntax = messages[12];
        forgotCmd = messages[13];
        forgotSyntax = messages[14];
        tfaCmd = messages[15];
        tfaSyntax = messages[16];
        mailCmd = messages[17];
        mailSyntax = messages[18];
        discordCmd = messages[19];
        discordSyntax = messages[20];
        adminCmds = messages[21];
        accountCmd = messages[22];
        accountSyntax = messages[23];
        listCmd = messages[24];
        resetPassCmd = messages[25];
        resetPassSyntax = messages[26];
        resetIpCmd = messages[27];
        resetIpSyntax = messages[28];
        resetPinCmd = messages[29];
        resetPinSyntax = messages[30];
        resetEmailCmd = messages[31];
        resetEmailSyntax = messages[32];
        resetAccountCmd = messages[33];
        resetAccountSyntax = messages[34];
        moveCmd = messages[35];
        moveSyntax = messages[36];
        spawnCmd = messages[37];
        spawnSyntax = messages[38];
        ipManagerCmd = messages[39];
        ipManagerSyntax = messages[40];
        ipTrustCmd = messages[41];
        ipTrustSyntax = messages[42];
        reloadCmd = messages[43];
        reloadSyntax = messages[44];
        updateCmd = messages[45];
        updateSyntax = messages[46];
        reset2faCmd = messages[47];
        reset2faSyntax = messages[48];
        ipListCmd = messages[49];
        unlinkDiscordCmd = messages[50];
        unlinkDiscordSyntax = messages[51];


        sender.sendMessage(p + "§b§l=== " + helpTitle + " ===");
        sender.sendMessage(p + "§7" + versionLabel + " §f" + plugin.getDescription().getVersion() + " §7| Build: §f#" + BuildInfo.getBuildNumber() + " §7| " + authorLabel + " §f" + BuildInfo.getAuthor());
        sender.sendMessage(p + " ");

        sender.sendMessage(p + "§e§l" + playerCmds);

        // Player commands
        sender.sendMessage(p + " §f" + regCmd + " " + regSyntax);
        sender.sendMessage(p + " §f" + loginCmd + " " + loginSyntax);
        sender.sendMessage(p + " §f" + logoutCmd);
        sender.sendMessage(p + " §f" + changePassCmd + " " + changePassSyntax);
        sender.sendMessage(p + " §f" + pinCmd + " " + pinSyntax);
        sender.sendMessage(p + " §f" + forgotCmd + " " + forgotSyntax);
        sender.sendMessage(p + " §f" + tfaCmd + " " + tfaSyntax);
        sender.sendMessage(p + " §f" + mailCmd + " " + mailSyntax);
        sender.sendMessage(p + " §f" + discordCmd + " " + discordSyntax);

        // Admin commands
        boolean hasAdminCommands =
                sender.hasPermission("astralogin.account")
                        || sender.hasPermission("astralogin.accountslist")
                        || sender.hasPermission("astralogin.resetpassword")
                        || sender.hasPermission("astralogin.resetmail")
                        || sender.hasPermission("astralogin.resetip")
                        || sender.hasPermission("astralogin.resetpin")
                        || sender.hasPermission("astralogin.resetaccount")
                        || sender.hasPermission("astralogin.reset2fa")
                        || sender.hasPermission("astralogin.moveaccount")
                        || sender.hasPermission("astralogin.spawn.set")
                        || sender.hasPermission("astralogin.spawn.delete")
                        || sender.hasPermission("astralogin.ipmanager.info")
                        || sender.hasPermission("astralogin.ipmanager.unban")
                        || sender.hasPermission("astralogin.ipmanager.bypass")
                        || sender.hasPermission("astralogin.ipmanager.unbypass")
                        || sender.hasPermission("astralogin.iptrust.info")
                        || sender.hasPermission("astralogin.iptrust.set")
                        || sender.hasPermission("astralogin.iptrust.reset")
                        || sender.hasPermission("astralogin.iplist")
                        || sender.hasPermission("astralogin.reload")
                        || sender.hasPermission("astralogin.update")
                        || sender.hasPermission("astralogin.reset2fa")
                        || sender.hasPermission("astralogin.iplist")
                        || sender.hasPermission("astralogin.unlinkdiscord");

        if (hasAdminCommands) {
            sender.sendMessage(p + " ");
            sender.sendMessage(p + "§c§l" + adminCmds);

            if (sender.hasPermission("astralogin.account")) {
                sender.sendMessage(p + " §f" + accountCmd + " " + accountSyntax);
            }

            if (sender.hasPermission("astralogin.accountslist")) {
                sender.sendMessage(p + " §f" + listCmd);
            }

            if (sender.hasPermission("astralogin.resetpassword")) {
                sender.sendMessage(p + " §f" + resetPassCmd + " " + resetPassSyntax);
            }

            if (sender.hasPermission("astralogin.resetip")) {
                sender.sendMessage(p + " §f" + resetIpCmd + " " + resetIpSyntax);
            }

            if (sender.hasPermission("astralogin.reset2fa")) {
                sender.sendMessage(p + " §f" + reset2faCmd + " " + reset2faSyntax);
            }

            if (sender.hasPermission("astralogin.resetpin")) {
                sender.sendMessage(p + " §f" + resetPinCmd + " " + resetPinSyntax);
            }

            if (sender.hasPermission("astralogin.resetmail")) {
                sender.sendMessage(p + " §f" + resetEmailCmd + " " + resetEmailSyntax);
            }

            if (sender.hasPermission("astralogin.resetaccount")) {
                sender.sendMessage(p + " §f" + resetAccountCmd + " " + resetAccountSyntax);
            }

            if (sender.hasPermission("astralogin.moveaccount")) {
                sender.sendMessage(p + " §f" + moveCmd + " " + moveSyntax);
            }

            if (sender.hasPermission("astralogin.spawn.set") || sender.hasPermission("astralogin.spawn.delete")) {
                sender.sendMessage(p + " §f" + spawnCmd + " " + spawnSyntax);
            }

            if (sender.hasPermission("astralogin.ipmanager.info")
                    || sender.hasPermission("astralogin.ipmanager.unban")
                    || sender.hasPermission("astralogin.ipmanager.bypass")
                    || sender.hasPermission("astralogin.ipmanager.unbypass")) {
                sender.sendMessage(p + " §f" + ipManagerCmd + " " + ipManagerSyntax);
            }

            if (sender.hasPermission("astralogin.iptrust.info")
                    || sender.hasPermission("astralogin.iptrust.set")
                    || sender.hasPermission("astralogin.iptrust.reset")) {
                sender.sendMessage(p + " §f" + ipTrustCmd + " " + ipTrustSyntax);
            }

            if (sender.hasPermission("astralogin.iplist")) {
                sender.sendMessage(p + " §f" + ipListCmd);
            }

            if (sender.hasPermission("astralogin.unlinkdiscord")) {
                sender.sendMessage(p + " §f" + unlinkDiscordCmd + " " + unlinkDiscordSyntax);
            }

            if (sender.hasPermission("astralogin.reload")) {
                sender.sendMessage(p + " §f" + reloadCmd + " " + reloadSyntax);
            }

            if (sender.hasPermission("astralogin.update")) {
                sender.sendMessage(p + " §f" + updateCmd + " " + updateSyntax);
            }
        }

        sender.sendMessage(p + "§b§l=================================");

    }

    // --- METODY POWIADOMIEŃ PLIKÓW I KONFIGURACJI ---

    public void sendConfigUpdateNotice() {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aZaktualizowano plik konfiguracyjny";
            case "de" -> "§aAktualisierte Konfigurationsdatei";
            case "es" -> "§aArchivo de configuración actualizado";
            default -> "§aUpdated configuration file";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg);
    }

    public void sendConfigErrorNotice(String error) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Błąd podczas zapisu pliku konfiguracyjnego. Błąd:";
            case "de" -> "Fehler beim Speichern der Konfigurationsdatei. Fehler:";
            case "es" -> "Error al guardar el archivo de configuración. Error:";
            default -> "Error while saving config. Error:";
        };
        plugin.getLogger().severe(msg + " " + error);
    }

    public void sendLangUpdateSuccess(String fileName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aZaktualizowano plik językowy:";
            case "de" -> "§aAktualisierte Sprachdatei:";
            case "es" -> "§aArchivo de idioma actualizado:";
            default -> "§aUpdated language file:";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg + " §e" + fileName);
    }

    public void sendLangUpdateError(String fileName, String error) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Nie udało się zaktualizować pliku językowego (" + fileName + "). Błąd:";
            case "de" -> "Sprachdatei konnte nicht aktualisiert werden (" + fileName + "). Fehler:";
            case "es" -> "Error al actualizar el archivo de idioma (" + fileName + "). Error:";
            default -> "Failed to update language file (" + fileName + "). Error:";
        };
        plugin.getLogger().severe(msg + " " + error);
    }

    // --- METODY POWIADOMIEŃ BŁĘDÓW I SYSTEMOWYCH ---

    public void sendPlayerLocationReadError(String playerName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Błąd podczas odczytu pozycji dla " + playerName;
            case "de" -> "Fehler beim Lesen des Standorts für " + playerName;
            case "es" -> "Error al leer la ubicación de " + playerName;
            default -> "Error while reading location for " + playerName;
        };
        plugin.getLogger().severe(msg);
    }

    public void sendLoggerError(Exception e) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" ->
                    "KRYTYCZNY BŁĄD: Nie udało się aktywować filtra logów! Hasła mogą być widoczne w konsoli. Błąd: " + e.getMessage();
            case "de" ->
                    "KRITISCHER FEHLER: Log-Filter konnte nicht aktiviert werden! Passwörter könnten in der Konsole sichtbar sein. Fehler: " + e.getMessage();
            case "es" ->
                    "ERROR CRÍTICO: ¡No se pudo activar el filtro de registros! Las contraseñas pueden ser visibles en la consola. Error: " + e.getMessage();
            default ->
                    "CRITICAL ERROR: Failed to activate log filter! Passwords may be visible in console. Error: " + e.getMessage();
        };
        plugin.getLogger().severe(msg);
    }

    public void sendPremiumCheckError(String player, Exception e) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Nie udało się zweryfikować gracza " + player + ". Błąd: " + e.getMessage();
            case "de" -> "Spieler " + player + " konnte nicht verifiziert werden. Fehler: " + e.getMessage();
            case "es" -> "No se pudo verificar al jugador " + player + ". Error: " + e.getMessage();
            default -> "Failed to verify player " + player + ". Error: " + e.getMessage();
        };
        plugin.getLogger().severe(msg);
    }

    public void sendLogSaveError(String fileName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Nie udało się zapisać logu bezpieczeństwa do pliku: " + fileName;
            case "de" -> "Sicherheitslog konnte nicht in der Datei gespeichert werden: " + fileName;
            case "es" -> "No se pudo guardar el registro de seguridad en el archivo: " + fileName;
            default -> "Failed to save security log to file: " + fileName;
        };
        plugin.getLogger().severe(msg);
    }

    public void sendBackupSaveError(String error) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Nie udało się utworzyć kopii zapasowej. Błąd:";
            case "de" -> "Sicherung konnte nicht erstellt werden. Fehler:";
            case "es" -> "Error al crear la copia de seguridad. Error:";
            default -> "Backup failed. Error:";
        };
        plugin.getLogger().severe(msg + " " + error);
    }

    public void sendBackupSave(String fileName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aPomyślnie utworzono kopię zapasową: §e";
            case "de" -> "§aBackup erfolgreich erstellt: §e";
            case "es" -> "§aCopia de seguridad creada con éxito: §e";
            default -> "§aBackup successfully created: §e";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg + fileName);
    }

    public void sendAutomaticBackupSave(String fileName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aPomyślnie utworzono automatyczną kopię zapasową: §e";
            case "de" -> "§aAutomatisches Backup erfolgreich erstellt: §e";
            case "es" -> "§aCopia de seguridad automática creada con éxito: §e";
            default -> "§aAutomatic backup successfully created: §e";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg + fileName);
    }

    // --- MIGRACJA I SESJE ---

    public void sendMigrationNotice(String oldName, String newName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§6Migracja: §f" + oldName + " §7-> §f" + newName + "...";
            case "de" -> "§6Migration: §f" + oldName + " §7-> §f" + newName + "...";
            case "es" -> "§6Migración: §f" + oldName + " §7-> §f" + newName + "...";
            default -> "§6Migration: §f" + oldName + " §7-> §f" + newName + "...";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg);
    }

    public void sendSuccessMigrationNotice(String name) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aPlik/Sekcja §f" + name + " §azostała pomyślnie przeniesiona!";
            case "de" -> "§aDatei/Abschnitt §f" + name + " §awurde erfolgreich migriert!";
            case "es" -> "§a¡Archivo/Sección §f" + name + " §amigrado con éxito!";
            default -> "§aFile/Section §f" + name + " §ahas been successfully migrated!";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg);
    }

    public void sendErrorMigrationNotice(String action) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§cBłąd podczas migracji: §f" + action;
            case "de" -> "§cFehler bei der FileMigration: §f" + action;
            case "es" -> "§cError durante la migración: §f" + action;
            default -> "§cError during migration: §f" + action;
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg);
    }

    public void sendSessionsLoaded(int count) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§eWczytano §6" + count + " §eaktywnych sesji z pliku";
            case "de" -> "§e" + count + " §eaktive Sitzungen aus Datei geladen";
            case "es" -> "§eSe cargaron §6" + count + " §ecesiones activas desde el archivo";
            default -> "§eLoaded §6" + count + " §eactive sessions from file";
        };
        Bukkit.getConsoleSender().sendMessage(getConsolePrefix() + " " + msg);
    }

    // --- SZABLON WIADOMOŚCI EMAIL ---

    public String getVerificationEmailContent(String code, long lifetimeMillis) {
        long seconds = Math.max(1L, lifetimeMillis / 1000L);
        String formattedTime = TimeUtils.formatTime(seconds);
        String lang = getLang() == null ? "en" : getLang().toLowerCase();

        return switch (lang) {
            case "pl" -> "Twój kod weryfikacyjny Astralogin: " + code
                    + "\n\nKod jest ważny przez " + formattedTime + ".\n"
                    + "Jeśli to nie Ty wykonałeś tę operację, zignoruj tę wiadomość.";
            case "de" -> "Dein Astralogin-Verifizierungscode: " + code
                    + "\n\nDer Code ist " + formattedTime + " gültig.\n"
                    + "Wenn du diesen Vorgang nicht selbst ausgeführt hast, ignoriere diese Nachricht.";
            case "es" -> "Tu código de verificación de Astralogin: " + code
                    + "\n\nEl código es válido durante " + formattedTime + ".\n"
                    + "Si no realizaste esta operación, ignora este mensaje.";
            default -> "Your Astralogin verification code: " + code
                    + "\n\nThe code is valid for " + formattedTime + ".\n"
                    + "If you did not perform this action, ignore this message.";
        };
    }

    // --- SZABLON WIADOMOŚCI DISCORD ---

    public String getVerificationDiscordContent(String code, long lifetimeMillis) {
        long seconds = Math.max(1L, lifetimeMillis / 1000L);
        String formattedTime = TimeUtils.formatTime(seconds);
        String lang = getLang() == null ? "en" : getLang().toLowerCase();

        return switch (lang) {
            case "pl" -> "**AstraLogin - Dwuetapowa Weryfikacja**\n\n"
                    + "Twój kod weryfikacyjny:\n"
                    + "```" + code + "```\n"
                    + "Kod jest ważny przez " + formattedTime + ".\n"
                    + "Nie udostępniaj tego kodu nikomu.";
            case "de" -> "**AstraLogin - Zwei-Faktor-Authentifizierung**\n\n"
                    + "Dein Verifizierungscode:\n"
                    + "```" + code + "```\n"
                    + "Der Code ist " + formattedTime + " gültig.\n"
                    + "Teile diesen Code mit niemandem.";
            case "es" -> "**AstraLogin - Autenticación de Dos Factores**\n\n"
                    + "Tu código de verificación:\n"
                    + "```" + code + "```\n"
                    + "El código es válido durante " + formattedTime + ".\n"
                    + "No compartas este código con nadie.";
            default -> "**AstraLogin - Two-Factor Authentication**\n\n"
                    + "Your verification code is:\n"
                    + "```" + code + "```\n"
                    + "This code is valid for " + formattedTime + ".\n"
                    + "Do not share this code with anyone.";
        };
    }

    // --- SZABLONY WIADOMOŚCI BOTA DISCORD ---

    public String getDiscordLinkInvalidCode() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "Nieprawidłowy kod parowania.";
            case "de" -> "Ungültiger Verknüpfungscode.";
            case "es" -> "Código de vinculación inválido.";
            default -> "Invalid pairing code.";
        };
    }

    public String getDiscordLinkNoSession() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "Brak aktywnej sesji parowania. Wygeneruj kod w grze.";
            case "de" -> "Keine aktive Verknüpfungssitzung. Generiere einen Code im Spiel.";
            case "es" -> "No hay una sesión de vinculación activa. Genera un código en el juego.";
            default -> "No active pairing session. Generate a code in-game.";
        };
    }

    public String getDiscordLinkExpired() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "Ten kod parowania wygasł.";
            case "de" -> "Dieser Verknüpfungscode ist abgelaufen.";
            case "es" -> "Este código de vinculación ha caducado.";
            default -> "This pairing code has expired.";
        };
    }

    public String getDiscordLinkAlreadyLinked() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "To konto Minecraft ma już przypisane konto Discord.";
            case "de" -> "Dieses Minecraft-Konto ist bereits mit einem Discord-Konto verknüpft.";
            case "es" -> "Esta cuenta de Minecraft ya tiene una cuenta de Discord vinculada.";
            default -> "This Minecraft account already has a linked Discord account.";
        };
    }

    public String getDiscordAlreadyLinked() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "To konto Discord jest już przypisane do innego konta Minecraft.";
            case "de" -> "Dieses Discord-Konto ist bereits mit einem anderen Minecraft-Konto verknüpft.";
            case "es" -> "Esta cuenta de Discord ya está vinculada a otra cuenta de Minecraft.";
            default -> "This Discord account is already linked to another Minecraft account.";
        };
    }

    public String getDiscordLinkSuccess() {
        return switch (getLang().toLowerCase()) {
            case "pl" -> "Twoje konto Discord zostało pomyślnie połączone z AstraLogin.";
            case "de" -> "Dein Discord-Konto wurde erfolgreich mit AstraLogin verknüpft.";
            case "es" -> "Tu cuenta de Discord se ha vinculado correctamente a AstraLogin.";
            default -> "Your Discord account has been successfully linked to AstraLogin.";
        };
    }

    // --- WIADOMOŚCI STARTOWE I KOŃCOWE ---

    public void sendStartupMessage() {
        String v = plugin.getDescription().getVersion();
        int build = BuildInfo.getBuildNumber();
        String lang = getLang().toLowerCase();

        String status;
        String versionLabel;
        String authorLabel;
        String review = switch (lang) {
            case "pl" -> {
                status = "§aWłączono";
                versionLabel = "§6Wersja: ";
                authorLabel = "§6Autor: §e";
                yield "§bTryb czuwania aktywowany, czas na nowe logowania! <:)";
            }
            case "de" -> {
                status = "§aAktiviert";
                versionLabel = "§6Version: ";
                authorLabel = "§6Autor: §e";
                yield "§bStandby-Modus aktiviert, Zeit für neue Logins! <:)";
            }
            case "es" -> {
                status = "§aActivado";
                versionLabel = "§6Versión: ";
                authorLabel = "§6Autor: §e";
                yield "§b¡Modo de espera activado, hora de nuevos inicios de sesión! <:)";
            }
            default -> {
                status = "§aEnabled";
                versionLabel = "§6Version: ";
                authorLabel = "§6Author: §e";
                yield "§bStandby mode activated, time for new logins! <:)";
            }
        };

        String prefix = getConsolePrefix();

        Bukkit.getConsoleSender().sendMessage("");
        Bukkit.getConsoleSender().sendMessage("§7------------ " + prefix + " §7------------");
        Bukkit.getConsoleSender().sendMessage(versionLabel + "§ev" + v + " §8(Build #" + build + ")");
        Bukkit.getConsoleSender().sendMessage(status);
        Bukkit.getConsoleSender().sendMessage(authorLabel + BuildInfo.getAuthor());
        Bukkit.getConsoleSender().sendMessage("");
        Bukkit.getConsoleSender().sendMessage(review);
        Bukkit.getConsoleSender().sendMessage("§7-------------------------------------------");
        Bukkit.getConsoleSender().sendMessage("");
    }

    public void sendShutdownMessage() {
        String v = plugin.getDescription().getVersion();
        int build = BuildInfo.getBuildNumber();
        String lang = getLang().toLowerCase();

        String status;
        String versionLabel;
        String farewell = switch (lang) {
            case "pl" -> {
                status = "§cWyłączono";
                versionLabel = "§6Wersja: ";
                yield "§eTryb czuwania dezaktywowany <:( Do następnego logowania!";
            }
            case "de" -> {
                status = "§cDeaktiviert";
                versionLabel = "§6Version: ";
                yield "§eStandby-Modus deaktiviert <:( Bis zum nächsten Login!";
            }
            case "es" -> {
                status = "§cDesactivado";
                versionLabel = "§6Versión: ";
                yield "§eModo de espera desactivado <:( ¡Hasta el próximo inicio de sesión!";
            }
            default -> {
                status = "§cDisabled";
                versionLabel = "§6Version: ";
                yield "§eStandby mode deactivated <:( Until the next login!";
            }
        };

        String prefix = getConsolePrefix();

        Bukkit.getConsoleSender().sendMessage("");
        Bukkit.getConsoleSender().sendMessage("§7------------ " + prefix + " §7------------");
        Bukkit.getConsoleSender().sendMessage(versionLabel + "§ev" + v + " §8(Build #" + build + ")");
        Bukkit.getConsoleSender().sendMessage(status);
        Bukkit.getConsoleSender().sendMessage(farewell);
        Bukkit.getConsoleSender().sendMessage("§7-------------------------------------------");
        Bukkit.getConsoleSender().sendMessage("");
    }

    // --- METODY POWIADOMIEŃ WERSJI I AKTUALIZACJI ---

    public void sendLatestVersionNotice(CommandSender target) {
        String prefix = getPrefix(target);
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "§aAstraLogin jest w najnowszej wersji §f(§ev" + plugin.getDescription().getVersion() + "§f)";
            case "de" ->
                    "§aAstraLogin ist in der neuesten Version enthalten §f(§ev" + plugin.getDescription().getVersion() + "§f)";
            case "es" -> "§aAstraLogin está en la última versión §f(§ev" + plugin.getDescription().getVersion() + "§f)";
            default -> "§aAstraLogin is in the latest version §f(§ev" + plugin.getDescription().getVersion() + "§f)";
        };

        target.sendMessage(prefix + " " + msg);
    }

    public void sendExperimentalNotice(CommandSender target, String latestStable) {
        String lang = getLang().toLowerCase();
        String devTitle;
        String warning;
        String stableInfo;
        String download;

        String[] messages = switch (lang) {
            case "pl" -> new String[]{
                    "§bUżywasz eksperymentalnej wersji: §fv",
                    "§cUżywaj tylko dla testów! Kod jest w fazie rozwoju!",
                    "§eNajnowsza stabilna wersja AstraLogin: §fv",
                    "§aPobierz: "
            };
            case "de" -> new String[]{
                    "§bDu verwendest eine experimentelle Version: §fv",
                    "§cNur für Testzwecke verwenden! Der Code befindet sich in der Entwicklung!",
                    "§eNeueste stabile AstraLogin-Version: §fv",
                    "§aHerunterladen: "
            };
            case "es" -> new String[]{
                    "§bEstás usando una versión experimental: §fv",
                    "§c¡Usa solo para pruebas! ¡El código está en desarrollo!",
                    "§eÚltima versión estable de AstraLogin: §fv",
                    "§aDescargar: "
            };
            default -> new String[]{
                    "§bYou are using an experimental version: §fv",
                    "§cUse only for testing! The code is in development!",
                    "§eLatest stable AstraLogin version: §fv",
                    "§aDownload: "
            };
        };
        devTitle = messages[0];
        warning = messages[1];
        stableInfo = messages[2];
        download = messages[3];

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(devTitle + plugin.getDescription().getVersion());
        target.sendMessage(warning);
        target.sendMessage(stableInfo + latestStable);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + latestStable);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendVersionPreReleaseNotice(CommandSender target, String version) {
        String lang = getLang().toLowerCase();
        String title;
        String info;
        String download;

        String[] messages = switch (lang) {
            case "pl" -> new String[]{
                    "§6[Pre-Release] §eDostępna jest wersja testowa: §b" + version,
                    "§cUwaga: Wersja wyłącznie do celów testowych! Może zawierać błędy.",
                    "§aPobierz: "
            };
            case "de" -> new String[]{
                    "§6[Pre-Release] §eTestversion verfügbar: §b" + version,
                    "§cHinweis: Nur für Testzwecke! Kann Fehler enthalten.",
                    "§aHerunterladen: "
            };
            case "es" -> new String[]{
                    "§6[Pre-Release] §eVersión de prueba disponible: §b" + version,
                    "§cAviso: ¡Solo para fines de prueba! Puede contener errores.",
                    "§aDescargar: "
            };
            default -> new String[]{
                    "§6[Pre-Release] §eTest version available: §b" + version,
                    "§cNotice: For testing purposes only! May contain bugs.",
                    "§aDownload: "
            };
        };
        title = messages[0];
        info = messages[1];
        download = messages[2];

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(title);
        target.sendMessage(info);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + version);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendVersionDevNotice(
            CommandSender target,
            String latestPublicVersion
    ) {
        String lang = getLang().toLowerCase();
        String devTitle;
        String publicInfo;
        String download;

        String[] messages = switch (lang) {
            case "pl" -> new String[]{
                    "§bUżywasz nowszej wersji: §fv",
                    "§eNajnowsza publiczna wersja AstraLogin to: §fv",
                    "§aPobierz: "
            };
            case "de" -> new String[]{
                    "§bSie verwenden eine neuere Version: §fv",
                    "§eDie neueste öffentliche Version von AstraLogin ist: §fv",
                    "§aHerunterladen: "
            };
            case "es" -> new String[]{
                    "§bEstás utilizando una versión más reciente: §fv",
                    "§eLa última versión pública de AstraLogin es: §fv",
                    "§aDescargar: "
            };
            default -> new String[]{
                    "§bYou are using a newer version: §fv",
                    "§eThe latest public version of AstraLogin is: §fv",
                    "§aDownload: "
            };
        };
        devTitle = messages[0];
        publicInfo = messages[1];
        download = messages[2];

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(
                devTitle + plugin.getDescription().getVersion()
        );
        target.sendMessage(publicInfo + latestPublicVersion);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + latestPublicVersion);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendStableReleaseNotice(
            CommandSender target,
            String version
    ) {
        String lang = getLang().toLowerCase();
        String title;
        String info;
        String download;

        String[] messages = switch (lang) {
            case "pl" -> new String[]{
                    "§aDostępna jest stabilna wersja AstraLogin: §f",
                    "§7Zalecana aktualizacja z wersji testowej.",
                    "§aPobierz: "
            };
            case "de" -> new String[]{
                    "§aEine stabile AstraLogin-Version ist verfügbar: §f",
                    "§7Ein Update von der Testversion wird empfohlen.",
                    "§aHerunterladen: "
            };
            case "es" -> new String[]{
                    "§aYa está disponible una versión estable de AstraLogin: §f",
                    "§7Se recomienda actualizar desde la versión de prueba.",
                    "§aDescargar: "
            };
            default -> new String[]{
                    "§aA stable AstraLogin release is available: §f",
                    "§7Updating from the test version is recommended.",
                    "§aDownload: "
            };
        };
        title = messages[0];
        info = messages[1];
        download = messages[2];

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(title + version);
        target.sendMessage(info);
        target.sendMessage(download
                + "§f§nhttps://modrinth.com/plugin/astralogin/version/"
                + version);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendMajorUpdateNotice(CommandSender target, String version) {
        String lang = getLang().toLowerCase();
        String title;
        String download = switch (lang) {
            case "pl" -> {
                title = "§cDostępna jest WIELKA aktualizacja AstraLogin: §fv";
                yield "§aPobierz: ";
            }
            case "de" -> {
                title = "§cEin GROSSES AstraLogin-Update ist verfügbar: §fv";
                yield "§aHerunterladen: ";
            }
            case "es" -> {
                title = "§cUna actualización MAYOR de AstraLogin está disponible: §fv";
                yield "§aDescargar: ";
            }
            default -> {
                title = "§cA MAJOR AstraLogin update is available: §fv";
                yield "§aDownload: ";
            }
        };

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(title + version);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + version);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendMinorUpdateNotice(CommandSender target, String version) {
        String lang = getLang().toLowerCase();
        String title;
        String download = switch (lang) {
            case "pl" -> {
                title = "§eDostępna jest nowa aktualizacja AstraLogin: §fv";
                yield "§aPobierz: ";
            }
            case "de" -> {
                title = "§eEin neues AstraLogin-Update ist verfügbar: §fv";
                yield "§aHerunterladen: ";
            }
            case "es" -> {
                title = "§eUna nueva actualización de AstraLogin está disponible: §fv";
                yield "§aDescargar: ";
            }
            default -> {
                title = "§eA new AstraLogin update is available: §fv";
                yield "§aDownload: ";
            }
        };

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(title + version);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + version);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendPatchUpdateNotice(CommandSender target, String version) {
        String lang = getLang().toLowerCase();
        String title;
        String download = switch (lang) {
            case "pl" -> {
                title = "§bDostępna jest mała aktualizacja AstraLogin: §fv";
                yield "§aPobierz: ";
            }
            case "de" -> {
                title = "§bEin kleineres AstraLogin-Update ist verfügbar: §fv";
                yield "§aHerunterladen: ";
            }
            case "es" -> {
                title = "§bUna pequeña actualización de AstraLogin está disponible: §fv";
                yield "§aDescargar: ";
            }
            default -> {
                title = "§bA minor AstraLogin update is available: §fv";
                yield "§aDownload: ";
            }
        };

        String prefix = getPrefix(target);

        target.sendMessage("");
        target.sendMessage("§7------------ " + prefix + " §7------------");
        target.sendMessage(title + version);
        target.sendMessage(download + "§f§nhttps://modrinth.com/plugin/astralogin/version/" + version);
        target.sendMessage("§7-------------------------------------------");
        target.sendMessage("");
    }

    public void sendUpdateCheckError() {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "Nie udało się sprawdzić aktualizacji";
            case "de" -> "Fehler beim Überprüfen auf Updates";
            case "es" -> "Error al buscar actualizaciones";
            default -> "Failed to check for updates";
        };
        plugin.getLogger().warning(msg);
    }

    // --- EVENTY SEZONOWE ---

    public void sendSeasonalEventActivated(String eventName) {
        String msg = switch (getLang().toLowerCase()) {
            case "pl" -> "[SeasonalEvents] Aktywowano wydarzenie sezonowe: " + eventName;
            case "de" -> "[SeasonalEvents] Saisonaler Event aktiviert: " + eventName;
            case "es" -> "[SeasonalEvents] Evento estacional activado: " + eventName;
            default -> "[SeasonalEvents] Activated seasonal event: " + eventName;
        };
        plugin.getLogger().info(msg);
    }
}
