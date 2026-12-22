package pl.dawcou.astralogin.auth.security.premium.protocol;

import com.mojang.authlib.GameProfile;
import io.netty.channel.Channel;
import org.bukkit.Bukkit;
import pl.dawcou.astralogin.AstraLogin;
import pl.dawcou.astralogin.auth.security.premium.protocol.reflections.NMSReflection;
import pl.dawcou.astralogin.auth.security.premium.protocol.reflections.ProfilesReflection;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.UUID;

public class LoginCompleter {

    private final AstraLogin plugin;

    public LoginCompleter(AstraLogin plugin) {
        this.plugin = plugin;
    }

    public void complete(Channel channel, UUID uuid, GameProfile profile) {
        try {
            if (channel == null || !channel.isOpen()) {
                plugin.getPremiumManager().debugSevere("[LoginCompleter] Provided Netty channel is null or closed!");
                return;
            }

            // --------------------------------------------------
            // Dispatch to Netty event loop before logging entry
            // --------------------------------------------------
            if (!channel.eventLoop().inEventLoop()) {
                channel.eventLoop().execute(() -> complete(channel, uuid, profile));
                return;
            }

            plugin.getPremiumManager().debug(
                    "DEBUG [8.0] 🚀 LoginCompleter started."
            );

            Object packetHandler = channel.pipeline().get("packet_handler");

            if (packetHandler == null) {
                killConnection(channel, "Netty handler 'packet_handler' was not found");
                return;
            }

            plugin.getPremiumManager().debug(
                    "DEBUG [8.1] 📦 Found Netty 'packet_handler'."
            );

            Object loginListener = NMSReflection.findPacketListener(plugin, packetHandler);

            if (loginListener == null) {
                killConnection(channel, "Could not find ProtocolLibListener in NetworkManager");
                return;
            }

            plugin.getPremiumManager().debug(
                    "DEBUG [8.2] 🎯 ProtocolLibListener resolved: "
                            + loginListener.getClass().getName()
            );

            Class<?> listenerClass = loginListener.getClass();

            plugin.getPremiumManager().debug(
                    "DEBUG [8.3] 🔍 Detecting compatible login completion method."
            );

            /*
             * 1. Modern Method Lookup (MC 1.20.2+ / 1.21.x+)
             * Inject GameProfile directly and invoke the completion method (e.g. finishLoginAndWaitForClient).
             * Required for modern protocol state machine (Login -> Configuration -> Game).
             */
            Field gameProfileField = NMSReflection.findFieldByType(listenerClass, GameProfile.class);
            if (gameProfileField != null) {
                gameProfileField.setAccessible(true);
                gameProfileField.set(loginListener, profile);
            } else {
                killConnection(channel, "Could not find GameProfile field on login listener");
                return;
            }

            // Search dynamically for completion method (e.g. finishLoginAndWaitForClient)
            // Search dynamically for completion method (e.g. finishLoginAndWaitForClient)
            Method profileCompletionMethod = findProfileCompletionMethod(listenerClass, profile.getClass());
            if (profileCompletionMethod != null) {
                plugin.getPremiumManager().debug(
                        "DEBUG [8.4] ▶️ Invoking profile completion method: " + profileCompletionMethod.getName()
                );

                // --------------------------------------------------
                // Wywołanie verifyLoginAndFinishConnectionSetup na głównym wątku serwera
                // --------------------------------------------------
                if ("verifyLoginAndFinishConnectionSetup".equals(profileCompletionMethod.getName())
                        && !Bukkit.isPrimaryThread()) {
                    plugin.getSchedulerManager().runSync(() -> {
                        try {
                            profileCompletionMethod.setAccessible(true);
                            profileCompletionMethod.invoke(loginListener, profile);
                            success(uuid, profile);
                        } catch (Throwable ex) {
                            plugin.getLogger().severe("[8.ERR] Sync completion failed: " + ex.getMessage());
                            ex.printStackTrace();
                            killConnection(channel, "Exception during sync login completion");
                        }
                    });
                    return;
                }

                profileCompletionMethod.setAccessible(true);
                profileCompletionMethod.invoke(loginListener, profile);

                success(uuid, profile);
                return;
            }

            // Fallback: If no method found, try setting State enum directly
            Field stateField = NMSReflection.findLoginStateField(listenerClass);
            if (stateField != null) {
                Object readyState = NMSReflection.findReadyState(plugin, stateField.getType());
                if (readyState != null) {
                    stateField.setAccessible(true);
                    stateField.set(loginListener, readyState);

                    plugin.getPremiumManager().debug(
                            "DEBUG [8.4b] 🔄 Fallback: Updated LoginListener state to READY_TO_ACCEPT."
                    );
                    success(uuid, profile);
                    return;
                }
            }

            /*
             * 2. Legacy State / Handler Fallback (MC 1.18.x - 1.20.1 & transitional 1.20.x)
             * Fallback for older packet flow or legacy method invocation (handleAcceptedLogin / State transition).
             */
            Method parameterlessMethod = NMSReflection.findMethod(listenerClass, "handleAcceptedLogin");
            if (parameterlessMethod != null) {
                plugin.getPremiumManager().debug(
                        "DEBUG [8.5] ▶️ Using handleAcceptedLogin()."
                );

                parameterlessMethod.setAccessible(true);
                parameterlessMethod.invoke(loginListener);

                success(uuid, profile);
                return;
            }

            /*
             * 3. Legacy fallback
             */
            plugin.getPremiumManager().debug(
                    "DEBUG [8.6] ▶️ Using legacy LoginListener state transition."
            );

            completeLegacyLogin(loginListener, listenerClass, profile);
            success(uuid, profile);

        } catch (Throwable e) {
            plugin.getLogger().severe(
                    "[8.ERR] ❌ Critical error while completing login: "
                            + e.getClass().getName() + ": " + e.getMessage()
            );
            e.printStackTrace();
            killConnection(channel, "Exception during login completion: " + e.getClass().getSimpleName());
        }
    }

