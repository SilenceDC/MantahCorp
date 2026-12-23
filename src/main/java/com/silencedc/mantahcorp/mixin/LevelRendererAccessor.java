package com.silencedc.mantahcorp.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the game remembers about where it looked last. Every live camera needs its own, or the main view would flicker. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("viewArea")
    ViewArea mantahcorp$viewArea();

    @Accessor("sectionOcclusionGraph")
    SectionOcclusionGraph mantahcorp$graph();

    @Mutable
    @Accessor("sectionOcclusionGraph")
    void mantahcorp$setGraph(SectionOcclusionGraph graph);

    @Accessor("visibleSections")
    ObjectArrayList<SectionRenderDispatcher.RenderSection> mantahcorp$visible();

    @Mutable
    @Accessor("visibleSections")
    void mantahcorp$setVisible(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible);

    @Accessor("prevCamX")
    double mantahcorp$prevCamX();

    @Accessor("prevCamX")
    void mantahcorp$setPrevCamX(double value);

    @Accessor("prevCamY")
    double mantahcorp$prevCamY();

    @Accessor("prevCamY")
    void mantahcorp$setPrevCamY(double value);

    @Accessor("prevCamZ")
    double mantahcorp$prevCamZ();

    @Accessor("prevCamZ")
    void mantahcorp$setPrevCamZ(double value);

    @Accessor("prevCamRotX")
    double mantahcorp$prevCamRotX();

    @Accessor("prevCamRotX")
    void mantahcorp$setPrevCamRotX(double value);

    @Accessor("prevCamRotY")
    double mantahcorp$prevCamRotY();

    @Accessor("prevCamRotY")
    void mantahcorp$setPrevCamRotY(double value);
}
