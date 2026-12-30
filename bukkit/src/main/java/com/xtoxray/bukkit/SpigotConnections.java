package com.xtoxray.bukkit;

import io.netty.channel.Channel;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

/**
 * Spigot does not report new connections. The pre-login event comes shortly before the login is finished,
 * so the connections that are logging in are looked up in the server then.
 */
final class SpigotConnections implements Listener {
    private final Logger logger;
    private final Object minecraftServer;

    SpigotConnections(Logger logger) throws ReflectiveOperationException {
        this.logger = logger;
        this.minecraftServer = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
        // Fails here, at startup, if this server version is different.
        minecraftServer.getClass().getMethod("getConnection");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        try {
            for (Object connection : connections()) {
                Object listener = connection.getClass().getMethod("getPacketListener").invoke(connection);
                if (listener == null || !listener.getClass().getSimpleName().equals("ServerLoginPacketListenerImpl")) continue;
                Channel channel = (Channel) connection.getClass().getField("channel").get(connection);
                if (channel != null) LoginHandshake.install(channel, logger);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.log(Level.SEVERE, "X To Xray does not support this server version", e);
        }
    }

    /** All connections, including those that the server has accepted but not ticked yet. */
    private List<Object> connections() throws ReflectiveOperationException {
        Object network = minecraftServer.getClass().getMethod("getConnection").invoke(minecraftServer);
        List<Object> found = new ArrayList<>();
        for (Field field : network.getClass().getDeclaredFields()) {
            if (!Collection.class.isAssignableFrom(field.getType())) continue;
            field.setAccessible(true);
            Collection<?> values = (Collection<?>) field.get(network);
            if (values == null) continue;
            // The server locks its lists the same way.
            synchronized (values) {
                for (Object value : values) {
                    if (value != null && value.getClass().getSimpleName().equals("Connection")) found.add(value);
                }
            }
        }
        return found;
    }
}
