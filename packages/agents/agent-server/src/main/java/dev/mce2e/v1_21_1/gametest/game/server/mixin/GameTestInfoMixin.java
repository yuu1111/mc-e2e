package dev.mce2e.v1_21_1.gametest.game.server.mixin;

import dev.mce2e.protocol.GameEvents;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameTestInfo.class)
abstract class GameTestInfoMixin {
    @Shadow private long tickCount;
    @Unique private boolean mce2e$reported;

    @Inject(method = "tick", at = @At("RETURN"))
    private void mce2e$reportResult(CallbackInfo ci) {
        GameTestInfo info = (GameTestInfo) (Object) this;
        if (mce2e$reported || !info.isDone()) {
            return;
        }
        mce2e$reported = true;
        GameEvents.emit("gametest", Map.of("test", info.getTestName(),
                "passed", !info.hasFailed(), "tick", tickCount));
    }
}
