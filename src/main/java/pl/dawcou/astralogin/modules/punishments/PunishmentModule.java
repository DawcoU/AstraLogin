package pl.dawcou.astralogin.modules.punishments;

import pl.dawcou.astralogin.AstraLogin;

public class PunishmentModule {

    private final PunishmentModuleLoader loader;
    private boolean initialized = false;

    public PunishmentModule(AstraLogin plugin) {
        this.loader = new PunishmentModuleLoader(plugin);
    }

    public void initialize() {
        if (initialized) {
            return;
        }

        initialized = loader.load();
    }

    public void reload() {
        if (!initialized) {
            initialize();
        }
    }

    public boolean isInitialized() {
        return initialized;
    }
}