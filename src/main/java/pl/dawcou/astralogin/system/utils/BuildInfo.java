package pl.dawcou.astralogin.system.utils;

import java.io.InputStream;
import java.util.Properties;

public final class BuildInfo {

    private static Integer buildNumber;

    private BuildInfo() {}

    private static int loadBuildNumber() {
        Properties properties = new Properties();

        try (InputStream input = BuildInfo.class
                .getClassLoader()
                .getResourceAsStream("build.properties")) {

            if (input == null) {
                return 0;
            }

            properties.load(input);

            return Integer.parseInt(
                    properties.getProperty("build", "0")
            );

        } catch (Exception exception) {
            return 0;
        }
    }

    public static synchronized int getBuildNumber() {
        if (buildNumber == null) {
            buildNumber = loadBuildNumber();
        }

        return buildNumber;
    }

    public static String getAuthor() {
        return "DawcoU";
    }
}