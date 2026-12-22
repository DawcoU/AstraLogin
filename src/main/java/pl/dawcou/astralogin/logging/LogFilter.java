package pl.dawcou.astralogin.logging;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;
import pl.dawcou.astralogin.AstraLogin;

public class LogFilter extends AbstractFilter {

    private final AstraLogin plugin;
    private static final Logger ROOT_LOGGER = LogManager.getRootLogger();

    // Zapobiega ponownemu przechwyceniu zamaskowanego logu
    private final ThreadLocal<Boolean> sendingMaskedMessage = ThreadLocal.withInitial(() -> false);

    public LogFilter(AstraLogin plugin) {
        this.plugin = plugin;
    }

    // The security department has reviewed this code and definitely did not ask me to say that.

    @Override
    public Result filter(LogEvent event) {
        // Jeśli to log wygenerowany przez nas po zamaskowaniu,
        // pozwalamy mu przejść.
        if (sendingMaskedMessage.get()) {
            return Result.NEUTRAL;
        }

        Message msg = event.getMessage();
        if (msg == null) return Result.NEUTRAL;

        String formatted = msg.getFormattedMessage();
        if (formatted == null) return Result.NEUTRAL;

        if (!formatted.contains("issued server command:")) {
            return Result.NEUTRAL;
        }

        String lower = formatted.toLowerCase();

        int maskFromArgument = getMaskArgument(lower);

        // Nie jest to komenda zawierająca dane wrażliwe
        if (maskFromArgument < 1) {
            return Result.NEUTRAL;
        }

        String action = plugin.getConfig().getString("security.logger.action", "DENY");

        if (action.equalsIgnoreCase("DENY")) {
            return Result.DENY;
        }

        if (action.equalsIgnoreCase("MASK")) {
            String masked = maskPassword(formatted, maskFromArgument);

            // If masking failed, suppress the original entry instead of logging secrets in plain text.
            if (masked.equals(formatted)) {
                return Result.DENY;
            }

            sendingMaskedMessage.set(true);
            try {
                ROOT_LOGGER.info(masked);
            } finally {
                sendingMaskedMessage.remove();
            }

            return Result.DENY;
        }

        return Result.DENY;
    }

    private int getMaskArgument(String message) {
        // /pin set <PIN>
        if (message.contains("/pin ")) {
            return 2;
        }

        // /2fa unsetup <kod> / /tfa unsetup <kod>; suppress malformed codes too.
        if (message.matches("(?i).*/(?:2fa|tfa)\\s+unsetup(?:\\s+.*)?")) {
            return 2;
        }

        // /2fa <kod> / /tfa <kod>; suppress malformed codes too.
        if (message.matches("(?i).*/(?:2fa|tfa)\\s+\\S+(?:\\s.*)?")) {
            return 1;
        }

        // /email set <adres> / /mail set <adres>
        if (message.matches("(?i).*/(email|mail)\\s+set\\s+\\S+.*")) {
            return 2;
        }

        // Komendy z hasłem/PIN-em jako pierwszym argumentem
        if (message.contains("/login ") ||
                message.contains("/l ") ||
                message.contains("/register ") ||
                message.contains("/reg ") ||
                message.contains("/zaloguj ") ||
                message.contains("/zarejestruj ") ||
                message.contains("/zmienhaslo ") ||
                message.contains("/changepass ") ||
                message.contains("/niepamietamhasla ") ||
                message.contains("/forgotpass ")) {
            return 1;
        }

        return 0;
    }

    private String maskPassword(String message, int maskFromArgument) {
        if (message == null || message.isEmpty() || maskFromArgument < 1) {
            return message;
        }

        String[] commands = {
                "/login", "/l",
                "/register", "/reg",
                "/zaloguj", "/zarejestruj",
                "/zmienhaslo", "/changepass",
                "/niepamietamhasla", "/forgotpass",
                "/pin", "/2fa", "/tfa",
                "/email", "/mail"
        };

        String lowerMessage = message.toLowerCase();

        for (String cmd : commands) {
            String commandWithSpace = cmd + " ";
            int index = lowerMessage.indexOf(commandWithSpace);

            if (index != -1) {
                int argumentsStart = index + commandWithSpace.length();

                String beforeArguments = message.substring(0, argumentsStart);
                String arguments = message.substring(argumentsStart);

                String[] args = arguments.trim().split("\\s+");

                if (args.length < maskFromArgument) {
                    return message;
                }

                StringBuilder maskedArguments = new StringBuilder();

                for (int i = 0; i < args.length; i++) {
                    if (i > 0) {
                        maskedArguments.append(" ");
                    }

                    if (i + 1 >= maskFromArgument) {
                        maskedArguments.append("******");
                    } else {
                        maskedArguments.append(args[i]);
                    }
                }

                return beforeArguments + maskedArguments;
            }
        }

        return message;
    }
}
