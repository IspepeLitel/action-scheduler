package com.ispepelitel.actionscheduler.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What scripts may do on the current server. The server sends a plugin message on the channel
 * {@code action_scheduler:policy}; its payload is plain UTF-8 text with a comma separated list:
 * a plain name turns a feature off ({@code chat}, {@code scripts} = no scripts at all), a name
 * with a leading {@code +} turns an opt-in feature on ({@code +combat,+aim}).
 *
 * <p>Following Modrinth's rules, aim assist ({@code aim}) and automated combat ({@code combat})
 * are <b>opt-in</b>: they work in single player (and on your own LAN world) but on any other server
 * only when that server explicitly allows them. Everything else is on unless the server turns it
 * off. The policy is forgotten when leaving the server.
 */
final class ServerPolicy {
    record Payload(String text) implements CustomPacketPayload {
        static final Identifier CHANNEL = Identifier.fromNamespaceAndPath(ActionSchedulerClient.MOD_ID, "policy");
        static final Type<Payload> TYPE = new Type<>(CHANNEL);
        static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBytes(p.text().getBytes(StandardCharsets.UTF_8)),
                buf -> {
                    int n = Math.min(buf.readableBytes(), 4096);
                    byte[] bytes = new byte[n];
                    buf.readBytes(bytes);
                    buf.skipBytes(buf.readableBytes());
                    return new Payload(new String(bytes, StandardCharsets.UTF_8));
                });

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    private static final Set<String> DISABLED = new HashSet<>();
    private static final Set<String> ALLOWED = new HashSet<>();
    /** Features that need the server's permission outside single player. */
    static final Set<String> OPT_IN = Set.of("combat", "aim");

    private ServerPolicy() { }

    static void register() {
        PayloadTypeRegistry.playS2C().register(Payload.TYPE, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE, (payload, context) -> apply(payload.text()));
    }

    static synchronized void apply(String text) {
        DISABLED.clear();
        ALLOWED.clear();
        if (text == null) return;
        for (String part : text.split("[,;\\s]+")) {
            String f = part.strip().toLowerCase(Locale.ROOT);
            if (f.startsWith("+")) {
                if (f.length() > 1) ALLOWED.add(f.substring(1));
            } else if (!f.isEmpty()) {
                DISABLED.add(f);
            }
        }
        if (!DISABLED.isEmpty()) {
            ActionSchedulerClient.showHudMessage(net.minecraft.client.resources.language.I18n.get(
                    "message.action_scheduler.server_policy", String.join(", ", DISABLED)));
        }
    }

    static synchronized void reset() {
        DISABLED.clear();
        ALLOWED.clear();
    }

    static synchronized boolean allowed(String feature) {
        return decide(feature, singleplayer(), DISABLED, ALLOWED);
    }

    /** Pure rule, kept separate for tests. */
    static boolean decide(String feature, boolean singleplayer, Set<String> disabled, Set<String> allowed) {
        if (disabled.contains("scripts") || disabled.contains("all")) return false;
        if (feature == null) return true;
        if (disabled.contains(feature)) return false;
        if (OPT_IN.contains(feature)) return singleplayer || allowed.contains(feature);
        return true;
    }

    /** Your own world (single player, or the LAN world you host). */
    private static boolean singleplayer() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.hasSingleplayerServer();
    }
}
