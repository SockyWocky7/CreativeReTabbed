package com.sockywocky.creativeretabbed.client;

import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.ClientHooks;

import com.sockywocky.creativeretabbed.GuardLog;

public final class LoadingWork {

    private static final long FRAME_NANOS = 33_000_000L;

    private record Job(Screen owner, Consumer<GuiGraphics> spinner, Runnable work) {}

    // State
    private static Job pending;
    private static RenderTarget backdrop;
    private static Runnable frame;
    private static Thread worker;
    private static long lastFrame;

    // Construction
    private LoadingWork() {}

    public static void show(GuiGraphics g, Screen owner, Consumer<GuiGraphics> spinner, Runnable work) {
        if (!ScreenSwoosh.busy()) {
            backdrop = SwooshBackdrop.copyFrame(g, backdrop);
            pending = new Job(owner, spinner, work);
        }
        spinner.accept(g);
    }

    public static void runPending() {
        Job job = pending;
        if (job == null) {
            return;
        }
        pending = null;
        boolean visible = Minecraft.getInstance().screen == job.owner();
        try {
            execute(visible ? () -> drawFrame(job.spinner()) : null, job.work());
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("a menu could not finish loading", e);
        }
    }

    static void execute(Runnable draw, Runnable work) {
        frame = draw;
        worker = Thread.currentThread();
        lastFrame = System.nanoTime();
        try {
            work.run();
        } finally {
            frame = null;
            worker = null;
        }
    }

    public static void pulse() {
        Runnable draw = frame;
        if (draw == null || Thread.currentThread() != worker || System.nanoTime() - lastFrame < FRAME_NANOS) {
            return;
        }
        frame = null;
        try {
            draw.run();
            frame = draw;
        } catch (RuntimeException | LinkageError e) {
            GuardLog.report("could not draw the loading spinner; the work carries on without it", e);
        }
        lastFrame = System.nanoTime();
    }

    private static void drawFrame(Consumer<GuiGraphics> spinner) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        RenderTarget main = mc.getMainRenderTarget();

        GlStateManager._disableScissorTest();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, backdrop.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, backdrop.width, backdrop.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        float farPlane = ClientHooks.getGuiFarPlane();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0f,
                (float) (window.getWidth() / window.getGuiScale()),
                (float) (window.getHeight() / window.getGuiScale()), 0f, 1000f, farPlane),
                VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.translation(0f, 0f, 10000f - farPlane);
            RenderSystem.applyModelViewMatrix();
            GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            spinner.accept(g);
            g.flush();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }

        main.unbindWrite();
        main.blitToScreen(window.getWidth(), window.getHeight());
        GLFW.glfwSwapBuffers(window.getWindow());
        main.bindWrite(true);
    }
}
