package fw;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

final class Client {
    private static final int RED = 0xFFC9241D, GREEN = 0xFF35C94A, DARK = 0xE61C1C1C, WHITE = 0xFFF0F0E8;
    private static final int LIGHT = 0xF000F0;
    private record Other(State s, long time) {}

    private static final Map<UUID, Other> others = new HashMap<>();
    private static final Random random = new Random();
    private static final KeyMapping KEY = new KeyMapping("key.fakewords.mic",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.fakewords");
    private static int words = 10, max = 10, min = 1, left = Integer.MAX_VALUE, delay = 8, ticks;
    private static boolean talking;
    private static String lastSent = "";

    static void init(IEventBus mod) {
        mod.addListener((RegisterKeyMappingsEvent e) -> e.register(KEY));
        mod.addListener((RegisterGuiOverlaysEvent e) ->
            e.registerAboveAll("hud", (gui, g, partial, w, h) -> hud(g, w, h)));
        MinecraftForge.EVENT_BUS.addListener(Client::tick);
        MinecraftForge.EVENT_BUS.addListener(Client::commands);
        MinecraftForge.EVENT_BUS.addListener(Client::overhead);
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            others.clear(); Mic.on = false;
        });
        Mic.start();
    }

    static void receive(State s) { others.put(s.player(), new Other(s, System.currentTimeMillis())); }

    private static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) { Mic.on = !Mic.on; Mic.lastVoice = 0; }
            if (mc.player == null) return;
            talking = Mic.on && (Mic.failed || System.currentTimeMillis() - Mic.lastVoice < 450);
            // about 2 words a second, with small uneven pauses like real speech
            if (talking && !mc.isPaused() && left > 0 && words > min && --delay <= 0) {
                words--;
                left--;
                delay = 7 + random.nextInt(8) + (random.nextInt(6) == 0 ? 10 : 0);
            }
            String now = words + " " + (words >= max) + talking;
            if ((++ticks % 20 == 0 || !now.equals(lastSent)) && mc.getConnection() != null
                && Common.NET.isRemotePresent(mc.getConnection().getConnection())) {
                Common.NET.sendToServer(new State(mc.player.getUUID(), words, words >= max, talking));
                lastSent = now;
            }
    }

    private static void commands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("words")
            .then(number("set", 1, 9999, n -> { words = max = n; left = Integer.MAX_VALUE; }))
            .then(number("drop", 0, 9999, n -> left = n))
            .then(number("min", 0, 9999, n -> min = n))
            .then(number("sensitivity", 1, 100, n -> Mic.sensitivity = n)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> number(String name, int lo, int hi, IntConsumer action) {
        return Commands.literal(name).then(Commands.argument("n", IntegerArgumentType.integer(lo, hi)).executes(c -> {
            int n = IntegerArgumentType.getInteger(c, "n");
            action.accept(n);
            c.getSource().sendSuccess(() -> Component.literal("Words " + name + ": " + n), false);
            return 1;
        }));
    }

    private static void hud(GuiGraphics ctx, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        Font tr = mc.font;
        int color = words >= max ? GREEN : RED;

        ctx.fill(w - 66, h - 49, w - 4, h - 32, DARK);
        ctx.fill(w - 66, h - 49, w - 63, h - 32, color);
        ctx.drawString(tr, "WORDS", w - 57, h - 44, WHITE, true);
        String n = String.valueOf(words);
        ctx.drawString(tr, n, w - 9 - tr.width(n), h - 44, color, true);

        int x = w - 108;
        ctx.fill(x, h - 28, w - 4, h - 6, talking ? RED : 0xFF555555);
        ctx.fill(x + 1, h - 27, w - 5, h - 7, talking ? RED : DARK);
        // microphone icon
        ctx.fill(x + 9, h - 23, x + 13, h - 15, WHITE);
        ctx.fill(x + 7, h - 17, x + 8, h - 14, WHITE);
        ctx.fill(x + 14, h - 17, x + 15, h - 14, WHITE);
        ctx.fill(x + 7, h - 14, x + 15, h - 13, WHITE);
        ctx.fill(x + 10, h - 13, x + 12, h - 11, WHITE);
        ctx.drawString(tr, talking ? "TALKING" : Mic.on ? "MIC ON" : "MIC OFF", x + 21, h - 21, WHITE, true);

        if (talking) {
            long t = System.currentTimeMillis() / 90;
            for (int i = 0; i < 4; i++) {
                int bar = 3 + (int) Math.abs((t * (i + 3)) % 9);
                ctx.fill(w - 24 + i * 4, h - 11 - bar, w - 22 + i * 4, h - 11, WHITE);
            }
            // big banner at the top
            PoseStack m = ctx.pose();
            m.pushPose();
            m.translate(w / 2f, 14f, 0f);
            m.scale(2f, 2f, 1f);
            int half = (tr.width("TALKING") + 14) / 2;
            ctx.fill(-half, -3, half, 11, RED);
            ctx.fill(-half + 3, 2, -half + 7, 6, WHITE);
            ctx.drawString(tr, "TALKING", -half + 10, 1, WHITE, false);
            m.popPose();
        } else {
            ctx.drawString(tr, "[Y]", w - 24, h - 21, WHITE, true);
        }
    }

    private static void overhead(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || mc.options.hideGui) return;
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Player p : mc.level.players()) {
            boolean self = p == mc.player;
            if (p.isInvisible() || p.isSpectator() || self && mc.options.getCameraType().isFirstPerson()) continue;
            Other o = others.get(p.getUUID());
            if (!self && (o == null || System.currentTimeMillis() - o.time > 3000)) continue;
            int count = self ? words : o.s.words();
            int color = (self ? words >= max : o.s.full()) ? GREEN : RED;

            Vec3 pos = p.getPosition(e.getPartialTick()).subtract(e.getCamera().getPosition());
            PoseStack m = e.getPoseStack();
            m.pushPose();
            m.translate(pos.x, pos.y + p.getBbHeight() + 0.75, pos.z);
            m.mulPose(e.getCamera().rotation());
            m.scale(-0.025f, -0.025f, 0.025f);
            quad(buf, m, -23, -32, 23, 2, color);
            m.translate(0f, 0f, -0.5f);
            quad(buf, m, -21, -30, 21, 0, 0xFF1C1C1C);
            m.translate(0f, 0f, -0.5f);
            text(buf, m, "WORDS", -26, WHITE);
            m.translate(0f, -16f, 0f);
            m.scale(2f, 2f, 1f);
            text(buf, m, String.valueOf(count), 0, color);
            m.popPose();
        }
        buf.endBatch();
    }

    private static void quad(MultiBufferSource buf, PoseStack m, float x1, float y1, float x2, float y2, int c) {
        VertexConsumer v = buf.getBuffer(RenderType.textBackground());
        Matrix4f mat = m.last().pose();
        float[][] points = {{x1, y1}, {x1, y2}, {x2, y2}, {x2, y1}};
        for (float[] q : points)
            v.vertex(mat, q[0], q[1], 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).uv2(LIGHT).endVertex();
    }

    private static void text(MultiBufferSource buf, PoseStack m, String s, float y, int color) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(s, -font.width(s) / 2f, y, color, false, m.last().pose(), buf,
            Font.DisplayMode.NORMAL, 0, LIGHT);
    }
}
