package incursion;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.*;
import net.minecraft.text.Text;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import java.nio.file.*;
import static net.minecraft.server.command.CommandManager.*;

public class IncursionMod implements ModInitializer {
    private static int left, total;

    @Override public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(SkyPayload.ID, SkyPayload.CODEC);
        CommandRegistrationCallback.EVENT.register((d, access, env) -> d.register(literal("incursion")
            .requires(s -> s.hasPermissionLevel(2))
            .then(literal("stop").executes(c -> stop(c.getSource().getServer())))
            .then(literal("start")
                .then(argument("minutos", IntegerArgumentType.integer(1, 60))
                    .then(argument("mundo", StringArgumentType.greedyString())
                        .executes(c -> start(c.getSource(),
                            StringArgumentType.getString(c, "mundo"),
                            IntegerArgumentType.getInteger(c, "minutos"))))))));
        ServerTickEvents.END_SERVER_TICK.register(IncursionMod::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> left = 0);
    }

    private static int start(ServerCommandSource source, String name, int minutes) {
        Path run = source.getServer().getRunDirectory().toAbsolutePath().normalize();
        Path base = Files.isDirectory(run.resolve("saves")) ? run.resolve("saves") : run;
        Path world = base.resolve(name).normalize();
        if (!base.equals(world.getParent()) || !Files.isDirectory(world.resolve("region"))) {
            source.sendError(Text.literal("No encuentro el mundo (usa el nombre de su carpeta): " + name));
            return 0;
        }
        try {
            WorldReader data = WorldReader.read(world);
            if (data.chunks == 0) {
                source.sendError(Text.literal("Ese mundo no tiene terreno legible cerca de 0,0."));
                return 0;
            }
            total = left = minutes * 1200;
            int x = (int) source.getPosition().x, z = (int) source.getPosition().z;
            SkyPayload payload = new SkyPayload(total, x, z, data.heights, data.colors);
            for (ServerPlayerEntity p : source.getServer().getPlayerManager().getPlayerList())
                ServerPlayNetworking.send(p, payload);
            source.getServer().getPlayerManager().broadcast(Text.literal("§cINCURSIÓN DETECTADA"), false);
            return 1;
        } catch (Exception e) {
            source.sendError(Text.literal("Error al leer el mundo: " + e.getMessage()));
            return 0;
        }
    }

    private static int stop(MinecraftServer server) {
        left = 0;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
            ServerPlayNetworking.send(p, new SkyPayload(0, 0, 0, new int[0], new int[0]));
        return 1;
    }

    private static void tick(MinecraftServer server) {
        if (left <= 0) return;
        left--;
        float progress = 1f - (float) left / total;
        int interval = Math.max(10, (int) (200 * (1 - progress)));
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.getServerWorld().getRegistryKey() != World.OVERWORLD) continue;
            if (left % interval == 0)
                p.playSoundToPlayer(SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.WEATHER, progress, 0.5f);
            // Último 5 %: impactos que rompen el terreno
            if (progress > 0.95f && left % 10 == 0) {
                var w = p.getServerWorld();
                int x = p.getBlockX() + w.random.nextBetween(-48, 48);
                int z = p.getBlockZ() + w.random.nextBetween(-48, 48);
                int y = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                w.createExplosion(null, x, y, z, 6f, World.ExplosionSourceType.TNT);
            }
        }
        if (left == 0) stop(server);
    }
}
