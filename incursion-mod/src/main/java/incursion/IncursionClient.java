package incursion;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.render.*;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;

public class IncursionClient implements ClientModInitializer {
    private static SkyPayload sky;
    private static int age;

    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(SkyPayload.ID, (payload, context) -> {
            sky = payload.ticks() > 0 ? payload : null;
            age = 0;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> sky = null);
        ClientTickEvents.END_CLIENT_TICK.register(c -> { if (sky != null && !c.isPaused()) age++; });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(IncursionClient::render);
    }

    private static void render(WorldRenderContext context) {
        if (sky == null || context.world().getRegistryKey() != World.OVERWORLD) return;
        int n = WorldReader.SIZE, s = WorldReader.STEP;
        Vec3d cam = context.camera().getPos();
        float progress = Math.min(1f, (float) age / sky.ticks());
        float base = 500 - 370 * progress * progress; // acelera al final

        var matrices = context.matrixStack();
        matrices.push();
        matrices.translate(sky.centerX() - cam.x, -cam.y, sky.centerZ() - cam.z);
        Matrix4f m = matrices.peek().getPositionMatrix();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        boolean any = false;
        for (int j = 0; j < n; j++)
            for (int i = 0; i < n; i++) {
                int k = j * n + i, c = sky.colors()[k];
                if (c == 0) continue;
                any = true;
                float x = (i - n / 2) * s, z = (j - n / 2) * s;
                float y = base - (sky.heights()[k] - 63); // el otro mundo va boca abajo
                quad(b, m, c, 1f, x, y, z, x + s, y, z, x + s, y, z + s, x, y, z + s);
                // Paredes entre columnas de distinta altura
                if (i + 1 < n && sky.colors()[k + 1] != 0) {
                    float y2 = base - (sky.heights()[k + 1] - 63);
                    quad(b, m, c, .7f, x + s, y, z, x + s, y2, z, x + s, y2, z + s, x + s, y, z + s);
                }
                if (j + 1 < n && sky.colors()[k + n] != 0) {
                    float y2 = base - (sky.heights()[k + n] - 63);
                    quad(b, m, c, .55f, x, y, z + s, x, y2, z + s, x + s, y2, z + s, x + s, y, z + s);
                }
            }
        if (any) BufferRenderer.drawWithGlobalProgram(b.end());
        RenderSystem.enableCull();
        matrices.pop();
    }

    private static void quad(BufferBuilder b, Matrix4f m, int c, float shade, float... v) {
        int r = (int) ((c >> 16 & 255) * shade), g = (int) ((c >> 8 & 255) * shade), bl = (int) ((c & 255) * shade);
        for (int i = 0; i < 12; i += 3) b.vertex(m, v[i], v[i + 1], v[i + 2]).color(r, g, bl, 255);
    }
}
