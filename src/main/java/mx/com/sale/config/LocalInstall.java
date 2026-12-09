package mx.com.sale.config;

import java.awt.Desktop;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Arranque de la instalación local de Windows.
 * Si el proceso es el .exe (o el perfil local ya está activo), usa H2
 * en una carpeta {@code data} junto al ejecutable.
 */
public final class LocalInstall {

    public static final String PROFILE = "local";

    private LocalInstall() {
    }

    /**
     * @return {@code true} si Spring debe iniciar; {@code false} si ya hay una instancia en el puerto
     */
    public static boolean prepare(String[] args) {
        if (!profileAlreadyChosen(args) && launchedFromWindowsExe()) {
            System.setProperty("spring.profiles.active", PROFILE);
        }
        if (!isLocalProfile(args)) {
            return true;
        }

        Path dataDir = resolveDataDir();
        String normalized = dataDir.toAbsolutePath().normalize().toString().replace('\\', '/');
        System.setProperty("point-sale.data-dir", normalized);
        try {
            Files.createDirectories(dataDir.resolve("logs"));
            Files.createDirectories(dataDir.resolve("tickets"));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear el directorio de datos: " + dataDir, e);
        }

        int port = resolvePort();
        if (portInUse(port)) {
            System.out.println("Point Sale ya está en ejecución. Abriendo el navegador...");
            openBrowser(port);
            return false;
        }

        System.out.println("Point Sale (instalación local, H2)");
        System.out.println("  Dirección: http://localhost:" + port + "/login");
        System.out.println("  Datos:     " + normalized);
        return true;
    }

    public static void openBrowser(int port) {
        String url = "http://localhost:" + port + "/login";
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (Exception ignored) {
            // En Windows se intenta el comando start como respaldo.
        }
        try {
            new ProcessBuilder("cmd", "/c", "start", "", url).start();
        } catch (IOException e) {
            System.out.println("Abre el navegador en " + url);
        }
    }

    private static boolean profileAlreadyChosen(String[] args) {
        if (hasText(System.getProperty("spring.profiles.active"))) {
            return true;
        }
        if (hasText(System.getenv("SPRING_PROFILE")) || hasText(System.getenv("SPRING_PROFILES_ACTIVE"))) {
            return true;
        }
        return profileFromArgs(args) != null;
    }

    private static boolean isLocalProfile(String[] args) {
        String active = firstText(
                System.getProperty("spring.profiles.active"),
                System.getenv("SPRING_PROFILES_ACTIVE"),
                System.getenv("SPRING_PROFILE"),
                profileFromArgs(args));
        if (active == null) {
            return false;
        }
        for (String profile : active.split(",")) {
            if (PROFILE.equals(profile.trim())) {
                return true;
            }
        }
        return false;
    }

    private static String profileFromArgs(String[] args) {
        if (args == null) {
            return null;
        }
        for (String arg : args) {
            if (arg.startsWith("--spring.profiles.active=")) {
                return arg.substring("--spring.profiles.active=".length());
            }
            if (arg.startsWith("-Dspring.profiles.active=")) {
                return arg.substring("-Dspring.profiles.active=".length());
            }
        }
        return null;
    }

    static boolean launchedFromWindowsExe() {
        String appPath = System.getProperty("jpackage.app-path");
        if (appPath != null && appPath.toLowerCase(Locale.ROOT).endsWith(".exe")) {
            return true;
        }
        return ProcessHandle.current().info().command()
                .map(LocalInstall::isApplicationExe)
                .orElse(false);
    }

    private static boolean isApplicationExe(String command) {
        String name = Path.of(command).getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".exe")
                && !name.equals("java.exe")
                && !name.equals("javaw.exe");
    }

    private static Path resolveDataDir() {
        String configured = System.getProperty("point-sale.data-dir");
        if (hasText(configured)) {
            return Path.of(configured);
        }
        String appPath = System.getProperty("jpackage.app-path");
        if (hasText(appPath)) {
            Path parent = Path.of(appPath).getParent();
            if (parent != null) {
                return parent.resolve("data");
            }
        }
        return ProcessHandle.current().info().command()
                .filter(LocalInstall::isApplicationExe)
                .map(cmd -> {
                    Path parent = Path.of(cmd).getParent();
                    return parent == null ? Path.of("data") : parent.resolve("data");
                })
                .orElseGet(() -> Path.of("data").toAbsolutePath());
    }

    private static int resolvePort() {
        String raw = firstText(System.getProperty("server.port"), System.getenv("SERVER_PORT"));
        if (!hasText(raw)) {
            return 8080;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return 8080;
        }
    }

    private static boolean portInUse(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 400);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String firstText(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (hasText(value)) {
                return value;
            }
        }
        return null;
    }
}
