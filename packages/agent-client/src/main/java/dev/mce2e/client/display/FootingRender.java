package dev.mce2e.client.display;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SectionUpdateRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;

public final class FootingRender {
    private final MeshGeneration generation = new MeshGeneration();
    private BlockPos drawnAt;
    private RenderSection section;
    private SectionMesh drawnMesh;

    public void beginFrame(Minecraft mc) {
        drawnAt = null;
        drawnMesh = null;
        if (mc.level == null) {
            section = null;
        }
    }

    public void afterOpaque(LevelRenderer renderer, LevelRenderState state) {
        LocalPlayer player = Minecraft.getInstance().player;
        ViewArea area = renderer.viewArea();
        if (player == null || area == null) {
            return;
        }
        BlockPos pos = player.blockPosition().below();
        RenderSection current = area.getRenderSectionAt(pos);
        if (current == null) {
            return;
        }
        long node = current.getSectionNode();
        generation.select(node, section != current);
        section = current;
        for (SectionUpdateRenderState update : state.sectionUpdateRenderStates) {
            if (update.sectionNode() == node) {
                generation.invalidate(Util.getNanos());
                return;
            }
        }
        SectionMesh mesh = current.getSectionMesh();
        SectionMesh.SectionDraw draw = mesh.getSectionDraw(ChunkSectionLayer.SOLID);
        if (draw != null && draw.indexCount() > 0 && !current.hasCompileTaskScheduled()
                && generation.accepts(mesh.getCompileTaskStartTime()) && renderer.visibleSections().contains(current)) {
            drawnAt = pos;
            drawnMesh = mesh;
        }
    }

    public boolean rendered(Minecraft mc) {
        if (drawnAt == null || mc.player == null || !drawnAt.equals(mc.player.blockPosition().below())) {
            return false;
        }
        ViewArea area = mc.levelRenderer.viewArea();
        RenderSection current = area == null ? null : area.getRenderSectionAt(drawnAt);
        return current != null && current == section && current.getSectionMesh() == drawnMesh
                && !current.hasCompileTaskScheduled();
    }

    static final class MeshGeneration {
        private long node;
        private long requested = Long.MIN_VALUE;

        void select(long node, boolean replaced) {
            if (replaced || this.node != node) {
                requested = Long.MIN_VALUE;
            }
            this.node = node;
        }

        void invalidate(long now) {
            requested = now;
        }

        boolean accepts(long started) {
            return started >= requested;
        }
    }
}
