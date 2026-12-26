package dev.mce2e.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;

final class FootingRender {
    private final MeshGeneration generation = new MeshGeneration();
    private BlockPos drawnAt;
    private RenderSection section;
    private SectionMesh drawnMesh;

    void beginFrame(Minecraft mc) {
        drawnAt = null;
        drawnMesh = null;
        if (mc.level == null) section = null;
    }

    void afterOpaque(LevelRenderer renderer, LevelRenderState state) {
        var player = Minecraft.getInstance().player;
        var area = renderer.viewArea();
        if (player == null || area == null) return;
        BlockPos pos = player.blockPosition().below();
        var current = area.getRenderSectionAt(pos);
        if (current == null) return;
        long node = current.getSectionNode();
        generation.select(node, section != current);
        section = current;
        for (var update : state.sectionUpdateRenderStates) {
            if (update.sectionNode() == node) {
                generation.invalidate(Util.getNanos());
                return;
            }
        }
        SectionMesh mesh = current.getSectionMesh();
        var draw = mesh.getSectionDraw(ChunkSectionLayer.SOLID);
        if (draw != null && draw.indexCount() > 0 && !current.hasCompileTaskScheduled()
                && generation.accepts(mesh.getCompileTaskStartTime()) && renderer.visibleSections().contains(current)) {
            drawnAt = pos;
            drawnMesh = mesh;
        }
    }

    boolean rendered(Minecraft mc) {
        if (drawnAt == null || mc.player == null || !drawnAt.equals(mc.player.blockPosition().below())) return false;
        var area = mc.levelRenderer.viewArea();
        var current = area == null ? null : area.getRenderSectionAt(drawnAt);
        return current != null && current == section && current.getSectionMesh() == drawnMesh
                && !current.hasCompileTaskScheduled();
    }

    static final class MeshGeneration {
        private long node;
        private long requested = Long.MIN_VALUE;

        void select(long node, boolean replaced) {
            if (replaced || this.node != node) requested = Long.MIN_VALUE;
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