    private void completeLegacyLogin(Object loginListener, Class<?> listenerClass, GameProfile profile) throws Exception {
        Field gameProfileField = NMSReflection.findFieldByType(
                listenerClass,
                GameProfile.class
        );

        if (gameProfileField == null) {
            throw new NoSuchFieldException("GameProfile field");
        }

        gameProfileField.setAccessible(true);
        gameProfileField.set(loginListener, profile);

        Field stateField = NMSReflection.findLoginStateField(listenerClass);

        if (stateField == null) {
            throw new NoSuchFieldException("Login state field");
        }

        Object readyState = NMSReflection.findReadyState(plugin, stateField.getType());

        if (readyState == null) {
            throw new IllegalStateException("READY_TO_ACCEPT state not found");
        }

        stateField.setAccessible(true);
        stateField.set(loginListener, readyState);

        /*
         * Do not invoke an obfuscated completion method here.
         * The normal LoginListener tick will detect READY_TO_ACCEPT
         * and finish the login itself.
         */
    }

    private void success(UUID uuid, GameProfile profile) {
        if (uuid != null) {
            plugin.getPremiumManager().setAuthenticated(uuid, true);
        }

        plugin.getPremiumManager().debug(
                "DEBUG [8.7] ✅ Successfully completed Premium authorization for "
                        + ProfilesReflection.getProfileName(profile)
        );
    }


    /**
     * Helper to dynamically scan for a completion method accepting GameProfile.
     * Preserves the existing lookup strategy while rejecting ambiguous matches.
     */
    private Method findProfileCompletionMethod(
            Class<?> listenerClass,
            Class<?> profileClass
    ) {
        if (listenerClass == null || profileClass == null) {
            return null;
        }

        Method fallbackMatch = null;

        for (Class<?> current = listenerClass;
             current != null;
             current = current.getSuperclass()) {

            Method[] methods;

            try {
                methods = current.getDeclaredMethods();
            } catch (Throwable ignored) {
                // A class that cannot be inspected should not break login lookup.
                continue;
            }

            for (Method method : methods) {
                try {
                    // Preserve the original parameter and return-type checks.
                    if (method.getParameterCount() != 1
                            || !method.getParameterTypes()[0]
                            .isAssignableFrom(profileClass)
                            || method.getReturnType() != void.class) {
                        continue;
                    }

                    String mName = method.getName()
                            .toLowerCase(java.util.Locale.ROOT);

                    // Preserve the original exclusions.
                    if (mName.contains("disconnect")
                            || mName.contains("kick")
                            || mName.contains("cookie")) {
                        continue;
                    }

                    // Reject static methods: completion must operate on the listener.
                    if (Modifier.isStatic(
                            method.getModifiers())) {
                        continue;
                    }

                    // Avoid synthetic and compiler-generated bridge methods.
                    if (method.isSynthetic() || method.isBridge()) {
                        continue;
                    }

                    // Reject overly generic parameter types such as Object.
                    Class<?> parameterType = method.getParameterTypes()[0];
                    if (parameterType == Object.class) {
                        continue;
                    }

                    // Prefer verifyLoginAndFinishConnectionSetup over nondeterministic first match.
                    if ("verifyloginandfinishconnectionsetup".equals(mName)) {
                        return method;
                    }

                    if (fallbackMatch == null) {
                        fallbackMatch = method;
                    }

                } catch (Throwable ignored) {
                    // An inaccessible or unusual candidate must not abort the scan.
                }
            }
        }

        return fallbackMatch;
    }


    private void killConnection(Channel channel, String reason) {
        plugin.getPremiumManager().debugSevere(
                "[LoginCompleter] Kicking connection for channel "
                        + (channel != null ? channel.remoteAddress() : "null")
                        + " -> Reason: " + reason
        );

        if (channel != null && channel.isOpen()) {
            channel.close();
        }
    }
}