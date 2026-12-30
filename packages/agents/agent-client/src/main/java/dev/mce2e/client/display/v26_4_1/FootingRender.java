package dev.mce2e.client.display.v26_4_1;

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
        generation.beginFrame();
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
            generation.reason = player == null ? "noPlayer" : "noViewArea";
            return;
        }
        BlockPos pos = player.blockPosition().below();
        RenderSection current = area.getRenderSectionAt(pos);
        if (current == null) {
            generation.reason = "noSection";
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
        if (draw == null || draw.indexCount() <= 0) {
            generation.reason = "noSolidGeometry";
        } else if (current.hasCompileTaskScheduled()) {
            generation.reason = "compileScheduled";
        } else if (!generation.accepts(mesh.getCompileTaskStartTime())) {
            return;
        } else if (!renderer.visibleSections().contains(current)) {
            generation.reason = "notVisible";
        } else {
            drawnAt = pos;
            drawnMesh = mesh;
        }
    }

    public boolean rendered(Minecraft mc) {
        return diagnostics(mc).rendered();
    }

    public Diagnostics diagnostics(Minecraft mc) {
        if (drawnAt == null) {
            return generation.snapshot();
        }
        if (mc.player == null || !drawnAt.equals(mc.player.blockPosition().below())) {
            return generation.snapshot(mc.player == null ? "noPlayer" : "footingChanged");
        }
        ViewArea area = mc.levelRenderer.viewArea();
        RenderSection current = area == null ? null : area.getRenderSectionAt(drawnAt);
        if (current == null || current != section) {
            return generation.snapshot("sectionChanged");
        }
        if (current.getSectionMesh() != drawnMesh) {
            return generation.snapshot("meshChanged");
        }
        if (current.hasCompileTaskScheduled()) {
            return generation.snapshot("compileScheduledAfterDraw");
        }
        return generation.snapshot(true, "rendered");
    }

    public record Diagnostics(boolean rendered, String reason, Long sectionNode, long generation,
                              Long updateNanos, Long compileStartNanos) {}

    static final class MeshGeneration {
        private long node;
        private long requested = Long.MIN_VALUE;
        private long number;
        private boolean selected;
        private Long compileStart;
        private String reason = "noOpaquePass";

        void beginFrame() {
            selected = false;
            compileStart = null;
            reason = "noOpaquePass";
        }

        void select(long node, boolean replaced) {
            if (replaced || this.node != node) {
                requested = Long.MIN_VALUE;
                number++;
            }
            selected = true;
            compileStart = null;
            this.node = node;
        }

        void invalidate(long now) {
            requested = now;
            number++;
            compileStart = null;
            reason = "sectionUpdate";
        }

        boolean accepts(long started) {
            compileStart = started;
            boolean current = started >= requested;
            reason = current ? "meshCurrent" : "staleMesh";
            return current;
        }

        Diagnostics snapshot() {
            return snapshot(reason);
        }

        Diagnostics snapshot(String reason) {
            return snapshot(false, reason);
        }

        Diagnostics snapshot(boolean rendered, String reason) {
            return new Diagnostics(rendered, reason, selected ? node : null, number,
                    selected && requested != Long.MIN_VALUE ? requested : null, compileStart);
        }
    }
}
