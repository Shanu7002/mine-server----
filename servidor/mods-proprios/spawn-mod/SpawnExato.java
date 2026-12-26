package minhaserver.spawn;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fora do modo aventura, o jogo ignora a altura do spawn e poe a pessoa no bloco mais alto da coluna,
 * ou seja, no teto do lobby. Com respawn_radius 0, usa aqui a mesma conta do modo aventura.
 */
@Mixin(PlayerSpawnFinder.class)
public abstract class SpawnExato {
    @Shadow
    private static Vec3 fixupSpawnHeight(CollisionGetter mundo, BlockPos pos) {
        throw new AssertionError();
    }

    @Inject(method = "findSpawn", at = @At("HEAD"), cancellable = true)
    private static void exato(ServerLevel mundo, BlockPos pos, CallbackInfoReturnable<CompletableFuture<Vec3>> volta) {
        if (mundo.getGameRules().get(GameRules.RESPAWN_RADIUS) == 0) {
            volta.setReturnValue(CompletableFuture.completedFuture(fixupSpawnHeight(mundo, pos)));
        }
    }
}
