package dev.vitrux.client.utils.render.postprocess;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vitrux.client.mixininterface.ILevelRenderer;
import net.minecraft.world.entity.Entity;

import static dev.vitrux.client.VitruxClient.mc;

public abstract class EntityShader extends PostProcessShader {
    protected EntityShader(RenderPipeline pipeline) {
        super(pipeline);
    }

    public abstract boolean shouldDraw(Entity entity);

    @Override
    protected void preDraw() {
        ((ILevelRenderer) mc.levelRenderer).vitrux$pushEntityOutlineFramebuffer(framebuffer);
    }

    @Override
    protected void postDraw() {
        ((ILevelRenderer) mc.levelRenderer).vitrux$popEntityOutlineFramebuffer();
    }

    public void submitVertices() {
    }
}
